"""
Viva Evaluation Benchmark Script for VeriPay-AI.
Measures real SMS Precision/Recall/F1, inference latency (ms), and (if PaddleOCR is installed)
UTR extraction on the bundled sample receipts.
"""

from __future__ import annotations

import time
from pathlib import Path

from models.train_scam_model import generate_indian_sms_dataset, stratified_split, train_and_export
from seed_demo_data import seed_demo_data
from services.ocr_verifier import ScreenshotOcrVerifier
from services.sms_analyzer import SmsScamAnalyzer

ROOT = Path(__file__).resolve().parent.parent


def run_benchmark() -> None:
    seed_demo_data()
    train_and_export()

    analyzer = SmsScamAnalyzer()
    texts, labels = generate_indian_sms_dataset(seed=42)
    _, x_test, _, y_test = stratified_split(texts, labels, test_ratio=0.2, seed=42)

    latencies_ms = []
    tp = tn = fp = fn = 0
    for raw, y_true in zip(x_test, y_test):
        parts = raw.split(" ", 2)
        sender = parts[1] if len(parts) >= 3 and parts[0] == "SENDER" else ""
        body = parts[2] if len(parts) >= 3 and parts[0] == "SENDER" else raw
        t0 = time.perf_counter()
        res = analyzer.analyze(sender, body)
        latencies_ms.append((time.perf_counter() - t0) * 1000.0)
        y_pred = 1 if res["is_scam"] else 0
        if y_true == 1 and y_pred == 1:
            tp += 1
        elif y_true == 0 and y_pred == 0:
            tn += 1
        elif y_true == 0 and y_pred == 1:
            fp += 1
        else:
            fn += 1

    precision = tp / max(tp + fp, 1)
    recall = tp / max(tp + fn, 1)
    f1 = 2 * precision * recall / max(precision + recall, 1e-12)
    avg_ms = sum(latencies_ms) / max(len(latencies_ms), 1)

    print("\n=== Full Hybrid SMS Pipeline (DLT + TF-IDF LogisticRegression) ===")
    print(f"Precision: {precision * 100:.2f}% | Recall: {recall * 100:.2f}% | F1: {f1 * 100:.2f}%")
    print(f"Confusion Matrix -> TP={tp}, TN={tn}, FP={fp}, FN={fn}")
    print(f"Average SMS Latency: {avg_ms:.2f} ms")

    verifier = ScreenshotOcrVerifier()
    drawable_dir = ROOT / "app" / "src" / "main" / "res" / "drawable"
    samples = [
        ("Genuine sample", drawable_dir / "img_genuine_upi_proof_1796814818807.jpg", True),
        ("Fake sample", drawable_dir / "img_fake_upi_proof_1796814817495.jpg", False),
    ]
    print("\n=== Screenshot OCR Benchmark (PaddleOCR) ===")
    if not verifier.is_paddle_ready:
        print("PaddleOCR not installed in current Python environment. Run `pip install -r backend/requirements.txt` to benchmark OCR.")
        return

    for label, path, expected_verified in samples:
        if not path.exists():
            continue
        t0 = time.perf_counter()
        res = verifier.verify_image(path.read_bytes())
        ms = (time.perf_counter() - t0) * 1000.0
        print(
            f"{label}: verified={res['verified']} (expected={expected_verified}), "
            f"UTR={res['extracted_utr']}, amount={res['extracted_amount']}, latency={ms:.1f} ms"
        )


if __name__ == "__main__":
    run_benchmark()
