#!/usr/bin/env python3
"""
Offline training, hyperparameter tuning, baseline comparison, plot generation,
parity sample export, and Android JSON export for VeriPay-AI's text-only
word(1-2) + char(3-5) TF-IDF + balanced Logistic Regression smishing classifier.

Run from project root:
    python3 ml/train_smishing.py
"""

from __future__ import annotations

import csv
import json
import math
import platform
import random
import re
import struct
import subprocess
import sys
import zlib
from collections import Counter
from pathlib import Path
from typing import Any, Dict, List, Sequence, Tuple

SEED = 42
ML_DIR = Path(__file__).resolve().parent
ROOT_DIR = ML_DIR.parent
DATA_DIR = ML_DIR / "data"
OUTPUT_DIR = ML_DIR / "outputs"
ANDROID_ASSET_PATH = ROOT_DIR / "app" / "src" / "main" / "assets" / "smishing_model.json"
REQ_PATH = ML_DIR / "requirements.txt"

WORD_TOKEN_PATTERN = r"[a-z0-9\u0900-\u097f]+"
WORD_TOKEN_RE = re.compile(WORD_TOKEN_PATTERN)
WS_RE = re.compile(r"\s+")

SYNTHETIC_DISCLAIMER = (
    "All messages in ml/data/smishing_dataset.csv are synthetic (source=synthetic, real=0). "
    "Reported metrics reflect performance on this synthetic benchmark only and do NOT represent real-world accuracy."
)

# ---------------------------------------------------------------------------
# Exact Mirror of Android SecurityParsers.kt (Baseline A: Rules Only)
# ---------------------------------------------------------------------------
DLT_HEADER_RE = re.compile(r"^[A-Z]{2}-[A-Z0-9]{5,6}$")
MOBILE_NUMBER_RE = re.compile(r"^(\+91|91|0)?[6-9]\d{9}$")
SHORT_URL_RE = re.compile(
    r"(bit\.ly|tinyurl\.com|t\.co|cutt\.ly|rb\.gy|shorturl|ngrok|http://|https://\S*kyc|\S*verify\S*\.\w+)",
    re.IGNORECASE,
)
BANK_BRAND_KEYWORDS = [
    "sbi", "hdfc", "icici", "axis", "pnb", "kotak", "paytm", "phonepe", "gpay", "upi", "bank", "kyc",
]
URGENCY_SCAM_KEYWORDS = [
    "kyc expired", "kyc pending", "account blocked", "account suspended",
    "electricity", "disconnected tonight", "lottery", "won prize", "claim refund",
    "click link", "update pan", "anydesk", "teamviewer", "upi pin",
]


def evaluate_security_parsers_rules(sender: str, message: str) -> Tuple[int, float, List[str]]:
    """Exact Python mirror of SecurityParsers.evaluateSmsHeuristics() in Kotlin."""
    flags: List[str] = []
    score = 0.05
    lower = message.lower()
    cleaned_sender = sender.strip().upper()
    dlt_valid = bool(DLT_HEADER_RE.match(cleaned_sender))
    cleaned_mobile = sender.strip().replace(" ", "").replace("-", "")
    is_mobile = bool(MOBILE_NUMBER_RE.match(cleaned_mobile))
    mentions_bank = any(kw in lower for kw in BANK_BRAND_KEYWORDS)

    if is_mobile and mentions_bank:
        flags.append("Personal 10-digit sender impersonating bank")
        score += 0.45
    elif sender.strip() and (not dlt_valid) and mentions_bank:
        flags.append("Unverified non-DLT sender ID")
        score += 0.25

    if SHORT_URL_RE.search(message):
        flags.append("Suspicious / phishing URL detected")
        score += 0.35

    matched_urgency = [kw for kw in URGENCY_SCAM_KEYWORDS if kw in lower]
    if matched_urgency:
        flags.append(f"Urgency or KYC scare tactic ({matched_urgency[0]})")
        score += 0.30

    if ("pin" in lower) or ("otp" in lower) or ("cvv" in lower):
        flags.append("Asks for sensitive PIN / OTP")
        score += 0.25

    score = max(0.0, min(0.99, score))
    pred = 1 if score >= 0.70 else 0
    return pred, score, flags


# ---------------------------------------------------------------------------
# Text Normalization & Shared Tokenization (100% Parity with Kotlin)
# ---------------------------------------------------------------------------
def normalize_text(text: str) -> str:
    return WS_RE.sub(" ", text.strip().lower())


def extract_word_ngrams(norm_text: str) -> List[str]:
    words = WORD_TOKEN_RE.findall(norm_text)
    tokens = list(words)
    for i in range(len(words) - 1):
        tokens.append(f"{words[i]} {words[i + 1]}")
    return tokens


def extract_char_ngrams(norm_text: str, n_min: int = 3, n_max: int = 5) -> List[str]:
    length = len(norm_text)
    out: List[str] = []
    for n in range(n_min, n_max + 1):
        if length < n:
            continue
        for i in range(length - n + 1):
            out.append(norm_text[i : i + n])
    return out


# ---------------------------------------------------------------------------
# Dependency Resolution (scikit-learn first, pip install, exact stdlib fallback)
# ---------------------------------------------------------------------------
def try_load_scientific_stack() -> Tuple[bool, Dict[str, str]]:
    def _import_all():
        import joblib  # type: ignore
        import matplotlib  # type: ignore
        import numpy  # type: ignore
        import pandas  # type: ignore
        import sklearn  # type: ignore

        return {
            "python": platform.python_version(),
            "scikit-learn": sklearn.__version__,
            "pandas": pandas.__version__,
            "numpy": numpy.__version__,
            "matplotlib": matplotlib.__version__,
            "joblib": joblib.__version__,
        }

    try:
        return True, _import_all()
    except Exception:
        pass

    print("[ENV] Scientific ML packages not pre-installed; attempting pip install -r ml/requirements.txt ...")
    try:
        proc = subprocess.run(
            [sys.executable, "-m", "pip", "install", "-q", "-r", str(REQ_PATH)],
            capture_output=True,
            text=True,
            timeout=120,
        )
        if proc.returncode == 0:
            return True, _import_all()
        print(f"[ENV] pip install did not succeed (exit {proc.returncode}): {(proc.stderr or proc.stdout).strip()[:240]}")
    except Exception as exc:
        print(f"[ENV] pip install unavailable ({exc})")

    return False, {"python": platform.python_version(), "scikit-learn": "not installed (fallback used)"}


# ---------------------------------------------------------------------------
# Metrics Computation (Exact, No Rounding Up)
# ---------------------------------------------------------------------------
def compute_roc_curve_and_auc(
    y_true: Sequence[int],
    y_prob: Sequence[float],
) -> Tuple[List[float], List[float], float]:
    pairs = sorted(zip(y_prob, y_true), key=lambda x: x[0], reverse=True)
    total_pos = sum(1 for y in y_true if y == 1)
    total_neg = sum(1 for y in y_true if y == 0)
    if total_pos == 0 or total_neg == 0:
        return [0.0, 1.0], [0.0, 1.0], 0.0

    fprs = [0.0]
    tprs = [0.0]
    tp = 0
    fp = 0
    i = 0
    n = len(pairs)
    while i < n:
        thresh = pairs[i][0]
        while i < n and pairs[i][0] == thresh:
            if pairs[i][1] == 1:
                tp += 1
            else:
                fp += 1
            i += 1
        fprs.append(fp / total_neg)
        tprs.append(tp / total_pos)

    auc = 0.0
    for j in range(1, len(fprs)):
        auc += (fprs[j] - fprs[j - 1]) * (tprs[j] + tprs[j - 1]) * 0.5
    return fprs, tprs, auc


def compute_binary_metrics(
    y_true: Sequence[int],
    y_pred: Sequence[int],
    y_prob: Sequence[float],
) -> Dict[str, Any]:
    tp = sum(1 for yt, yp in zip(y_true, y_pred) if yt == 1 and yp == 1)
    tn = sum(1 for yt, yp in zip(y_true, y_pred) if yt == 0 and yp == 0)
    fp = sum(1 for yt, yp in zip(y_true, y_pred) if yt == 0 and yp == 1)
    fn = sum(1 for yt, yp in zip(y_true, y_pred) if yt == 1 and yp == 0)
    total = max(1, tp + tn + fp + fn)

    acc = (tp + tn) / total
    prec_1 = tp / (tp + fp) if (tp + fp) else 0.0
    rec_1 = tp / (tp + fn) if (tp + fn) else 0.0
    f1_1 = (2 * prec_1 * rec_1 / (prec_1 + rec_1)) if (prec_1 + rec_1) else 0.0

    prec_0 = tn / (tn + fn) if (tn + fn) else 0.0
    rec_0 = tn / (tn + fp) if (tn + fp) else 0.0
    f1_0 = (2 * prec_0 * rec_0 / (prec_0 + rec_0)) if (prec_0 + rec_0) else 0.0

    support_0 = tn + fp
    support_1 = tp + fn
    macro_f1 = 0.5 * (f1_0 + f1_1)
    weighted_f1 = (support_0 * f1_0 + support_1 * f1_1) / total
    _, _, roc_auc = compute_roc_curve_and_auc(y_true, y_prob)

    return {
        "n_samples": len(y_true),
        "accuracy": round(acc, 6),
        "precision_scam": round(prec_1, 6),
        "recall_scam": round(rec_1, 6),
        "f1_scam": round(f1_1, 6),
        "precision_genuine": round(prec_0, 6),
        "recall_genuine": round(rec_0, 6),
        "f1_genuine": round(f1_0, 6),
        "macro_f1": round(macro_f1, 6),
        "weighted_f1": round(weighted_f1, 6),
        "roc_auc": round(roc_auc, 6),
        "confusion_matrix": {"TN": tn, "FP": fp, "FN": fn, "TP": tp},
    }


def format_classification_report(
    full_m: Dict[str, Any],
    hard_m: Dict[str, Any],
    rules_full: Dict[str, Any],
    rules_hard: Dict[str, Any],
    backend_str: str,
    provisional: bool,
    best_c: float,
    threshold: float,
) -> str:
    def block(title: str, m: Dict[str, Any]) -> str:
        cm = m["confusion_matrix"]
        s0 = cm["TN"] + cm["FP"]
        s1 = cm["TP"] + cm["FN"]
        return "\n".join([
            f"=== {title} (n={m['n_samples']}) ===",
            f"{'Class':<14} {'Precision':>10} {'Recall':>10} {'F1-Score':>10} {'Support':>9}",
            f"{'Genuine (0)':<14} {m['precision_genuine']:>10.4f} {m['recall_genuine']:>10.4f} {m['f1_genuine']:>10.4f} {s0:>9d}",
            f"{'Scam (1)':<14} {m['precision_scam']:>10.4f} {m['recall_scam']:>10.4f} {m['f1_scam']:>10.4f} {s1:>9d}",
            f"{'Accuracy':<14} {'':>10} {'':>10} {m['accuracy']:>10.4f} {m['n_samples']:>9d}",
            f"{'Macro F1':<14} {'':>10} {'':>10} {m['macro_f1']:>10.4f} {m['n_samples']:>9d}",
            f"{'Weighted F1':<14} {'':>10} {'':>10} {m['weighted_f1']:>10.4f} {m['n_samples']:>9d}",
            f"ROC-AUC: {m['roc_auc']:.4f} | Confusion Matrix: TN={cm['TN']} FP={cm['FP']} FN={cm['FN']} TP={cm['TP']}",
            "",
        ])

    header = [
        "VeriPay-AI Smishing Classifier — Locked Test Set Classification Report",
        f"Backend: {backend_str} | Provisional: {provisional} | Seed: {SEED}",
        f"Tuned C: {best_c} | Tuned Threshold (Val): {threshold:.2f}",
        f"NOTE: {SYNTHETIC_DISCLAIMER}",
        "",
    ]
    return "\n".join(
        header
        + [
            block("TF-IDF (Word 1-2 + Char 3-5) + LogReg — FULL TEST SET", full_m),
            block("TF-IDF (Word 1-2 + Char 3-5) + LogReg — HARD SUBSET", hard_m),
            block("Baseline: SecurityParsers Rules Only — FULL TEST SET", rules_full),
            block("Baseline: SecurityParsers Rules Only — HARD SUBSET", rules_hard),
        ]
    )


# ---------------------------------------------------------------------------
# Pure-Python Exact Implementation (Fallback when scikit-learn is unavailable)
# ---------------------------------------------------------------------------
class PureTfidfBlock:
    """Exact scikit-learn TfidfVectorizer parity: sublinear_tf=True, smooth_idf=True, L2 norm."""

    def __init__(self, mode: str, min_df: int = 2, max_features: int | None = None):
        self.mode = mode  # "word" or "char"
        self.min_df = min_df
        self.max_features = max_features
        self.vocabulary: Dict[str, int] = {}
        self.idf: List[float] = []

    def _tokens(self, norm_text: str) -> List[str]:
        if self.mode == "word":
            return extract_word_ngrams(norm_text)
        return extract_char_ngrams(norm_text, 3, 5)

    def fit_transform(self, norm_texts: Sequence[str]) -> List[Dict[int, float]]:
        n_docs = len(norm_texts)
        df = Counter()
        tf_total = Counter()
        per_doc_counts: List[Counter] = []
        for t in norm_texts:
            c = Counter(self._tokens(t))
            per_doc_counts.append(c)
            for tok, cnt in c.items():
                df[tok] += 1
                tf_total[tok] += cnt

        candidates = [tok for tok, d in df.items() if d >= self.min_df]
        if self.max_features is not None and len(candidates) > self.max_features:
            candidates.sort(key=lambda tok: (-tf_total[tok], tok))
            candidates = candidates[: self.max_features]
        candidates.sort()

        self.vocabulary = {tok: idx for idx, tok in enumerate(candidates)}
        # scikit-learn smooth_idf=True formula: ln((1 + n) / (1 + df)) + 1.0
        self.idf = [math.log((1.0 + n_docs) / (1.0 + df[tok])) + 1.0 for tok in candidates]
        return [self._vectorize_counter(c) for c in per_doc_counts]

    def transform(self, norm_texts: Sequence[str]) -> List[Dict[int, float]]:
        return [self._vectorize_counter(Counter(self._tokens(t))) for t in norm_texts]

    def _vectorize_counter(self, counts: Counter) -> Dict[int, float]:
        vec: Dict[int, float] = {}
        sum_sq = 0.0
        for tok, cnt in counts.items():
            idx = self.vocabulary.get(tok)
            if idx is None:
                continue
            tf_val = 1.0 + math.log(float(cnt))  # sublinear_tf=True
            v = tf_val * self.idf[idx]
            vec[idx] = v
            sum_sq += v * v
        if sum_sq > 0.0:
            inv_norm = 1.0 / math.sqrt(sum_sq)
            for idx in vec:
                vec[idx] *= inv_norm
        return vec


class PureBalancedLogReg:
    """
    Exact balanced L2-regularized Logistic Regression minimizing:
      sum_i sample_w[i] * log(1 + exp(-y_signed[i] * (w.x_i + b))) + (0.5 / C) * ||w||^2
    Optimized with deterministic Nesterov-accelerated gradient descent + adaptive line step.
    """

    def __init__(self, c_reg: float = 1.0, max_iter: int = 1000, seed: int = SEED):
        self.c_reg = c_reg
        self.max_iter = max_iter
        self.seed = seed
        self.weights: List[float] = []
        self.intercept: float = 0.0

    @staticmethod
    def _sigmoid(z: float) -> float:
        if z >= 30.0:
            return 1.0 - 1e-13
        if z <= -30.0:
            return 1e-13
        return 1.0 / (1.0 + math.exp(-z))

    def fit(self, X: Sequence[Dict[int, float]], y: Sequence[int], n_features: int) -> None:
        n = len(y)
        n_pos = sum(1 for yi in y if yi == 1)
        n_neg = n - n_pos
        w_pos = n / (2.0 * max(1, n_pos))
        w_neg = n / (2.0 * max(1, n_neg))
        sample_w = [w_pos if yi == 1 else w_neg for yi in y]

        w = [0.0] * n_features
        b = 0.0
        vw = [0.0] * n_features
        vb = 0.0
        inv_c = 1.0 / self.c_reg
        scale = 1.0 / max(1, n)
        lr = 2.0
        momentum = 0.85

        def loss_and_grad(cur_w: List[float], cur_b: float) -> Tuple[float, List[float], float]:
            grad_w = [inv_c * wi for wi in cur_w]
            grad_b = 0.0
            total_loss = 0.5 * inv_c * sum(wi * wi for wi in cur_w)
            for xi, yi, sw in zip(X, y, sample_w):
                z = cur_b
                for idx, val in xi.items():
                    z += cur_w[idx] * val
                p = self._sigmoid(z)
                diff = sw * (p - yi)
                grad_b += diff
                for idx, val in xi.items():
                    grad_w[idx] += diff * val
                # numerically stable log-loss
                if yi == 1:
                    total_loss += sw * math.log1p(math.exp(-max(-30.0, min(30.0, z))))
                else:
                    total_loss += sw * math.log1p(math.exp(max(-30.0, min(30.0, z))))
            return total_loss * scale, [g * scale for g in grad_w], grad_b * scale

        prev_loss = float("inf")
        for it in range(self.max_iter):
            look_w = [w[j] + momentum * vw[j] for j in range(n_features)]
            look_b = b + momentum * vb
            loss, gw, gb = loss_and_grad(look_w, look_b)
            if loss > prev_loss * 1.0001 and lr > 0.05:
                lr *= 0.5
                vw = [0.0] * n_features
                vb = 0.0
                continue
            grad_norm = math.sqrt(gb * gb + sum(g * g for g in gw))
            if grad_norm < 1e-6 and it > 25:
                break
            prev_loss = loss
            for j in range(n_features):
                vw[j] = momentum * vw[j] - lr * gw[j]
                w[j] += vw[j]
            vb = momentum * vb - lr * gb
            b += vb

        self.weights = w
        self.intercept = b

    def predict_proba(self, X: Sequence[Dict[int, float]]) -> List[float]:
        probs: List[float] = []
        w = self.weights
        b = self.intercept
        for xi in X:
            z = b
            for idx, val in xi.items():
                z += w[idx] * val
            probs.append(self._sigmoid(z))
        return probs


def concat_sparse_blocks(
    word_vecs: Sequence[Dict[int, float]],
    char_vecs: Sequence[Dict[int, float]],
    word_dim: int,
) -> List[Dict[int, float]]:
    combined: List[Dict[int, float]] = []
    for wv, cv in zip(word_vecs, char_vecs):
        row = dict(wv)
        for idx, val in cv.items():
            row[word_dim + idx] = val
        combined.append(row)
    return combined


# ---------------------------------------------------------------------------
# Pure-Python Crisp PNG Renderer (Fallback when matplotlib is unavailable)
# ---------------------------------------------------------------------------
FONT_5X7: Dict[str, List[str]] = {
    "0": ["01110", "10001", "10011", "10101", "11001", "10001", "01110"],
    "1": ["00100", "01100", "00100", "00100", "00100", "00100", "01110"],
    "2": ["01110", "10001", "00001", "00010", "00100", "01000", "11111"],
    "3": ["11110", "00001", "00001", "01110", "00001", "00001", "11110"],
    "4": ["00010", "00110", "01010", "10010", "11111", "00010", "00010"],
    "5": ["11111", "10000", "11110", "00001", "00001", "10001", "01110"],
    "6": ["00110", "01000", "10000", "11110", "10001", "10001", "01110"],
    "7": ["11111", "00001", "00010", "00100", "01000", "01000", "01000"],
    "8": ["01110", "10001", "10001", "01110", "10001", "10001", "01110"],
    "9": ["01110", "10001", "10001", "01111", "00001", "00010", "01100"],
    "A": ["01110", "10001", "10001", "11111", "10001", "10001", "10001"],
    "B": ["11110", "10001", "10001", "11110", "10001", "10001", "11110"],
    "C": ["01110", "10001", "10000", "10000", "10000", "10001", "01110"],
    "D": ["11100", "10010", "10001", "10001", "10001", "10010", "11100"],
    "E": ["11111", "10000", "10000", "11110", "10000", "10000", "11111"],
    "F": ["11111", "10000", "10000", "11110", "10000", "10000", "10000"],
    "G": ["01110", "10001", "10000", "10111", "10001", "10001", "01110"],
    "H": ["10001", "10001", "10001", "11111", "10001", "10001", "10001"],
    "I": ["01110", "00100", "00100", "00100", "00100", "00100", "01110"],
    "L": ["10000", "10000", "10000", "10000", "10000", "10000", "11111"],
    "M": ["10001", "11011", "10101", "10101", "10001", "10001", "10001"],
    "N": ["10001", "11001", "10101", "10011", "10001", "10001", "10001"],
    "O": ["01110", "10001", "10001", "10001", "10001", "10001", "01110"],
    "P": ["11110", "10001", "10001", "11110", "10000", "10000", "10000"],
    "R": ["11110", "10001", "10001", "11110", "10100", "10010", "10001"],
    "S": ["01111", "10000", "10000", "01110", "00001", "00001", "11110"],
    "T": ["11111", "00100", "00100", "00100", "00100", "00100", "00100"],
    "U": ["10001", "10001", "10001", "10001", "10001", "10001", "01110"],
    "V": ["10001", "10001", "10001", "10001", "10001", "01010", "00100"],
    "X": ["10001", "10001", "01010", "00100", "01010", "10001", "10001"],
    "Y": ["10001", "10001", "01010", "00100", "00100", "00100", "00100"],
    ".": ["00000", "00000", "00000", "00000", "00000", "01100", "01100"],
    ":": ["00000", "01100", "01100", "00000", "01100", "01100", "00000"],
    "=": ["00000", "00000", "11111", "00000", "11111", "00000", "00000"],
    "-": ["00000", "00000", "00000", "11111", "00000", "00000", "00000"],
    "(": ["00010", "00100", "01000", "01000", "01000", "00100", "00010"],
    ")": ["01000", "00100", "00010", "00010", "00010", "00100", "01000"],
    " ": ["00000", "00000", "00000", "00000", "00000", "00000", "00000"],
}


class SimpleCanvas:
    def __init__(self, width: int, height: int, bg: Tuple[int, int, int] = (255, 255, 255)):
        self.w = width
        self.h = height
        self.buf = bytearray(bg * (width * height))

    def set_px(self, x: int, y: int, col: Tuple[int, int, int]) -> None:
        if 0 <= x < self.w and 0 <= y < self.h:
            i = (y * self.w + x) * 3
            self.buf[i] = col[0]
            self.buf[i + 1] = col[1]
            self.buf[i + 2] = col[2]

    def fill_rect(self, x0: int, y0: int, x1: int, y1: int, col: Tuple[int, int, int]) -> None:
        for y in range(max(0, y0), min(self.h, y1)):
            for x in range(max(0, x0), min(self.w, x1)):
                self.set_px(x, y, col)

    def stroke_rect(self, x0: int, y0: int, x1: int, y1: int, col: Tuple[int, int, int], t: int = 2) -> None:
        self.fill_rect(x0, y0, x1, y0 + t, col)
        self.fill_rect(x0, y1 - t, x1, y1, col)
        self.fill_rect(x0, y0, x0 + t, y1, col)
        self.fill_rect(x1 - t, y0, x1, y1, col)

    def draw_line(self, x0: int, y0: int, x1: int, y1: int, col: Tuple[int, int, int], t: int = 2) -> None:
        steps = max(1, int(max(abs(x1 - x0), abs(y1 - y0))))
        for s in range(steps + 1):
            x = int(round(x0 + (x1 - x0) * s / steps))
            y = int(round(y0 + (y1 - y0) * s / steps))
            for dy in range(-t // 2, t // 2 + 1):
                for dx in range(-t // 2, t // 2 + 1):
                    self.set_px(x + dx, y + dy, col)

    def draw_text(self, x: int, y: int, text: str, col: Tuple[int, int, int], scale: int = 2) -> None:
        cx = x
        for ch in text.upper():
            glyph = FONT_5X7.get(ch, FONT_5X7[" "])
            for r, row_bits in enumerate(glyph):
                for c, bit in enumerate(row_bits):
                    if bit == "1":
                        self.fill_rect(cx + c * scale, y + r * scale, cx + (c + 1) * scale, y + (r + 1) * scale, col)
            cx += 6 * scale

    def save_png(self, path: Path) -> None:
        def chunk(tag: bytes, data: bytes) -> bytes:
            return struct.pack("!I", len(data)) + tag + data + struct.pack("!I", zlib.crc32(tag + data) & 0xFFFFFFFF)

        raw = bytearray()
        stride = self.w * 3
        for y in range(self.h):
            raw.append(0)  # filter type 0
            raw.extend(self.buf[y * stride : (y + 1) * stride])
        ihdr = struct.pack("!IIBBBBB", self.w, self.h, 8, 2, 0, 0, 0)
        png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", zlib.compress(bytes(raw), 6)) + chunk(b"IEND", b"")
        path.write_bytes(png)


def save_plots(
    use_matplotlib: bool,
    cm: Dict[str, int],
    fprs: Sequence[float],
    tprs: Sequence[float],
    auc: float,
    provisional: bool,
) -> None:
    cm_path = OUTPUT_DIR / "confusion_matrix.png"
    roc_path = OUTPUT_DIR / "roc_curve.png"
    suffix = " (SYNTHETIC · PROVISIONAL)" if provisional else " (SYNTHETIC)"

    if use_matplotlib:
        import matplotlib  # type: ignore

        matplotlib.use("Agg")
        import matplotlib.pyplot as plt  # type: ignore

        mat = [[cm["TN"], cm["FP"]], [cm["FN"], cm["TP"]]]
        fig, ax = plt.subplots(figsize=(5.5, 4.8), dpi=150)
        im = ax.imshow(mat, cmap="Blues")
        fig.colorbar(im, ax=ax)
        ax.set_xticks([0, 1], ["Pred Genuine (0)", "Pred Scam (1)"])
        ax.set_yticks([0, 1], ["True Genuine (0)", "True Scam (1)"])
        ax.set_title(f"Confusion Matrix{suffix}")
        thresh_c = max(cm["TN"], cm["FP"], cm["FN"], cm["TP"]) / 2.0
        labels = [["TN", "FP"], ["FN", "TP"]]
        for r in range(2):
            for c in range(2):
                val = mat[r][c]
                ax.text(
                    c, r, f"{labels[r][c]} = {val}",
                    ha="center", va="center",
                    color="white" if val > thresh_c else "black",
                    fontsize=12, fontweight="bold",
                )
        fig.tight_layout()
        fig.savefig(cm_path)
        plt.close(fig)

        fig, ax = plt.subplots(figsize=(5.5, 4.8), dpi=150)
        ax.plot(fprs, tprs, color="#0B875B", lw=2.2, label=f"TF-IDF + LogReg (AUC = {auc:.4f})")
        ax.plot([0, 1], [0, 1], color="#64748B", lw=1.2, linestyle="--", label="Chance")
        ax.set_xlabel("False Positive Rate")
        ax.set_ylabel("True Positive Rate")
        ax.set_title(f"ROC Curve{suffix}")
        ax.legend(loc="lower right")
        ax.grid(alpha=0.3)
        fig.tight_layout()
        fig.savefig(roc_path)
        plt.close(fig)
        return

    # Pure-Python crisp PNG fallback
    c1 = SimpleCanvas(640, 520, (250, 252, 251))
    c1.draw_text(40, 22, f"CONFUSION MATRIX{suffix}", (15, 43, 70), scale=2)
    cells = [
        (0, 0, "TN", cm["TN"], (220, 252, 231), (11, 135, 91)),
        (1, 0, "FP", cm["FP"], (254, 226, 226), (200, 30, 30)),
        (0, 1, "FN", cm["FN"], (254, 243, 199), (180, 83, 9)),
        (1, 1, "TP", cm["TP"], (219, 234, 254), (15, 43, 70)),
    ]
    c1.draw_text(185, 76, "PRED GENUINE", (71, 85, 105), scale=2)
    c1.draw_text(410, 76, "PRED SCAM", (71, 85, 105), scale=2)
    c1.draw_text(22, 185, "TRUE 0", (71, 85, 105), scale=2)
    c1.draw_text(22, 365, "TRUE 1", (71, 85, 105), scale=2)
    for col_i, row_i, tag, val, fill_c, txt_c in cells:
        x0 = 140 + col_i * 225
        y0 = 110 + row_i * 180
        c1.fill_rect(x0, y0, x0 + 210, y0 + 165, fill_c)
        c1.stroke_rect(x0, y0, x0 + 210, y0 + 165, txt_c, 2)
        c1.draw_text(x0 + 35, y0 + 45, f"{tag} = {val}", txt_c, scale=3)
    c1.save_png(cm_path)

    c2 = SimpleCanvas(640, 520, (250, 252, 251))
    c2.draw_text(40, 22, f"ROC CURVE  AUC={auc:.4f}{suffix}", (15, 43, 70), scale=2)
    px0, py0, px1, py1 = 90, 75, 590, 445
    c2.fill_rect(px0, py0, px1, py1, (255, 255, 255))
    c2.stroke_rect(px0, py0, px1, py1, (100, 116, 139), 2)
    for step in range(1, 5):
        gx = px0 + int((px1 - px0) * step / 5)
        gy = py0 + int((py1 - py0) * step / 5)
        c2.draw_line(gx, py0, gx, py1, (226, 232, 240), 1)
        c2.draw_line(px0, gy, px1, gy, (226, 232, 240), 1)
    # Diagonal chance line
    for d in range(0, 40, 2):
        xa = px0 + int((px1 - px0) * d / 40)
        ya = py1 - int((py1 - py0) * d / 40)
        xb = px0 + int((px1 - px0) * (d + 1) / 40)
        yb = py1 - int((py1 - py0) * (d + 1) / 40)
        c2.draw_line(xa, ya, xb, yb, (148, 163, 184), 2)
    # ROC curve polyline
    pts = [
        (px0 + int(round(f * (px1 - px0))), py1 - int(round(t * (py1 - py0))))
        for f, t in zip(fprs, tprs)
    ]
    for a, b in zip(pts, pts[1:]):
        c2.draw_line(a[0], a[1], b[0], b[1], (11, 135, 91), 3)
    c2.draw_text(230, 470, "FALSE POSITIVE RATE", (71, 85, 105), scale=2)
    c2.draw_text(20, 75, "1.0", (71, 85, 105), scale=2)
    c2.draw_text(20, 430, "0.0", (71, 85, 105), scale=2)
    c2.draw_text(555, 455, "1.0", (71, 85, 105), scale=2)
    c2.save_png(roc_path)


# ---------------------------------------------------------------------------
# Data Loading & Main Pipeline
# ---------------------------------------------------------------------------
def load_split(path: Path) -> List[Dict[str, str]]:
    with path.open("r", encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f))


def select_multilingual_parity_samples(
    test_rows: Sequence[Dict[str, str]],
    probs: Sequence[float],
    n_total: int = 20,
) -> List[Dict[str, Any]]:
    """Select 20 test rows with >=5 Devanagari (hi) and >=5 Hinglish (hinglish), diverse labels/difficulty."""
    indexed = list(zip(test_rows, probs))
    rng = random.Random(SEED)

    def pick_from(lang: str, count: int, used_ids: set) -> List[Tuple[Dict[str, str], float]]:
        pool = [(r, p) for r, p in indexed if r["language"] == lang and r["id"] not in used_ids]
        # Prefer mix of hard/easy and scam/genuine
        pool.sort(key=lambda rp: (rp[0]["difficulty"] != "hard", int(rp[0]["label"]), rp[0]["id"]))
        # Interleave scam & genuine
        scams = [rp for rp in pool if int(rp[0]["label"]) == 1]
        gens = [rp for rp in pool if int(rp[0]["label"]) == 0]
        rng.shuffle(scams)
        rng.shuffle(gens)
        chosen: List[Tuple[Dict[str, str], float]] = []
        while len(chosen) < count and (scams or gens):
            if scams and len(chosen) < count:
                chosen.append(scams.pop())
            if gens and len(chosen) < count:
                chosen.append(gens.pop())
        for r, _ in chosen:
            used_ids.add(r["id"])
        return chosen

    used: set = set()
    chosen: List[Tuple[Dict[str, str], float]] = []
    chosen.extend(pick_from("hi", 6, used))
    chosen.extend(pick_from("hinglish", 6, used))
    chosen.extend(pick_from("en", n_total - len(chosen), used))

    assert sum(1 for r, _ in chosen if r["language"] == "hi") >= 5
    assert sum(1 for r, _ in chosen if r["language"] == "hinglish") >= 5
    assert len(chosen) == n_total

    return [
        {
            "id": r["id"],
            "sender": r["sender"],
            "text": r["text"],
            "language": r["language"],
            "difficulty": r["difficulty"],
            "scam_type": r["scam_type"],
            "true_label": int(r["label"]),
            "python_probability": float(p),
        }
        for r, p in chosen
    ]


def verify_escalation_band(threshold: float) -> Dict[str, Any]:
    """Ensure Gemini escalation band [low, high] brackets the tuned threshold cleanly."""
    low = 0.30
    high = 0.70
    adjusted = False
    if threshold - low < 0.10:
        low = max(0.10, round(threshold - 0.15, 2))
        adjusted = True
    if high - threshold < 0.10:
        high = min(0.90, round(threshold + 0.15, 2))
        adjusted = True
    return {
        "low": low,
        "high": high,
        "default_band": [0.30, 0.70],
        "tuned_threshold": round(threshold, 4),
        "threshold_inside_band": low < threshold < high,
        "adjusted_for_threshold": adjusted,
        "extra_trigger": "Also escalates to Gemini in Hybrid mode when SecurityParsers rules disagree with ML verdict.",
    }


def train_with_sklearn(
    train_texts: List[str],
    y_train: List[int],
    val_texts: List[str],
    y_val: List[int],
    test_texts: List[str],
) -> Dict[str, Any]:
    import joblib  # type: ignore
    import numpy as np  # type: ignore
    from sklearn.feature_extraction.text import TfidfVectorizer  # type: ignore
    from sklearn.linear_model import LogisticRegression  # type: ignore
    from sklearn.metrics import f1_score  # type: ignore
    from sklearn.model_selection import StratifiedKFold  # type: ignore
    from sklearn.pipeline import FeatureUnion, Pipeline  # type: ignore

    c_grid = [0.25, 0.5, 1.0, 2.0, 4.0]
    skf = StratifiedKFold(n_splits=5, shuffle=True, random_state=SEED)
    y_train_arr = np.array(y_train)

    def make_pipeline(c_val: float) -> Pipeline:
        word_vec = TfidfVectorizer(
            analyzer="word",
            ngram_range=(1, 2),
            token_pattern=WORD_TOKEN_PATTERN,
            lowercase=False,  # already normalized with normalize_text()
            sublinear_tf=True,
            norm="l2",
            smooth_idf=True,
            min_df=2,
            max_features=3500,
        )
        char_vec = TfidfVectorizer(
            analyzer="char",
            ngram_range=(3, 5),
            lowercase=False,
            sublinear_tf=True,
            norm="l2",
            smooth_idf=True,
            min_df=3,
            max_features=6500,
        )
        return Pipeline([
            ("features", FeatureUnion([("word", word_vec), ("char", char_vec)])),
            ("clf", LogisticRegression(C=c_val, class_weight="balanced", max_iter=1000, random_state=SEED)),
        ])

    cv_results: Dict[str, Any] = {}
    best_c = 1.0
    best_cv_mean = -1.0
    best_fold_scores: List[float] = []

    for c_val in c_grid:
        fold_f1s: List[float] = []
        for tr_idx, va_idx in skf.split(train_texts, y_train_arr):
            pipe = make_pipeline(c_val)
            X_tr = [train_texts[i] for i in tr_idx]
            y_tr = [y_train[i] for i in tr_idx]
            X_va = [train_texts[i] for i in va_idx]
            y_va = [y_train[i] for i in va_idx]
            pipe.fit(X_tr, y_tr)
            preds = pipe.predict(X_va)
            fold_f1s.append(float(f1_score(y_va, preds, pos_label=1)))
        mean_f1 = float(np.mean(fold_f1s))
        std_f1 = float(np.std(fold_f1s))
        cv_results[str(c_val)] = {"fold_f1": [round(s, 6) for s in fold_f1s], "mean_f1": round(mean_f1, 6), "std_f1": round(std_f1, 6)}
        if mean_f1 > best_cv_mean:
            best_cv_mean = mean_f1
            best_c = c_val
            best_fold_scores = fold_f1s

    # Fit on full train split with best_c; tune threshold strictly on val split
    final_pipe = make_pipeline(best_c)
    final_pipe.fit(train_texts, y_train)
    val_probs = [float(p) for p in final_pipe.predict_proba(val_texts)[:, 1]]

    best_thresh = 0.50
    best_val_f1 = -1.0
    for step in range(20, 81):
        t = step / 100.0
        preds = [1 if p >= t else 0 for p in val_probs]
        score = float(f1_score(y_val, preds, pos_label=1))
        if score > best_val_f1 + 1e-9 or (abs(score - best_val_f1) <= 1e-9 and abs(t - 0.50) < abs(best_thresh - 0.50)):
            best_val_f1 = score
            best_thresh = t

    test_probs = [float(p) for p in final_pipe.predict_proba(test_texts)[:, 1]]

    joblib.dump(final_pipe, OUTPUT_DIR / "smishing_pipeline.joblib")

    union: FeatureUnion = final_pipe.named_steps["features"]
    word_v: TfidfVectorizer = dict(union.transformer_list)["word"]
    char_v: TfidfVectorizer = dict(union.transformer_list)["char"]
    clf: LogisticRegression = final_pipe.named_steps["clf"]

    word_vocab = {str(k): int(v) for k, v in sorted(word_v.vocabulary_.items(), key=lambda kv: kv[1])}
    char_vocab = {str(k): int(v) for k, v in sorted(char_v.vocabulary_.items(), key=lambda kv: kv[1])}
    word_dim = len(word_vocab)
    coef = clf.coef_[0]

    return {
        "best_c": best_c,
        "cv_all": cv_results,
        "best_cv_folds": best_fold_scores,
        "best_cv_mean": float(np.mean(best_fold_scores)),
        "best_cv_std": float(np.std(best_fold_scores)),
        "best_threshold": best_thresh,
        "val_f1_at_threshold": best_val_f1,
        "test_probs": test_probs,
        "word_vocab": word_vocab,
        "word_idf": [float(x) for x in word_v.idf_],
        "word_coef": [float(x) for x in coef[:word_dim]],
        "char_vocab": char_vocab,
        "char_idf": [float(x) for x in char_v.idf_],
        "char_coef": [float(x) for x in coef[word_dim:]],
        "intercept": float(clf.intercept_[0]),
    }


def train_with_pure_python_fallback(
    train_texts: List[str],
    y_train: List[int],
    val_texts: List[str],
    y_val: List[int],
    test_texts: List[str],
) -> Dict[str, Any]:
    rng = random.Random(SEED)
    pos_idx = [i for i, y in enumerate(y_train) if y == 1]
    neg_idx = [i for i, y in enumerate(y_train) if y == 0]
    rng.shuffle(pos_idx)
    rng.shuffle(neg_idx)

    k_folds = 5
    folds: List[List[int]] = [[] for _ in range(k_folds)]
    for i, idx in enumerate(pos_idx):
        folds[i % k_folds].append(idx)
    for i, idx in enumerate(neg_idx):
        folds[i % k_folds].append(idx)

    c_grid = [0.25, 0.5, 1.0, 2.0, 4.0]
    cv_results: Dict[str, Any] = {}
    best_c = 1.0
    best_cv_mean = -1.0
    best_fold_scores: List[float] = []

    for c_val in c_grid:
        fold_f1s: List[float] = []
        for f_idx in range(k_folds):
            va_set = set(folds[f_idx])
            X_tr_txt = [train_texts[i] for i in range(len(train_texts)) if i not in va_set]
            y_tr = [y_train[i] for i in range(len(train_texts)) if i not in va_set]
            X_va_txt = [train_texts[i] for i in folds[f_idx]]
            y_va = [y_train[i] for i in folds[f_idx]]

            w_blk = PureTfidfBlock("word", min_df=2, max_features=3500)
            c_blk = PureTfidfBlock("char", min_df=3, max_features=6500)
            X_tr = concat_sparse_blocks(w_blk.fit_transform(X_tr_txt), c_blk.fit_transform(X_tr_txt), len(w_blk.vocabulary))
            X_va = concat_sparse_blocks(w_blk.transform(X_va_txt), c_blk.transform(X_va_txt), len(w_blk.vocabulary))

            clf = PureBalancedLogReg(c_reg=c_val, max_iter=400, seed=SEED)
            clf.fit(X_tr, y_tr, len(w_blk.vocabulary) + len(c_blk.vocabulary))
            va_probs = clf.predict_proba(X_va)
            va_preds = [1 if p >= 0.5 else 0 for p in va_probs]
            m = compute_binary_metrics(y_va, va_preds, va_probs)
            fold_f1s.append(m["f1_scam"])

        mean_f1 = sum(fold_f1s) / len(fold_f1s)
        std_f1 = math.sqrt(sum((s - mean_f1) ** 2 for s in fold_f1s) / len(fold_f1s))
        cv_results[str(c_val)] = {"fold_f1": [round(s, 6) for s in fold_f1s], "mean_f1": round(mean_f1, 6), "std_f1": round(std_f1, 6)}
        if mean_f1 > best_cv_mean:
            best_cv_mean = mean_f1
            best_c = c_val
            best_fold_scores = fold_f1s

    # Final fit on train_texts
    w_blk = PureTfidfBlock("word", min_df=2, max_features=3500)
    c_blk = PureTfidfBlock("char", min_df=3, max_features=6500)
    X_train_full = concat_sparse_blocks(w_blk.fit_transform(train_texts), c_blk.fit_transform(train_texts), len(w_blk.vocabulary))
    X_val_full = concat_sparse_blocks(w_blk.transform(val_texts), c_blk.transform(val_texts), len(w_blk.vocabulary))
    X_test_full = concat_sparse_blocks(w_blk.transform(test_texts), c_blk.transform(test_texts), len(w_blk.vocabulary))

    word_dim = len(w_blk.vocabulary)
    char_dim = len(c_blk.vocabulary)
    clf = PureBalancedLogReg(c_reg=best_c, max_iter=1000, seed=SEED)
    clf.fit(X_train_full, y_train, word_dim + char_dim)

    val_probs = clf.predict_proba(X_val_full)
    best_thresh = 0.50
    best_val_f1 = -1.0
    for step in range(20, 81):
        t = step / 100.0
        preds = [1 if p >= t else 0 for p in val_probs]
        m = compute_binary_metrics(y_val, preds, val_probs)
        score = m["f1_scam"]
        if score > best_val_f1 + 1e-9 or (abs(score - best_val_f1) <= 1e-9 and abs(t - 0.50) < abs(best_thresh - 0.50)):
            best_val_f1 = score
            best_thresh = t

    test_probs = clf.predict_proba(X_test_full)
    mean_best = sum(best_fold_scores) / len(best_fold_scores)
    std_best = math.sqrt(sum((s - mean_best) ** 2 for s in best_fold_scores) / len(best_fold_scores))

    return {
        "best_c": best_c,
        "cv_all": cv_results,
        "best_cv_folds": best_fold_scores,
        "best_cv_mean": mean_best,
        "best_cv_std": std_best,
        "best_threshold": best_thresh,
        "val_f1_at_threshold": best_val_f1,
        "test_probs": test_probs,
        "word_vocab": w_blk.vocabulary,
        "word_idf": w_blk.idf,
        "word_coef": clf.weights[:word_dim],
        "char_vocab": c_blk.vocabulary,
        "char_idf": c_blk.idf,
        "char_coef": clf.weights[word_dim:],
        "intercept": clf.intercept,
    }


def main() -> None:
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    ANDROID_ASSET_PATH.parent.mkdir(parents=True, exist_ok=True)

    train_rows = load_split(DATA_DIR / "train.csv")
    val_rows = load_split(DATA_DIR / "val.csv")
    test_rows = load_split(DATA_DIR / "test.csv")
    full_rows = load_split(DATA_DIR / "smishing_dataset.csv")

    train_texts = [normalize_text(r["text"]) for r in train_rows]
    val_texts = [normalize_text(r["text"]) for r in val_rows]
    test_texts = [normalize_text(r["text"]) for r in test_rows]
    y_train = [int(r["label"]) for r in train_rows]
    y_val = [int(r["label"]) for r in val_rows]
    y_test = [int(r["label"]) for r in test_rows]

    has_sklearn, lib_versions = try_load_scientific_stack()
    if has_sklearn:
        backend_str = f"scikit-learn {lib_versions['scikit-learn']}"
        provisional = False
        trained = train_with_sklearn(train_texts, y_train, val_texts, y_val, test_texts)
    else:
        backend_str = "pure-python fallback"
        provisional = True
        print("=" * 72)
        print("WARNING: scikit-learn/matplotlib could not be installed in this offline")
        print("environment. Falling back to exact pure-Python TF-IDF + LogReg.")
        print("All metrics are marked provisional=true; regenerate with scikit-learn")
        print("on a laptop or Google Colab before reporting in papers or slides.")
        print("=" * 72)
        trained = train_with_pure_python_fallback(train_texts, y_train, val_texts, y_val, test_texts)

    threshold = float(trained["best_threshold"])
    test_probs: List[float] = trained["test_probs"]
    y_pred_ml = [1 if p >= threshold else 0 for p in test_probs]

    # Baseline A: Rules Only (SecurityParsers mirror) on SAME locked test set
    rules_preds: List[int] = []
    rules_scores: List[float] = []
    for r in test_rows:
        rp, rs, _ = evaluate_security_parsers_rules(r["sender"], r["text"])
        rules_preds.append(rp)
        rules_scores.append(rs)

    # Full test set metrics
    ml_full_metrics = compute_binary_metrics(y_test, y_pred_ml, test_probs)
    rules_full_metrics = compute_binary_metrics(y_test, rules_preds, rules_scores)

    # Hard subset metrics
    hard_indices = [i for i, r in enumerate(test_rows) if r["difficulty"] == "hard"]
    y_test_hard = [y_test[i] for i in hard_indices]
    ml_hard_metrics = compute_binary_metrics(
        y_test_hard,
        [y_pred_ml[i] for i in hard_indices],
        [test_probs[i] for i in hard_indices],
    )
    rules_hard_metrics = compute_binary_metrics(
        y_test_hard,
        [rules_preds[i] for i in hard_indices],
        [rules_scores[i] for i in hard_indices],
    )

    escalation_info = verify_escalation_band(threshold)
    fprs, tprs, auc = compute_roc_curve_and_auc(y_test, test_probs)
    save_plots(has_sklearn, ml_full_metrics["confusion_matrix"], fprs, tprs, auc, provisional)

    # Save cv_scores.json
    cv_payload = {
        "backend": backend_str,
        "provisional": provisional,
        "random_seed": SEED,
        "cv_folds": 5,
        "best_C": trained["best_c"],
        "best_cv_f1_mean": round(float(trained["best_cv_mean"]), 6),
        "best_cv_f1_std": round(float(trained["best_cv_std"]), 6),
        "best_fold_f1_scores": [round(float(x), 6) for x in trained["best_cv_folds"]],
        "grid_search": trained["cv_all"],
    }
    (OUTPUT_DIR / "cv_scores.json").write_text(json.dumps(cv_payload, indent=2), encoding="utf-8")

    # Save error_analysis.csv (every misclassified test message)
    error_rows = []
    for row, pred, prob in zip(test_rows, y_pred_ml, test_probs):
        if int(row["label"]) != pred:
            error_rows.append({
                "id": row["id"],
                "sender": row["sender"],
                "text": row["text"],
                "true_label": int(row["label"]),
                "predicted_label": pred,
                "probability": round(float(prob), 6),
                "language": row["language"],
                "difficulty": row["difficulty"],
                "scam_type": row["scam_type"],
            })
    with (OUTPUT_DIR / "error_analysis.csv").open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(
            f,
            fieldnames=["id", "sender", "text", "true_label", "predicted_label", "probability", "language", "difficulty", "scam_type"],
        )
        writer.writeheader()
        writer.writerows(error_rows)

    # Save classification_report.txt
    report_txt = format_classification_report(
        full_m=ml_full_metrics,
        hard_m=ml_hard_metrics,
        rules_full=rules_full_metrics,
        rules_hard=rules_hard_metrics,
        backend_str=backend_str,
        provisional=provisional,
        best_c=float(trained["best_c"]),
        threshold=threshold,
    )
    (OUTPUT_DIR / "classification_report.txt").write_text(report_txt, encoding="utf-8")

    # Preserve existing Gemini metrics if already run, otherwise "not measured"
    gemini_section: Any = "not measured"
    gemini_file = OUTPUT_DIR / "gemini_metrics.json"
    if gemini_file.exists():
        try:
            gdata = json.loads(gemini_file.read_text(encoding="utf-8"))
            if gdata.get("status") != "not measured":
                gemini_section = gdata
        except Exception:
            pass

    word_vocab_size = len(trained["word_vocab"])
    char_vocab_size = len(trained["char_vocab"])
    total_vocab_size = word_vocab_size + char_vocab_size

    metrics_payload = {
        "dataset_is_synthetic": True,
        "synthetic_disclaimer": SYNTHETIC_DISCLAIMER,
        "backend": backend_str,
        "provisional": provisional,
        "library_versions": lib_versions,
        "random_seed": SEED,
        "dataset_counts": {
            "total": len(full_rows),
            "train": len(train_rows),
            "val": len(val_rows),
            "test": len(test_rows),
            "test_hard_subset": len(hard_indices),
            "synthetic": sum(1 for r in full_rows if r["source"] == "synthetic"),
            "real": sum(1 for r in full_rows if r["source"] == "real"),
        },
        "model_config": {
            "text_only": True,
            "word_ngram_range": [1, 2],
            "char_ngram_range": [3, 5],
            "sublinear_tf": True,
            "norm": "l2",
            "class_weight": "balanced",
            "best_C": trained["best_c"],
            "tuned_threshold": round(threshold, 4),
            "val_f1_at_threshold": round(float(trained["val_f1_at_threshold"]), 6),
            "word_vocabulary_size": word_vocab_size,
            "char_vocabulary_size": char_vocab_size,
            "total_vocabulary_size": total_vocab_size,
        },
        "escalation_band": escalation_info,
        "baselines": {
            "rules_only": {
                "full_test": rules_full_metrics,
                "hard_subset": rules_hard_metrics,
            },
            "tfidf_logreg": {
                "full_test": ml_full_metrics,
                "hard_subset": ml_hard_metrics,
            },
            "gemini": gemini_section,
        },
        "error_analysis_count": len(error_rows),
    }
    (OUTPUT_DIR / "metrics.json").write_text(json.dumps(metrics_payload, indent=2), encoding="utf-8")

    # Save 20 multilingual parity samples (>=5 Devanagari hi, >=5 Hinglish)
    parity_samples = select_multilingual_parity_samples(test_rows, test_probs, n_total=20)
    (OUTPUT_DIR / "parity_samples.json").write_text(
        json.dumps(
            {
                "backend": backend_str,
                "provisional": provisional,
                "random_seed": SEED,
                "tolerance": 1e-4,
                "samples": parity_samples,
            },
            indent=2,
            ensure_ascii=False,
        ),
        encoding="utf-8",
    )

    # Export app/src/main/assets/smishing_model.json for Kotlin SmishingClassifier.kt
    android_model = {
        "model_type": "tfidf_word_char_logreg",
        "backend": backend_str,
        "provisional": provisional,
        "random_seed": SEED,
        "dataset_is_synthetic": True,
        "synthetic_disclaimer": SYNTHETIC_DISCLAIMER,
        "preprocessing": {
            "text_only": True,
            "lowercase": True,
            "collapse_whitespace": True,
        },
        "word_vectorizer": {
            "analyzer": "word",
            "token_pattern": WORD_TOKEN_PATTERN,
            "ngram_range": [1, 2],
            "sublinear_tf": True,
            "norm": "l2",
            "vocabulary": trained["word_vocab"],
            "idf": trained["word_idf"],
        },
        "char_vectorizer": {
            "analyzer": "char",
            "ngram_range": [3, 5],
            "sublinear_tf": True,
            "norm": "l2",
            "vocabulary": trained["char_vocab"],
            "idf": trained["char_idf"],
        },
        "word_coefficients": trained["word_coef"],
        "char_coefficients": trained["char_coef"],
        "intercept": float(trained["intercept"]),
        "threshold": round(threshold, 4),
        "escalation_band": {
            "low": escalation_info["low"],
            "high": escalation_info["high"],
        },
        "metrics": {
            "dataset_size": len(full_rows),
            "test_size": len(test_rows),
            "hard_test_size": len(hard_indices),
            "vocabulary_size": total_vocab_size,
            "word_vocabulary_size": word_vocab_size,
            "char_vocabulary_size": char_vocab_size,
            "accuracy": ml_full_metrics["accuracy"],
            "precision": ml_full_metrics["precision_scam"],
            "recall": ml_full_metrics["recall_scam"],
            "f1_scam": ml_full_metrics["f1_scam"],
            "macro_f1": ml_full_metrics["macro_f1"],
            "weighted_f1": ml_full_metrics["weighted_f1"],
            "roc_auc": ml_full_metrics["roc_auc"],
            "hard_f1_scam": ml_hard_metrics["f1_scam"],
            "hard_accuracy": ml_hard_metrics["accuracy"],
        },
    }
    ANDROID_ASSET_PATH.write_text(json.dumps(android_model, ensure_ascii=False), encoding="utf-8")

    print("\n" + report_txt)
    print(f"5-Fold Train CV F1 (best C={trained['best_c']}): {cv_payload['best_cv_f1_mean']:.4f} +/- {cv_payload['best_cv_f1_std']:.4f}")
    print(f"Escalation band: [{escalation_info['low']}, {escalation_info['high']}] (threshold={threshold:.2f}, consistent={escalation_info['threshold_inside_band']})")
    print(f"Vocabulary: {total_vocab_size} ({word_vocab_size} word + {char_vocab_size} char)")
    print(f"Misclassified test messages: {len(error_rows)} -> {OUTPUT_DIR / 'error_analysis.csv'}")
    print(f"Exported Android model ({ANDROID_ASSET_PATH.stat().st_size / 1024:.1f} KB) -> {ANDROID_ASSET_PATH}")
    print(f"Exported 20 parity samples -> {OUTPUT_DIR / 'parity_samples.json'}")


if __name__ == "__main__":
    main()
