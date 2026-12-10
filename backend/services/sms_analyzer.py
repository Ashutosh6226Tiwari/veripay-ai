"""SMS smishing analyzer combining Indian TRAI DLT regex rules + trained TF-IDF Logistic Regression."""

from __future__ import annotations

import json
import math
import re
from collections import Counter
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

from models.train_scam_model import ARTIFACTS_DIR, tokenize, train_and_export

DLT_HEADER_REGEX = re.compile(r"^[A-Z]{2}-[A-Z0-9]{5,6}$")
MOBILE_NUMBER_REGEX = re.compile(r"^(\+91|91|0)?[6-9]\d{9}$")
UTR_12_REGEX = re.compile(r"(?<!\d)(\d{12})(?!\d)")
AMOUNT_REGEX = re.compile(r"(?:Rs\.?|INR|₹)\s*([0-9,]+(?:\.\d{1,2})?)", re.IGNORECASE)
SHORT_URL_REGEX = re.compile(
    r"(bit\.ly|tinyurl\.com|t\.co|cutt\.ly|rb\.gy|shorturl|ngrok|http://|https://\S*kyc|\S*verify\S*\.\w+)",
    re.IGNORECASE,
)
BANK_KEYWORDS = ("sbi", "hdfc", "icici", "axis", "pnb", "kotak", "paytm", "phonepe", "gpay", "upi", "bank", "kyc")
URGENCY_KEYWORDS = (
    "kyc expired", "kyc pending", "account blocked", "account suspended",
    "electricity", "disconnected tonight", "lottery", "won prize",
    "claim refund", "click link", "update pan", "anydesk", "teamviewer", "upi pin",
)


def is_valid_dlt_header(sender: str) -> bool:
    return bool(DLT_HEADER_REGEX.match(sender.strip().upper()))


def is_personal_mobile(sender: str) -> bool:
    cleaned = sender.strip().replace(" ", "").replace("-", "")
    return bool(MOBILE_NUMBER_REGEX.match(cleaned))


def extract_utr(text: str) -> Optional[str]:
    match = UTR_12_REGEX.search(text)
    if match:
        return match.group(1)
    spaced = re.search(r"(\d{4})\s+(\d{4})\s+(\d{4})", text)
    return "".join(spaced.groups()) if spaced else None


def extract_amount(text: str) -> Optional[float]:
    match = AMOUNT_REGEX.search(text)
    if not match:
        return None
    try:
        return float(match.group(1).replace(",", ""))
    except ValueError:
        return None


class SmsScamAnalyzer:
    def __init__(self) -> None:
        self._model_json: Optional[Dict[str, Any]] = None
        self._sklearn_clf = None
        self._sklearn_vec = None
        self._load_artifacts()

    def _load_artifacts(self) -> None:
        json_path = ARTIFACTS_DIR / "scam_sms_model.json"
        if not json_path.exists():
            train_and_export()

        with open(json_path, "r", encoding="utf-8") as f:
            self._model_json = json.load(f)

        pkl_model = ARTIFACTS_DIR / "scam_sms_model.pkl"
        pkl_vec = ARTIFACTS_DIR / "vectorizer.pkl"
        if pkl_model.exists() and pkl_vec.exists():
            try:
                import joblib
                self._sklearn_clf = joblib.load(pkl_model)
                self._sklearn_vec = joblib.load(pkl_vec)
            except Exception:
                self._sklearn_clf = None
                self._sklearn_vec = None

    @property
    def metrics(self) -> Dict[str, Any]:
        return (self._model_json or {}).get("metrics", {})

    def _predict_ml(self, sender: str, message: str) -> Tuple[float, List[str]]:
        combined_text = f"SENDER {sender.strip()} {message.strip()}"

        if self._sklearn_clf is not None and self._sklearn_vec is not None:
            vec = self._sklearn_vec.transform([combined_text])
            prob = float(self._sklearn_clf.predict_proba(vec)[0][1])
            top_tokens = self._top_contributing_tokens(combined_text)
            return prob, top_tokens

        model = self._model_json
        assert model is not None
        vocab: Dict[str, int] = model["vocabulary"]
        idf: List[float] = model["idf"]
        weights: List[float] = model["weights"]
        intercept = float(model["intercept"])

        counts = Counter(t for t in tokenize(combined_text) if t in vocab)
        if not counts:
            z = intercept
            return 1.0 / (1.0 + math.exp(-max(min(z, 30.0), -30.0))), []

        tfidf = {vocab[t]: c * idf[vocab[t]] for t, c in counts.items()}
        norm = math.sqrt(sum(v * v for v in tfidf.values())) or 1.0
        normalized = {idx: val / norm for idx, val in tfidf.items()}

        z = intercept + sum(weights[idx] * val for idx, val in normalized.items())
        prob = 1.0 / (1.0 + math.exp(-max(min(z, 30.0), -30.0)))
        top_tokens = self._top_contributing_tokens(combined_text)
        return prob, top_tokens

    def _top_contributing_tokens(self, combined_text: str, limit: int = 4) -> List[str]:
        model = self._model_json or {}
        vocab: Dict[str, int] = model.get("vocabulary", {})
        weights: List[float] = model.get("weights", [])
        seen = set()
        scored: List[Tuple[float, str]] = []
        for tok in tokenize(combined_text):
            if tok in vocab and tok not in seen and tok != "sender":
                seen.add(tok)
                w = weights[vocab[tok]]
                if w > 0.35:
                    scored.append((w, tok))
        scored.sort(reverse=True)
        return [tok for _, tok in scored[:limit]]

    def analyze(self, sender: str, message: str) -> Dict[str, Any]:
        flags: List[str] = []
        lower = message.lower()
        dlt_valid = is_valid_dlt_header(sender)
        is_mob = is_personal_mobile(sender)
        mentions_bank = any(k in lower for k in BANK_KEYWORDS)

        heuristic_boost = 0.0
        if is_mob and mentions_bank:
            flags.append("Personal 10-digit sender impersonating bank")
            heuristic_boost += 0.25
        elif sender.strip() and not dlt_valid and mentions_bank:
            flags.append("Unverified non-DLT sender ID")
            heuristic_boost += 0.12

        if SHORT_URL_REGEX.search(message):
            flags.append("Suspicious / phishing URL detected")
            heuristic_boost += 0.20

        matched_urgency = [kw for kw in URGENCY_KEYWORDS if kw in lower]
        if matched_urgency:
            flags.append(f"Urgency / KYC scare keyword ({matched_urgency[0]})")
            heuristic_boost += 0.15

        if any(w in lower for w in ("pin", "otp", "cvv")):
            flags.append("Requests sensitive UPI PIN / OTP")
            heuristic_boost += 0.15

        ml_prob, top_features = self._predict_ml(sender, message)
        combined_conf = min(0.99, max(ml_prob, min(0.95, ml_prob + heuristic_boost * 0.45)))
        is_scam = combined_conf >= 0.55 or (ml_prob >= 0.50 and len(flags) > 0)

        if top_features and is_scam:
            flags.append(f"ML scam tokens: {', '.join(top_features)}")

        if is_scam:
            hindi_warning = "सावधान! यह संदेश नकली (धोखाधड़ी) है। किसी भी लिंक पर क्लिक न करें और न ही पिन या ओटीपी बताएं।"
            english_warning = "Warning! This SMS is likely a phishing scam. Do not tap links, call back, or share your UPI PIN/OTP."
        else:
            hindi_warning = "यह संदेश सुरक्षित प्रतीत होता है, फिर भी किसी भी भुगतान की पुष्टि अपने बैंक ऐप में करें।"
            english_warning = "This message appears genuine based on DLT format and ML analysis. Verify balance in your official bank app."

        return {
            "is_scam": is_scam,
            "confidence": round(combined_conf, 4),
            "ml_probability": round(ml_prob, 4),
            "is_dlt_valid": dlt_valid,
            "extracted_utr": extract_utr(message),
            "extracted_amount": extract_amount(message),
            "flags": flags,
            "top_features": top_features,
            "english_warning": english_warning,
            "hindi_warning": hindi_warning,
            "engine": "FastAPI scikit-learn TF-IDF + LogisticRegression",
        }
