#!/usr/bin/env python3
"""
Generate presentation-ready high-DPI PNG visual artifacts in artifacts/
(and refresh ml/outputs/confusion_matrix.png & roc_curve.png) directly from
real project metrics (ml/outputs/metrics.json, cv_scores.json, error_analysis.csv)
and dataset CSVs (ml/data/*.csv).

Zero hardcoded numbers: rerunning this script after a scikit-learn training run
automatically updates all numbers and clears the PROVISIONAL badge.
"""

from __future__ import annotations

import csv
import json
import math
import re
import subprocess
import sys
import tempfile
from collections import Counter
from pathlib import Path
from typing import Any, Dict, List, Sequence, Tuple

ROOT_DIR = Path(__file__).resolve().parent.parent
ML_DIR = Path(__file__).resolve().parent
DATA_DIR = ML_DIR / "data"
OUTPUT_DIR = ML_DIR / "outputs"
ARTIFACTS_DIR = ROOT_DIR / "artifacts"
MODEL_JSON = ROOT_DIR / "app" / "src" / "main" / "assets" / "smishing_model.json"
RENDERER_JAVA = ML_DIR / "RenderArtifacts.java"

sys.path.insert(0, str(ML_DIR))
from train_smishing import (  # noqa: E402
    compute_roc_curve_and_auc,
    evaluate_security_parsers_rules,
    extract_char_ngrams,
    extract_word_ngrams,
    normalize_text,
)


def score_model_text(model: Dict[str, Any], text: str) -> float:
    norm = normalize_text(text)
    if not norm:
        z = float(model["intercept"])
        return 1.0 / (1.0 + math.exp(-max(-35.0, min(35.0, z))))

    def block_dot(tokens: Sequence[str], vocab: Dict[str, int], idf: Sequence[float], coef: Sequence[float]) -> float:
        counts: Dict[int, int] = {}
        for tok in tokens:
            idx = vocab.get(tok)
            if idx is not None:
                counts[idx] = counts.get(idx, 0) + 1
        if not counts:
            return 0.0
        weighted: Dict[int, float] = {}
        sum_sq = 0.0
        for idx, cnt in counts.items():
            v = (1.0 + math.log(float(cnt))) * float(idf[idx])
            weighted[idx] = v
            sum_sq += v * v
        if sum_sq <= 0.0:
            return 0.0
        inv_norm = 1.0 / math.sqrt(sum_sq)
        return sum(float(coef[idx]) * (val * inv_norm) for idx, val in weighted.items())

    w_vec = model["word_vectorizer"]
    c_vec = model["char_vectorizer"]
    z = (
        float(model["intercept"])
        + block_dot(extract_word_ngrams(norm), w_vec["vocabulary"], w_vec["idf"], model["word_coefficients"])
        + block_dot(extract_char_ngrams(norm, 3, 5), c_vec["vocabulary"], c_vec["idf"], model["char_coefficients"])
    )
    z = max(-35.0, min(35.0, z))
    return 1.0 / (1.0 + math.exp(-z))


def load_csv(path: Path) -> List[Dict[str, str]]:
    with path.open("r", encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f))


def main() -> None:
    ARTIFACTS_DIR.mkdir(parents=True, exist_ok=True)
    metrics = json.loads((OUTPUT_DIR / "metrics.json").read_text(encoding="utf-8"))
    cv_scores = json.loads((OUTPUT_DIR / "cv_scores.json").read_text(encoding="utf-8"))
    model = json.loads(MODEL_JSON.read_text(encoding="utf-8"))

    full_rows = load_csv(DATA_DIR / "smishing_dataset.csv")
    train_rows = load_csv(DATA_DIR / "train.csv")
    val_rows = load_csv(DATA_DIR / "val.csv")
    test_rows = load_csv(DATA_DIR / "test.csv")

    # Compute exact ROC curves on locked test.csv
    y_test = [int(r["label"]) for r in test_rows]
    ml_probs = [score_model_text(model, r["text"]) for r in test_rows]
    rules_scores = [evaluate_security_parsers_rules(r["sender"], r["text"])[1] for r in test_rows]

    hard_idx = [i for i, r in enumerate(test_rows) if r["difficulty"] == "hard"]
    y_hard = [y_test[i] for i in hard_idx]
    rules_hard_scores = [rules_scores[i] for i in hard_idx]

    ml_fpr, ml_tpr, ml_auc = compute_roc_curve_and_auc(y_test, ml_probs)
    rules_full_fpr, rules_full_tpr, rules_full_auc = compute_roc_curve_and_auc(y_test, rules_scores)
    rules_hard_fpr, rules_hard_tpr, rules_hard_auc = compute_roc_curve_and_auc(y_hard, rules_hard_scores)

    # Dataset breakdown counts computed directly from CSVs
    lang_counts = Counter(r["language"] for r in full_rows)
    lang_scam = Counter(r["language"] for r in full_rows if int(r["label"]) == 1)
    lang_gen = Counter(r["language"] for r in full_rows if int(r["label"]) == 0)

    quad_counts = Counter((int(r["label"]), r["difficulty"]) for r in full_rows)
    scam_type_counts = Counter(r["scam_type"] for r in full_rows if int(r["label"]) == 1)

    payload = {
        "metrics": metrics,
        "cv_scores": cv_scores,
        "roc_curves": {
            "ml_full": {"fpr": ml_fpr, "tpr": ml_tpr, "auc": round(ml_auc, 6)},
            "rules_full": {"fpr": rules_full_fpr, "tpr": rules_full_tpr, "auc": round(rules_full_auc, 6)},
            "rules_hard": {"fpr": rules_hard_fpr, "tpr": rules_hard_tpr, "auc": round(rules_hard_auc, 6)},
        },
        "dataset_breakdown": {
            "total": len(full_rows),
            "splits": {
                "train": len(train_rows),
                "val": len(val_rows),
                "test": len(test_rows),
                "test_hard": len(hard_idx),
            },
            "languages": {
                "en": {"total": lang_counts["en"], "scam": lang_scam["en"], "genuine": lang_gen["en"]},
                "hi": {"total": lang_counts["hi"], "scam": lang_scam["hi"], "genuine": lang_gen["hi"]},
                "hinglish": {
                    "total": lang_counts["hinglish"],
                    "scam": lang_scam["hinglish"],
                    "genuine": lang_gen["hinglish"],
                },
            },
            "quadrants": {
                "easy_scam": quad_counts[(1, "easy")],
                "hard_scam": quad_counts[(1, "hard")],
                "easy_genuine": quad_counts[(0, "easy")],
                "hard_genuine": quad_counts[(0, "hard")],
            },
            "scam_types": dict(scam_type_counts.most_common()),
        },
    }

    with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False, encoding="utf-8") as tmp:
        json.dump(payload, tmp, indent=2)
        tmp_path = Path(tmp.name)

    try:
        cmd = [
            "java",
            "-Djava.awt.headless=true",
            str(RENDERER_JAVA),
            str(tmp_path),
            str(ARTIFACTS_DIR),
            str(OUTPUT_DIR),
            str(ROOT_DIR / "app" / "src" / "main" / "res" / "font"),
        ]
        res = subprocess.run(cmd, check=True, capture_output=True, text=True)
        if res.stdout:
            print(res.stdout.strip())
        if res.stderr:
            print(res.stderr.strip(), file=sys.stderr)
    finally:
        if tmp_path.exists():
            tmp_path.unlink()


if __name__ == "__main__":
    main()
