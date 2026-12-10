"""Weighted 0-100 Context Risk Engine matching the VeriPay-AI blueprint."""

from __future__ import annotations

from typing import Any, Dict, List, Optional

from database.db import find_scam_vpa


def compute_context_risk(
    is_on_call: bool,
    screen_share_app: Optional[str],
    upi_action: str,
    amount: float,
    payee_vpa: str,
) -> Dict[str, Any]:
    score = 0
    reasons_en: List[str] = []
    reasons_hi: List[str] = []

    if is_on_call:
        score += 45
        reasons_en.append("Active phone or WhatsApp call during UPI action (+45)")
        reasons_hi.append("UPI भुगतान के दौरान सक्रिय फोन या व्हाट्सएप कॉल (+45)")

    if screen_share_app and screen_share_app.strip():
        score += 50
        reasons_en.append(f"Remote screen-sharing app active: {screen_share_app} (+50)")
        reasons_hi.append(f"स्क्रीन-शेयरिंग ऐप सक्रिय: {screen_share_app} (+50)")

    if upi_action.strip().upper() == "COLLECT_REQUEST":
        score += 35
        reasons_en.append("Incoming UPI Collect Request asks for your PIN to debit money (+35)")
        reasons_hi.append("UPI कलेक्ट रिक्वेस्ट में पिन डालने से आपके खाते से पैसे कटेंगे (+35)")

    scam_match = find_scam_vpa(payee_vpa)
    if scam_match:
        score += 40
        reasons_en.append(
            f"Fraudulent UPI ID flagged ({scam_match['report_count']} reports: {scam_match['category']}) (+40)"
        )
        reasons_hi.append(
            f"संदिग्ध धोखाधड़ी UPI आईडी ({scam_match['report_count']} रिपोर्ट: {scam_match['category']}) (+40)"
        )

    final_score = min(score, 100)
    if final_score >= 70:
        risk_level = "CRITICAL"
        hindi_warning = "खतरा! कॉल पर रहते हुए या स्क्रीन शेयरिंग चालू होने पर UPI पिन बिल्कुल मत डालें। पैसा पाने के लिए पिन नहीं लगता!"
        english_warning = "CRITICAL DANGER! Never enter your UPI PIN while on a call or screen-sharing session. Receiving money never requires a PIN!"
    elif final_score >= 35:
        risk_level = "MEDIUM"
        hindi_warning = "सावधान! इस UPI लेनदेन में जोखिम के संकेत मिले हैं। पिन डालने से पहले जांच करें।"
        english_warning = "Caution! Risk cues detected for this UPI flow. Double-check before approving."
    else:
        risk_level = "LOW"
        hindi_warning = "सुरक्षित! अभी कोई सक्रिय कॉल, स्क्रीन-शेयरिंग या संदिग्ध UPI आईडी खतरा नहीं मिला।"
        english_warning = "Safe! No active call trap, screen-sharing app, or blacklisted scam VPA detected."

    return {
        "risk_score": final_score,
        "risk_level": risk_level,
        "reasons": reasons_en,
        "reasons_hindi": reasons_hi,
        "hindi_warning": hindi_warning,
        "english_warning": english_warning,
        "payee_vpa": payee_vpa,
        "amount": amount,
    }
