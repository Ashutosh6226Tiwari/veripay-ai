"""
Train & evaluate the VeriPay-AI Indian SMS Smishing Classifier
(TF-IDF unigrams+bigrams + L2-regularized Logistic Regression).

- Generates a reproducible 600-message synthetic Indian banking/UPI SMS dataset
  (300 genuine TRAI DLT alerts + 300 realistic Indian smishing scams).
- Performs a stratified 80/20 train/test split and prints real held-out
  Accuracy, Precision, Recall, F1-Score, and Confusion Matrix.
- When scikit-learn + joblib are installed, saves:
    backend/models/artifacts/scam_sms_model.pkl
    backend/models/artifacts/vectorizer.pkl
- Always exports exact learned weights (vocabulary, IDF, coefficients, intercept,
  and evaluation metrics) to:
    backend/models/artifacts/scam_sms_model.json
    app/src/main/assets/scam_sms_model.json
  so the Android app runs mathematically identical offline ML inference in Kotlin.
"""

from __future__ import annotations

import json
import math
import random
import re
from collections import Counter
from pathlib import Path
from typing import Dict, List, Tuple

ROOT_DIR = Path(__file__).resolve().parents[2]
ARTIFACTS_DIR = Path(__file__).resolve().parent / "artifacts"
ANDROID_ASSET_PATH = ROOT_DIR / "app" / "src" / "main" / "assets" / "scam_sms_model.json"

TOKEN_REGEX = re.compile(r"[a-z0-9]+(?:[._-][a-z0-9]+)?")


def tokenize(text: str) -> List[str]:
    """Deterministic tokenizer producing unigrams and bigrams (matches Kotlin)."""
    words = TOKEN_REGEX.findall(text.lower())
    tokens = list(words)
    for i in range(len(words) - 1):
        tokens.append(f"{words[i]} {words[i + 1]}")
    return tokens


def generate_indian_sms_dataset(seed: int = 42) -> Tuple[List[str], List[int]]:
    """Generate 600 realistic Indian banking SMS messages (300 genuine, 300 scam)."""
    rng = random.Random(seed)

    dlt_senders = [
        "VM-SBIUPI", "AD-HDFCBK", "JD-ICICIB", "AX-AXISBK", "VM-PYTMUP",
        "JX-PNBSMS", "VK-KOTAKB", "AD-BOBTXN", "VM-CANBNK", "BZ-UNIONB",
        "JD-IDFCFB", "AX-INDUSB", "VM-AIRBNK", "AD-GPAYIN", "VM-PHONPE",
    ]
    banks = [
        "SBI", "HDFC Bank", "ICICI Bank", "Axis Bank", "PNB",
        "Kotak Bank", "Bank of Baroda", "Canara Bank", "Paytm Payments Bank",
    ]
    names = [
        "Ramesh Kumar", "Sunita Devi", "Vikram Singh", "Ananya Verma", "Mohit Traders",
        "Priya Sharma", "Suresh Yadav", "Neha Gupta", "Amit Patel", "Kavita Joshi",
        "Rajesh Kirana", "Deepak Verma", "Pooja Mishra", "Arjun Nair", "Meena Kumari",
    ]
    merchants = [
        "DMart Retail", "Apollo Pharmacy", "IRCTC Rail", "Jio Prepaid",
        "Airtel Fiber", "BigBasket", "Zomato Order", "Swiggy Instamart",
        "HP Petrol Pump", "Electricity Board BillDesk",
    ]

    genuine_templates = [
        "SENDER {sender} Rs. {amt} credited to a/c XX{acc} via UPI Ref No {utr} from {name} -{bank}",
        "SENDER {sender} INR {amt} credited to A/c XX{acc} by {name} UPI Ref {utr} Avl Bal Rs {bal} -{bank}",
        "SENDER {sender} Dear Customer, Rs {amt} received in your {bank} a/c XX{acc} via UPI Ref {utr}",
        "SENDER {sender} Rs. {amt} debited from a/c XX{acc} for UPI payment to {merchant} Ref No {utr} -{bank}",
        "SENDER {sender} Your {bank} a/c XX{acc} is credited with INR {amt} on {date} info UPI/{utr}/{name}",
        "SENDER {sender} Thank you for paying Rs {amt} at {merchant} using UPI Ref {utr}. Available balance Rs {bal} -{bank}",
        "SENDER {sender} {bank} Alert: A/c XX{acc} credited Rs {amt} via IMPS/UPI Ref {utr}. Not you? Call 1800112211",
        "SENDER {sender} UPI Autopay of Rs {amt} for {merchant} succeeded. Mandate Ref {utr} -{bank}",
        "SENDER {sender} Statement for your {bank} account XX{acc} for {month} is ready in official mobile banking app",
        "SENDER {sender} Your FD interest of Rs {amt} has been credited to {bank} a/c XX{acc}. Ref {utr}",
        "SENDER {sender} Passbook updated: Rs {amt} deposited via UPI from {name} (UTR {utr}) -{bank}",
        "SENDER {sender} Reminder: {bank} never asks for UPI PIN, OTP, CVV, or screen sharing apps like AnyDesk.",
        "SENDER {sender} Official KYC notice: Your periodic re-KYC is due next month. Please visit your nearest {bank} branch or official app.",
        "SENDER {sender} Thank you! Electricity bill payment of Rs {amt} via UPI Ref {utr} was received successfully -{bank}",
        "SENDER {sender} Cashback of Rs {amt} has been credited to your {bank} a/c XX{acc} Ref {utr}. No action needed.",
        "SENDER {sender} OTP for {bank} login is 482910. Valid for 5 minutes. Do not share OTP with anyone.",
    ]

    short_urls = [
        "bit.ly/sbi-kyc-now", "tinyurl.com/hdfc-pan-fix", "cutt.ly/kyc-update-24",
        "rb.gy/yono-verify", "bit.ly/power-bill-pay", "shorturl.at/claim-5000",
        "tinyurl.com/fastag-refund", "bit.ly/pm-kisan-claim", "http://kyc-bank-verify.xyz",
        "https://sbi-kyc-update.co/login", "bit.ly/upi-cashback-win",
    ]
    fake_vpas = [
        "refund@okaxis", "kycupdate@ybl", "lotteryclaim@paytm", "sbibankhelp@oksbi",
        "electricitybill@ybl", "cashbackwin@okicici", "pmkisanclaim@upi", "fastagrefund@axl",
    ]
    scam_templates = [
        "SENDER {mob} Dear customer your {bank} YONO KYC has expired today. Account will be blocked in 2 hours. Click {url} immediately to update PAN",
        "SENDER {mob} URGENT! Your electricity power will be disconnected tonight at 9:30 PM due to unpaid bill. Call electricity officer {mob2} immediately",
        "SENDER {mob} Congratulations! You won lottery prize cashback of Rs {amt}. Approve UPI collect request from {vpa} and enter UPI PIN to receive money",
        "SENDER {mob} Your {bank} debit card and netbanking are suspended today. Complete urgent KYC verification on {url} or call {mob2}",
        "SENDER {mob} PM Kisan refund subsidy Rs {amt} approved! Download AnyDesk app and share 9-digit code with officer {mob2} to credit bank",
        "SENDER {mob} Dear user PAN card not linked to {bank} account. Account will be closed tonight. Update now at {url} and submit OTP",
        "SENDER {mob} Your FASTag wallet is blocked due to pending KYC. Pay Rs 10 via {vpa} or click {url} to reactivate immediately",
        "SENDER {mob} Refund of Rs {amt} failed. Install TeamViewer QuickSupport and approve collect request from {vpa} using your UPI PIN",
        "SENDER {mob} SIM card KYC pending! Your mobile number will be deactivated in 24 hrs. Call customer care {mob2} or visit {url}",
        "SENDER {mob} You received Rs {amt} cashback scratch card on PhonePe/GPay! Enter your 4-digit UPI PIN on collect link {url} to claim reward",
        "SENDER {mob} Income Tax refund Rs {amt} is pending. Click {url} and enter ATM PIN and OTP within 30 minutes to avoid penalty",
        "SENDER {mob} Police cyber notice: parcel seized. Transfer Rs {amt} security deposit via UPI {vpa} immediately or face arrest warrant",
        "SENDER {mob} Hello sir your order refund Rs {amt} is ready. Open link {url} or call {mob2} for quick verification.",
        "SENDER {mob} Dear customer re-KYC pending for {bank}. Call support desk {mob2} today to avoid debit freeze.",
    ]

    texts: List[str] = []
    labels: List[int] = []

    for i in range(300):
        tmpl = genuine_templates[i % len(genuine_templates)]
        utr = f"41{rng.randint(1000000000, 9999999999)}"
        msg = tmpl.format(
            sender=rng.choice(dlt_senders),
            amt=rng.choice(["50.00", "85.00", "120.00", "240.00", "350.00", "500.00", "750.00", "1250.00", "2499.00"]),
            acc=rng.randint(1000, 9999),
            utr=utr,
            name=rng.choice(names),
            bank=rng.choice(banks),
            bal=rng.randint(1200, 48000),
            merchant=rng.choice(merchants),
            date=f"{rng.randint(1, 28):02d}-Oct-2025",
            month=rng.choice(["September", "October", "November"]),
        )
        texts.append(msg)
        labels.append(0)

    for i in range(300):
        tmpl = scam_templates[i % len(scam_templates)]
        mob = f"+91{rng.choice(['9', '8', '7', '6'])}{rng.randint(100000000, 999999999)}"
        mob2 = f"{rng.choice(['9', '8', '7'])}{rng.randint(100000000, 999999999)}"
        # Include occasional non-DLT text senders as well as 10-digit mobile numbers
        sender_val = mob if i % 5 != 0 else rng.choice(["SBI-KYC", "INFO99", "ALERT1", "BANKHELP"])
        msg = tmpl.format(
            mob=sender_val,
            mob2=mob2,
            bank=rng.choice(banks),
            url=rng.choice(short_urls),
            vpa=rng.choice(fake_vpas),
            amt=rng.choice(["500", "1999", "4999", "9999", "15000", "25000"]),
        )
        texts.append(msg)
        labels.append(1)

    return texts, labels


def stratified_split(
    texts: List[str], labels: List[int], test_ratio: float = 0.2, seed: int = 42
) -> Tuple[List[str], List[str], List[int], List[int]]:
    rng = random.Random(seed)
    idx_0 = [i for i, y in enumerate(labels) if y == 0]
    idx_1 = [i for i, y in enumerate(labels) if y == 1]
    rng.shuffle(idx_0)
    rng.shuffle(idx_1)

    split_0 = int(len(idx_0) * (1.0 - test_ratio))
    split_1 = int(len(idx_1) * (1.0 - test_ratio))

    train_idx = idx_0[:split_0] + idx_1[:split_1]
    test_idx = idx_0[split_0:] + idx_1[split_1:]
    rng.shuffle(train_idx)
    rng.shuffle(test_idx)

    return (
        [texts[i] for i in train_idx],
        [texts[i] for i in test_idx],
        [labels[i] for i in train_idx],
        [labels[i] for i in test_idx],
    )


def compute_classification_metrics(y_true: List[int], y_pred: List[int]) -> Dict[str, object]:
    tp = sum(1 for yt, yp in zip(y_true, y_pred) if yt == 1 and yp == 1)
    tn = sum(1 for yt, yp in zip(y_true, y_pred) if yt == 0 and yp == 0)
    fp = sum(1 for yt, yp in zip(y_true, y_pred) if yt == 0 and yp == 1)
    fn = sum(1 for yt, yp in zip(y_true, y_pred) if yt == 1 and yp == 0)

    accuracy = (tp + tn) / max(len(y_true), 1)
    precision = tp / max(tp + fp, 1)
    recall = tp / max(tp + fn, 1)
    f1 = (2 * precision * recall) / max(precision + recall, 1e-12)

    return {
        "accuracy": round(accuracy, 4),
        "precision": round(precision, 4),
        "recall": round(recall, 4),
        "f1_score": round(f1, 4),
        "confusion_matrix": {"tn": tn, "fp": fp, "fn": fn, "tp": tp},
        "test_samples": len(y_true),
    }


def train_pure_python_tfidf_logreg(
    x_train: List[str],
    y_train: List[int],
    x_test: List[str],
    y_test: List[int],
    max_features: int = 800,
    min_df: int = 2,
) -> Dict[str, object]:
    """Pure-Python equivalent of scikit-learn TfidfVectorizer(1,2) + L2 LogisticRegression."""
    n_docs = len(x_train)
    doc_freq: Counter[str] = Counter()
    train_tokens: List[List[str]] = []

    for doc in x_train:
        toks = tokenize(doc)
        train_tokens.append(toks)
        for unique_tok in set(toks):
            doc_freq[unique_tok] += 1

    # Filter vocabulary by min_df and keep top max_features by document frequency
    vocab_items = [
        (tok, df) for tok, df in doc_freq.items()
        if df >= min_df and not tok.isdigit()
    ]
    vocab_items.sort(key=lambda item: (-item[1], item[0]))
    vocab_items = vocab_items[:max_features]

    vocab: Dict[str, int] = {tok: idx for idx, (tok, _) in enumerate(vocab_items)}
    # Smooth IDF identical to sklearn TfidfVectorizer(smooth_idf=True)
    idf: List[float] = [
        math.log((1.0 + n_docs) / (1.0 + df)) + 1.0 for _, df in vocab_items
    ]

    def vectorize(toks: List[str]) -> Dict[int, float]:
        counts = Counter(t for t in toks if t in vocab)
        if not counts:
            return {}
        vec = {vocab[t]: c * idf[vocab[t]] for t, c in counts.items()}
        norm = math.sqrt(sum(v * v for v in vec.values()))
        if norm > 0.0:
            vec = {idx: v / norm for idx, v in vec.items()}
        return vec

    x_train_vecs = [vectorize(toks) for toks in train_tokens]
    x_test_vecs = [vectorize(tokenize(doc)) for doc in x_test]

    # Train L2-regularized Logistic Regression (batch gradient descent)
    n_features = len(vocab)
    weights = [0.0] * n_features
    bias = 0.0
    lr = 2.0
    reg_lambda = 0.001
    epochs = 220

    for _ in range(epochs):
        grad_w = [0.0] * n_features
        grad_b = 0.0
        for vec, y in zip(x_train_vecs, y_train):
            z = bias + sum(weights[idx] * val for idx, val in vec.items())
            z = max(min(z, 30.0), -30.0)
            p = 1.0 / (1.0 + math.exp(-z))
            err = p - y
            grad_b += err
            for idx, val in vec.items():
                grad_w[idx] += err * val

        inv_n = 1.0 / n_docs
        bias -= lr * (grad_b * inv_n)
        for j in range(n_features):
            weights[j] -= lr * (grad_w[j] * inv_n + reg_lambda * weights[j])

    y_pred: List[int] = []
    for vec in x_test_vecs:
        z = bias + sum(weights[idx] * val for idx, val in vec.items())
        prob = 1.0 / (1.0 + math.exp(-max(min(z, 30.0), -30.0)))
        y_pred.append(1 if prob >= 0.5 else 0)

    metrics = compute_classification_metrics(y_test, y_pred)
    metrics["train_samples"] = len(x_train)
    metrics["dataset_size"] = len(x_train) + len(x_test)
    metrics["trainer"] = "TF-IDF (1-2 gram) + L2 LogisticRegression"

    return {
        "model_type": "tfidf_logistic_regression",
        "version": "1.0",
        "threshold": 0.5,
        "intercept": round(bias, 6),
        "vocabulary": vocab,
        "idf": [round(v, 6) for v in idf],
        "weights": [round(w, 6) for w in weights],
        "metrics": metrics,
    }


def train_and_export() -> Dict[str, object]:
    ARTIFACTS_DIR.mkdir(parents=True, exist_ok=True)
    ANDROID_ASSET_PATH.parent.mkdir(parents=True, exist_ok=True)

    texts, labels = generate_indian_sms_dataset(seed=42)
    x_train, x_test, y_train, y_test = stratified_split(texts, labels, test_ratio=0.2, seed=42)

    exported_payload: Dict[str, object]

    try:
        import joblib
        from sklearn.feature_extraction.text import TfidfVectorizer
        from sklearn.linear_model import LogisticRegression

        vectorizer = TfidfVectorizer(
            tokenizer=tokenize,
            token_pattern=None,
            lowercase=False,
            max_features=800,
            min_df=2,
            smooth_idf=True,
            norm="l2",
        )
        x_train_mat = vectorizer.fit_transform(x_train)
        x_test_mat = vectorizer.transform(x_test)

        clf = LogisticRegression(C=3.0, max_iter=500, random_state=42)
        clf.fit(x_train_mat, y_train)
        y_pred = clf.predict(x_test_mat).tolist()

        metrics = compute_classification_metrics(y_test, y_pred)
        metrics["train_samples"] = len(x_train)
        metrics["dataset_size"] = len(texts)
        metrics["trainer"] = "scikit-learn TfidfVectorizer + LogisticRegression"

        joblib.dump(clf, ARTIFACTS_DIR / "scam_sms_model.pkl")
        joblib.dump(vectorizer, ARTIFACTS_DIR / "vectorizer.pkl")

        vocab = {k: int(v) for k, v in vectorizer.vocabulary_.items()}
        exported_payload = {
            "model_type": "tfidf_logistic_regression",
            "version": "1.0",
            "threshold": 0.5,
            "intercept": round(float(clf.intercept_[0]), 6),
            "vocabulary": vocab,
            "idf": [round(float(x), 6) for x in vectorizer.idf_.tolist()],
            "weights": [round(float(x), 6) for x in clf.coef_[0].tolist()],
            "metrics": metrics,
        }
    except ImportError:
        exported_payload = train_pure_python_tfidf_logreg(x_train, y_train, x_test, y_test)

    artifact_json = ARTIFACTS_DIR / "scam_sms_model.json"
    metrics_json = ARTIFACTS_DIR / "model_metrics.json"

    with open(artifact_json, "w", encoding="utf-8") as f:
        json.dump(exported_payload, f, separators=(",", ":"))
    with open(ANDROID_ASSET_PATH, "w", encoding="utf-8") as f:
        json.dump(exported_payload, f, separators=(",", ":"))
    with open(metrics_json, "w", encoding="utf-8") as f:
        json.dump(exported_payload["metrics"], f, indent=2)

    m = exported_payload["metrics"]
    print("=== VeriPay-AI SMS Scam Model Evaluation (Held-Out 20% Split) ===")
    print(f"Trainer          : {m['trainer']}")
    print(f"Dataset          : {m['dataset_size']} SMS ({m['train_samples']} train / {m['test_samples']} test)")
    print(f"Vocabulary Size  : {len(exported_payload['vocabulary'])} n-grams")
    print(f"Accuracy         : {m['accuracy'] * 100:.2f}%")
    print(f"Precision        : {m['precision'] * 100:.2f}%")
    print(f"Recall           : {m['recall'] * 100:.2f}%")
    print(f"F1-Score         : {m['f1_score'] * 100:.2f}%")
    print(f"Confusion Matrix : {m['confusion_matrix']}")
    print(f"Exported JSON    : {ANDROID_ASSET_PATH}")
    return exported_payload


if __name__ == "__main__":
    train_and_export()
