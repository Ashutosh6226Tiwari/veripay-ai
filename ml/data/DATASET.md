# VeriPay-AI Smishing Dataset Datasheet (`ml/data/smishing_dataset.csv`)

> **IMPORTANT — SYNTHETIC DATA DISCLAIMER**: Every message in this dataset is **100% synthetic** (`source = synthetic`, `real = 0`). No real private user SMS logs, real personal names, real phone numbers, or real bank account numbers are included. All identifiers (`XX1234`, `9000010001`, `*.example`) are synthetic placeholders. **Evaluation metrics computed on this dataset do NOT represent real-world production accuracy** and must be re-validated on real, consented Indian SMS data before any production deployment.

## 1. Dataset Summary Counts (Script-Generated)

- **Total Cleaned Messages**: `800`
- **Raw Candidate Pool Before Cleaning**: `818`
- **Exact Duplicates Removed**: `13`
- **Near-Duplicates Removed (after digit & URL normalization)**: `5`
- **Random Seed**: `42`

### Class Distribution

| Label | Meaning | Count | Share |
| --- | --- | ---: | ---: |
| `1` | Scam / Smishing | 400 | 50.0% |
| `0` | Genuine / Legitimate | 400 | 50.0% |

### Class x Difficulty Distribution

| Quadrant | Count |
| --- | ---: |
| Easy Scam (`label=1, difficulty=easy`) | 200 |
| Hard Scam (`label=1, difficulty=hard`) | 200 |
| Easy Genuine (`label=0, difficulty=easy`) | 200 |
| Hard Genuine (`label=0, difficulty=hard`) | 200 |

### Language Distribution

| Language | Total | Scam (`1`) | Genuine (`0`) |
| --- | ---: | ---: | ---: |
| English (`en`) | 373 | 198 | 175 |
| Hindi Devanagari (`hi`) | 215 | 100 | 115 |
| Hinglish (`hinglish`) | 212 | 102 | 110 |

### Source Provenance

| Source | Count |
| --- | ---: |
| `synthetic` | 800 |
| `real` | 0 |

### Scam Type Distribution (`label = 1`)

| `scam_type` | Count |
| --- | ---: |
| `fake_kyc` | 125 |
| `prize_lottery` | 29 |
| `bank_impersonation` | 34 |
| `short_link` | 60 |
| `otp_phishing` | 72 |
| `refund_collect` | 73 |
| `other` | 7 |

### Split Sizes (Stratified, Group-Aware, `random_state = 42`)

| Split | Rows (% of total) | Scam (`1`) | Genuine (`0`) | Hard Subset | Lang (`en / hi / hinglish`) |
| --- | ---: | ---: | ---: | ---: | ---: |
| `train.csv` | 560 (70.0%) | 280 | 280 | 280 | 261 / 151 / 148 |
| `val.csv` | 120 (15.0%) | 60 | 60 | 60 | 56 / 32 / 32 |
| `test.csv` | 120 (15.0%) | 60 | 60 | 60 | 56 / 32 / 32 |

## 2. Schema

Columns in `smishing_dataset.csv`, `train.csv`, `val.csv`, and `test.csv`:
`id, text, sender, label, language, source, scam_type, difficulty`.

## 3. Generation Method

All messages were programmatically crafted in `ml/data/generate_dataset.py` using distinct phrasing patterns across Indian UPI, banking, telecom, utility, and e-commerce scenarios:
- **Easy Scams**: explicit fake KYC expiry threats, lottery/prize jackpots, obvious short links (`bit.ly`, `tinyurl.com`, `b1t.ly`), and direct OTP/PIN/CVV demands.
- **Hard Scams**: polite customer-care wording without links, lookalike bank branding (`SBl`, `HDFC-KYC`, `lCICI`), UPI Collect refund lures, subtle Hindi/Hinglish social engineering, and a subset of scams using DLT-looking headers (`VM-KYCUPD`, `AD-SBIALR`, `JK-RFDUPI`).
- **Easy Genuine**: standard Indian bank UPI/IMPS/NEFT credit and debit alerts, genuine OTP warnings, and routine service alerts.
- **Hard Genuine**: legitimate bank periodic KYC reminders (directing to branch/official app), genuine security alerts containing words like `urgent`, `blocked`, `OTP`, or official bank URLs, registered promotional SMS with short links (`amzn.to`, `fkrt.it`, `jio.com`), delivery failures, telecom expiry notices, and electricity/EMI reminders.

## 4. Cleaning & Anti-Leakage Splitting Steps

1. **Exact Deduplication**: lowercased `(text, label)` duplicates are removed.
2. **Near-Duplicate Deduplication**: all URLs are replaced with `<url>` and all digits with `<num>`, punctuation is stripped, and normalized duplicates are removed.
3. **Group-Aware Stratified Splitting (`random_state=42`)**: messages are grouped by their normalized content skeleton so any near-duplicate phrasing family stays strictly inside one split (70% train / 15% val / 15% test), stratified across `(label, difficulty, language)` with programmatic zero-overlap assertions.

## 5. Known Biases & Limitations

- **100% Synthetic Distribution**: Template-authored synthetic SMS messages have cleaner grammar and less noisy telecom truncation than live carrier SMS inboxes. Real-world precision and recall will be lower on unseen scam campaigns.
- **Balanced Class Prior (50/50)**: Real user SMS inboxes are heavily imbalanced (mostly genuine messages, small fraction of smishing). Threshold calibration on real traffic should prioritize controlling false positives alongside high scam recall.
- **Regional Language Coverage**: Only English, Hindi (Devanagari), and Hinglish are represented; other Indian regional scripts (Marathi, Tamil, Telugu, Bengali, Gujarati, Kannada) are not covered.
- **Text-Only Model Scope**: The classifier trained from this dataset uses message text only (excluding sender headers) so comparisons against `SecurityParsers` DLT/sender rules stay clean.
- **Evolving Adversaries**: New scam themes (e.g., digital arrest, courier impersonation variants, newly registered domains) require ongoing real-data collection and retraining.
