"""Payment screenshot OCR verifier using PaddleOCR + regex fallback + SQLite bank_alerts lookup."""

from __future__ import annotations

import io
import re
from typing import Any, Dict, Optional

from database.db import find_bank_alert_by_utr
from services.sms_analyzer import extract_amount, extract_utr


class ScreenshotOcrVerifier:
    def __init__(self) -> None:
        self._ocr = None
        self._paddle_available = False
        try:
            from paddleocr import PaddleOCR

            self._ocr = PaddleOCR(use_angle_cls=True, lang="en", show_log=False)
            self._paddle_available = True
        except Exception:
            self._ocr = None
            self._paddle_available = False

    @property
    def is_paddle_ready(self) -> bool:
        return self._paddle_available

    def extract_text_from_bytes(self, image_bytes: bytes) -> str:
        if self._ocr is None:
            raise RuntimeError(
                "PaddleOCR is not installed in this Python environment. "
                "Install backend/requirements.txt (paddleocr + paddlepaddle) to enable server OCR."
            )
        import numpy as np
        from PIL import Image

        img = Image.open(io.BytesIO(image_bytes)).convert("RGB")
        result = self._ocr.ocr(np.array(img), cls=True)
        lines = []
        if result:
            for block in result:
                if not block:
                    continue
                for line in block:
                    if line and len(line) >= 2 and line[1]:
                        lines.append(str(line[1][0]))
        return "\n".join(lines)

    @staticmethod
    def _detect_payment_app(text: str) -> str:
        lower = text.lower()
        if "phonepe" in lower:
            return "PhonePe"
        if "google pay" in lower or "gpay" in lower:
            return "GPay"
        if "paytm" in lower:
            return "Paytm"
        if "bhim" in lower:
            return "BHIM"
        return "UPI Receipt"

    @staticmethod
    def _extract_payer_name(text: str) -> Optional[str]:
        match = re.search(r"(?:paid to|from|to)\s+([A-Za-z][A-Za-z\s]{2,28})", text, re.IGNORECASE)
        return match.group(1).strip() if match else None

    def verify_image(self, image_bytes: bytes) -> Dict[str, Any]:
        raw_text = self.extract_text_from_bytes(image_bytes)
        utr = extract_utr(raw_text)
        amount = extract_amount(raw_text)
        payment_app = self._detect_payment_app(raw_text)
        payer_name = self._extract_payer_name(raw_text)

        matched = find_bank_alert_by_utr(utr) if utr else None
        amount_matches = matched is not None and (
            amount is None or abs(float(matched["amount"]) - float(amount)) < 0.5
        )
        verified = matched is not None and amount_matches

        if verified and matched is not None:
            amt_str = f"{matched['amount']:.0f}" if float(matched["amount"]).is_integer() else f"{matched['amount']:.2f}"
            hindi_warning = f"भुगतान सत्यापित! {amt_str} रुपये आपके खाते में आ गए हैं (UTR {utr})।"
            english_warning = (
                f"PAYMENT VERIFIED! Rs {amt_str} matches genuine bank alert "
                f"({matched['sender_header']}) for UTR {utr}."
            )
            reason = f"UTR {utr} matched genuine bank alert ({matched['sender_header']})"
        elif matched is not None and not amount_matches:
            hindi_warning = "सावधान! स्क्रीनशॉट की राशि आपके असली बैंक अलर्ट से मेल नहीं खाती। यह नकली स्क्रीनशॉट हो सकता है!"
            english_warning = f"AMOUNT MISMATCH! Bank alert shows Rs {matched['amount']:.2f}. Likely doctored proof!"
            reason = "Amount mismatch against bank ledger"
        elif utr:
            hindi_warning = f"सावधान! UTR {utr} आपके बैंक अलर्ट में नहीं मिला। यह स्क्रीनशॉट नकली हो सकता है, सामान न दें!"
            english_warning = f"FAKE / UNVERIFIED! UTR {utr} was NOT found in your genuine bank alerts."
            reason = "UTR not found in bank alerts"
        else:
            hindi_warning = "सावधान! इस स्क्रीनशॉट में मान्य 12-अंक का UTR नंबर नहीं मिला। अपने बैंक ऐप में जांचें।"
            english_warning = "UNVERIFIED! Could not extract a valid 12-digit UTR from this screenshot."
            reason = "No 12-digit UTR detected"

        return {
            "verified": verified,
            "extracted_utr": utr,
            "extracted_amount": amount if amount is not None else (matched["amount"] if matched else None),
            "payer_name": payer_name or (matched["payer_name"] if matched else None),
            "payment_app": payment_app,
            "matched_bank_sender": matched["sender_header"] if matched else None,
            "reason": reason,
            "hindi_warning": hindi_warning,
            "english_warning": english_warning,
            "raw_text": raw_text,
            "engine": "FastAPI PaddleOCR + SQLite Ledger",
        }
