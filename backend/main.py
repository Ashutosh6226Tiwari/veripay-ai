"""FastAPI backend entry point for VeriPay-AI (SurakshaVaani)."""

from __future__ import annotations

import time
from typing import Any, Dict, Optional

from fastapi import FastAPI, File, HTTPException, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel

from database.db import (
    get_summary_counts,
    insert_bank_alert,
    log_risk_event,
    upsert_scam_vpa,
)
from seed_demo_data import seed_demo_data
from services.ocr_verifier import ScreenshotOcrVerifier
from services.risk_engine import compute_context_risk
from services.sms_analyzer import SmsScamAnalyzer, extract_amount, extract_utr

app = FastAPI(
    title="VeriPay-AI Security Backend",
    description="FastAPI + scikit-learn TF-IDF/LogisticRegression + PaddleOCR + SQLite backend for VeriPay-AI",
    version="1.0.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

seed_demo_data()
sms_analyzer = SmsScamAnalyzer()
ocr_verifier = ScreenshotOcrVerifier()


class IngestAlertRequest(BaseModel):
    sender: str
    text: str
    payer_name: str = "UPI Customer"


class AnalyzeSmsRequest(BaseModel):
    sender: str = ""
    message: str


class ContextRiskRequest(BaseModel):
    is_on_call: bool = False
    screen_share_app: Optional[str] = None
    upi_action: str = "COLLECT_REQUEST"
    amount: float = 0.0
    payee_vpa: str = ""


class ReportVpaRequest(BaseModel):
    vpa: str
    category: str = "User Reported Scam"


@app.get("/health")
def health_check() -> Dict[str, Any]:
    return {
        "status": "ok",
        "service": "VeriPay-AI FastAPI Backend",
        "paddle_ocr_ready": ocr_verifier.is_paddle_ready,
        "sms_model_metrics": sms_analyzer.metrics,
        "db_counts": get_summary_counts(),
    }


@app.get("/api/v1/metrics")
def get_metrics() -> Dict[str, Any]:
    return {
        "sms_model": sms_analyzer.metrics,
        "db_counts": get_summary_counts(),
        "paddle_ocr_ready": ocr_verifier.is_paddle_ready,
    }


@app.post("/api/v1/ingest-alert")
def ingest_alert(req: IngestAlertRequest) -> Dict[str, Any]:
    start = time.perf_counter()
    utr = extract_utr(req.text)
    amount = extract_amount(req.text)
    if not utr or amount is None:
        raise HTTPException(status_code=400, detail="Could not parse 12-digit UTR and amount from alert text.")

    insert_bank_alert(
        utr_number=utr,
        amount=amount,
        sender_header=req.sender,
        payer_name=req.payer_name,
        raw_text=req.text,
    )
    amt_str = f"{amount:.0f}" if amount.is_integer() else f"{amount:.2f}"
    hindi_tts = f"{amt_str} रुपये आपके खाते में आ गए हैं।"
    english_tts = f"{amt_str} rupees credited to your bank account."
    latency_ms = int((time.perf_counter() - start) * 1000)

    log_risk_event("INGEST_BANK_ALERT", 0, "LOW", hindi_tts, english_tts, latency_ms)
    return {
        "status": "stored",
        "utr": utr,
        "amount": amount,
        "hindi_tts": hindi_tts,
        "english_tts": english_tts,
        "latency_ms": latency_ms,
    }


@app.post("/api/v1/verify-screenshot")
async def verify_screenshot(file: UploadFile = File(...)) -> Dict[str, Any]:
    start = time.perf_counter()
    image_bytes = await file.read()
    if not image_bytes:
        raise HTTPException(status_code=400, detail="Empty screenshot upload.")

    try:
        result = ocr_verifier.verify_image(image_bytes)
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc

    latency_ms = int((time.perf_counter() - start) * 1000)
    result["latency_ms"] = latency_ms
    log_risk_event(
        event_type="SCREENSHOT_VERIFIED" if result["verified"] else "FAKE_SCREENSHOT_BLOCKED",
        risk_score=0 if result["verified"] else 92,
        risk_level="LOW" if result["verified"] else "CRITICAL",
        hindi_warning=result["hindi_warning"],
        english_warning=result["english_warning"],
        latency_ms=latency_ms,
    )
    return result


@app.post("/api/v1/analyze-sms")
def analyze_sms(req: AnalyzeSmsRequest) -> Dict[str, Any]:
    start = time.perf_counter()
    if not req.message.strip():
        raise HTTPException(status_code=400, detail="SMS message cannot be empty.")

    result = sms_analyzer.analyze(req.sender, req.message)
    latency_ms = int((time.perf_counter() - start) * 1000)
    result["latency_ms"] = latency_ms

    log_risk_event(
        event_type="PHISHING_SMS_DETECTED" if result["is_scam"] else "SMS_VERIFIED_SAFE",
        risk_score=int(result["confidence"] * 100) if result["is_scam"] else 10,
        risk_level="CRITICAL" if result["is_scam"] else "LOW",
        hindi_warning=result["hindi_warning"],
        english_warning=result["english_warning"],
        latency_ms=latency_ms,
    )
    return result


@app.post("/api/v1/context-risk")
def context_risk(req: ContextRiskRequest) -> Dict[str, Any]:
    start = time.perf_counter()
    result = compute_context_risk(
        is_on_call=req.is_on_call,
        screen_share_app=req.screen_share_app,
        upi_action=req.upi_action,
        amount=req.amount,
        payee_vpa=req.payee_vpa,
    )
    latency_ms = int((time.perf_counter() - start) * 1000)
    result["latency_ms"] = latency_ms

    log_risk_event(
        event_type=f"CONTEXT_RISK_{result['risk_level']}",
        risk_score=result["risk_score"],
        risk_level=result["risk_level"],
        hindi_warning=result["hindi_warning"],
        english_warning=result["english_warning"],
        latency_ms=latency_ms,
    )
    return result


@app.post("/api/v1/report-vpa")
def report_vpa(req: ReportVpaRequest) -> Dict[str, Any]:
    if "@" not in req.vpa:
        raise HTTPException(status_code=400, detail="Invalid UPI VPA format.")
    record = upsert_scam_vpa(req.vpa, req.category)
    return {"status": "reported", "record": record}
