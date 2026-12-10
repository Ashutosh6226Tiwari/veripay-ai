#!/usr/bin/env python3
"""
Optional Gemini baseline evaluator on ml/data/test.csv.
If GEMINI_API_KEY (or GOOGLE_API_KEY) is set in the environment, evaluates Gemini
on the exact locked test split and records full + hard-subset metrics.
If no API key is set, writes "not measured" cleanly without failing.
"""

from __future__ import annotations

import csv
import json
import os
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any, Dict, List, Tuple

ML_DIR = Path(__file__).resolve().parent
DATA_DIR = ML_DIR / "data"
OUTPUT_DIR = ML_DIR / "outputs"
TEST_CSV = DATA_DIR / "test.csv"
GEMINI_OUT = OUTPUT_DIR / "gemini_metrics.json"
METRICS_JSON = OUTPUT_DIR / "metrics.json"

from train_smishing import SYNTHETIC_DISCLAIMER, compute_binary_metrics  # noqa: E402


def call_gemini_classify(api_key: str, sender: str, text: str, model: str = "gemini-2.5-flash") -> Tuple[int, float]:
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent?key={api_key}"
    prompt = (
        "Classify this Indian SMS as scam/smishing (1) or genuine (0). "
        "Respond strictly as JSON: {\"is_scam\": true/false, \"scam_probability\": 0.0-1.0}.\n"
        f"Sender: {sender}\nMessage: {text}"
    )
    body = json.dumps({
        "contents": [{"parts": [{"text": prompt}]}],
        "generationConfig": {"responseMimeType": "application/json", "temperature": 0.0},
    }).encode("utf-8")
    req = urllib.request.Request(url, data=body, headers={"Content-Type": "application/json"}, method="POST")
    with urllib.request.urlopen(req, timeout=30) as resp:
        payload = json.loads(resp.read().decode("utf-8"))
    raw_text = payload["candidates"][0]["content"]["parts"][0]["text"]
    parsed = json.loads(raw_text)
    prob = float(parsed.get("scam_probability", 1.0 if parsed.get("is_scam") else 0.0))
    pred = 1 if bool(parsed.get("is_scam", prob >= 0.5)) else 0
    return pred, max(0.0, min(1.0, prob))


def update_metrics_json(gemini_entry: Any) -> None:
    if not METRICS_JSON.exists():
        return
    data = json.loads(METRICS_JSON.read_text(encoding="utf-8"))
    data.setdefault("baselines", {})["gemini"] = gemini_entry
    METRICS_JSON.write_text(json.dumps(data, indent=2), encoding="utf-8")


def main() -> None:
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    api_key = os.environ.get("GEMINI_API_KEY") or os.environ.get("GOOGLE_API_KEY")
    if not api_key:
        payload = {
            "status": "not measured",
            "reason": "No GEMINI_API_KEY or GOOGLE_API_KEY environment variable set locally.",
            "dataset_is_synthetic": True,
            "synthetic_disclaimer": SYNTHETIC_DISCLAIMER,
        }
        GEMINI_OUT.write_text(json.dumps(payload, indent=2), encoding="utf-8")
        update_metrics_json("not measured")
        print("Gemini baseline: not measured (no GEMINI_API_KEY set).")
        return

    with TEST_CSV.open("r", encoding="utf-8", newline="") as f:
        test_rows = list(csv.DictReader(f))

    y_true: List[int] = []
    y_pred: List[int] = []
    y_prob: List[float] = []
    errors = 0

    for row in test_rows:
        y_true.append(int(row["label"]))
        try:
            pred, prob = call_gemini_classify(api_key, row["sender"], row["text"])
        except Exception as exc:
            errors += 1
            print(f"[GEMINI] Error on {row['id']}: {exc}")
            pred, prob = 0, 0.5
        y_pred.append(pred)
        y_prob.append(prob)

    hard_idx = [i for i, r in enumerate(test_rows) if r["difficulty"] == "hard"]
    result = {
        "status": "measured",
        "model": "gemini-2.5-flash",
        "api_errors": errors,
        "dataset_is_synthetic": True,
        "synthetic_disclaimer": SYNTHETIC_DISCLAIMER,
        "full_test": compute_binary_metrics(y_true, y_pred, y_prob),
        "hard_subset": compute_binary_metrics(
            [y_true[i] for i in hard_idx],
            [y_pred[i] for i in hard_idx],
            [y_prob[i] for i in hard_idx],
        ),
    }
    GEMINI_OUT.write_text(json.dumps(result, indent=2), encoding="utf-8")
    update_metrics_json(result)
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
