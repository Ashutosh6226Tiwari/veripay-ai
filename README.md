<p align="center">
  <img src="app/src/main/res/drawable/veripay_app_icon_1796814823330.jpg" alt="VeriPay-AI App Icon" width="120" />
</p>

<h1 align="center">VeriPay-AI</h1>

<p align="center">
  A voice-first Android application that helps small shopkeepers and senior citizens detect UPI scams, with Hindi and English support.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.09.00-4285F4" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/ML%20Kit%20OCR-16.0.1-0F9D58" alt="ML Kit OCR" />
  <img src="https://img.shields.io/badge/FastAPI%20%2B%20ML-TF--IDF%20LogReg-009688" alt="FastAPI and ML" />
  <img src="https://img.shields.io/badge/minSdk-24-3DDC84" alt="minSdk" />
  <img src="https://img.shields.io/badge/targetSdk-36-3DDC84" alt="targetSdk" />
</p>

## Problem Statement and Solution

Small retail merchants, first-time smartphone users, and senior citizens in India face frequent UPI social-engineering scams, including edited payment screenshots, spoofed bank KYC SMS alerts, active phone-call coercion during UPI Collect requests, and remote screen-sharing traps (such as AnyDesk or TeamViewer). Most payment apps rely on English-heavy, text-only warnings and evaluate transactions without checking live device context.

VeriPay-AI addresses this with an accessible, dual-mode Android app (Merchant Mode and Elderly Shield) backed by a **hybrid ML + OCR + AI architecture**. On-device **ML Kit Text Recognition** and an offline-trained text-only **TF-IDF (word 1–2 grams + char 3–5 grams) + balanced Logistic Regression smishing classifier** (`SmishingClassifier.kt`) run locally for instant, offline-first verdicts, while **Google Gemini** (via Firebase AI Logic) acts as a threshold-gated second opinion and visual tampering boost, and a companion **Python FastAPI backend** (`backend/` with `PaddleOCR`, `scikit-learn`, and SQLite) supports optional server-side inference.

## Features

| Feature | What it does | Works offline? |
| --- | --- | --- |
| Bank Notification Ingestion | `BankNotificationListener` captures incoming bank/UPI credit notifications, extracts the rupee amount and 12-digit UTR locally, stores them in the Room `bank_alerts` table, and announces credits via TTS. Suspicious notifications are queued for SMS checking. | Yes |
| Screenshot Verifier | Captures a receipt via camera or Android Photo Picker (or tests two bundled sample receipts). Runs bundled **ML Kit OCR** locally (with fuzzy UTR recovery), optionally boosts with **Gemini Vision** (tampering detection) or **FastAPI PaddleOCR**, cross-matches the 12-digit UTR and amount against the `bank_alerts` ledger, and speaks the verdict. | Yes (Hybrid mode auto-falls back to local ML Kit OCR + Room when offline; Offline ML Only mode never calls the network) |
| SMS Scam Analyzer | Runs instant local TRAI DLT header validation (`^[A-Z]{2}-[A-Z0-9]{5,6}$`), 10-digit personal sender checks, shortened-URL/urgency rules, and an on-device **TF-IDF (word 1–2 + char 3–5) + Logistic Regression** classifier (`assets/smishing_model.json`) emitting a three-level verdict (`SAFE`, `POSSIBLE_SCAM`, `SCAM`) with probability and top contributing tokens. In Hybrid mode, escalates to **Gemini AI** only in the uncertainty band (`[0.30, 0.70]`) or when rules disagree with ML, and never allows AI to silently clear an on-device scam warning. | Yes (Instant `"On-device check"` always runs offline first; zero error screen if Gemini/FastAPI is offline) |
| Context Risk Guard & Emergency Overlay | Reads live cellular/VoIP call state (`TelephonyManager` + `AudioManager`) and installed remote-access apps (`PackageManager`), checks the payee VPA against the local Room `scam_vpas` registry, computes a 0-100 risk score, lets users block/report VPAs locally, and opens a pulsing full-screen `EmergencyRiskOverlay` with vibration and TTS on `CRITICAL` scores. | Yes |
| Voice Assistant | Accepts voice input via Android `SpeechRecognizer` (or typed/quick-chip questions), sends the query along with the last 5 local bank alerts and current device context summary to Gemini AI, and speaks the response in Hindi or English. | No (requires network for Gemini; `SpeechRecognizer` may also need network depending on device) |
| Analysis Engine Switcher & Model Provenance | Persisted 3-mode selector in Viva Demo (`Hybrid ML + Gemini`, `Offline ML Only`, `FastAPI Server`) showing bundled model provenance (backend, `PROVISIONAL` badge when fallback weights are active, synthetic dataset size, full & hard-subset test F1, vocabulary size) plus a live FastAPI `/health` connection tester. | Yes (`Hybrid` and `Offline ML Only` work offline; `FastAPI Server` auto-falls back to local ML if server is unreachable) |
| Hindi / English Toggle with TTS | Top-bar language switcher persisted in DataStore Preferences (defaults to Hindi). Updates UI labels, bundled fonts (`Plus Jakarta Sans`, `Noto Sans Devanagari`, `JetBrains Mono`), and Android `TextToSpeech` output (`hi-IN` / `en-IN`). | Yes (once Android Hindi/English TTS voice data is installed on the device) |
| Viva Demo Simulator | Provides 4 one-tap simulated scenarios (Genuine Merchant Credit, Fake Screenshot Attack, Active Call + AnyDesk Collect Scam, Phishing KYC SMS) with a live millisecond latency and threat-count metrics footer. | Yes (all 4 scenarios work offline via Local ML/OCR fallback, or with Gemini/FastAPI when online) |

## Screenshots

| Home (Shield Dashboard) | Screenshot Verifier | SMS Scam Analyzer |
| :---: | :---: | :---: |
| <img src="docs/screenshots/home.jpg" alt="Home Screen" width="240" /> | <img src="docs/screenshots/scan.jpg" alt="Screenshot Verifier" width="240" /> | <img src="docs/screenshots/sms.jpg" alt="SMS Scam Analyzer" width="240" /> |
| **Context Risk Shield** | **Emergency Risk Overlay** | **Viva Demo Simulator** |
| <img src="docs/screenshots/security.jpg" alt="Context Risk Shield" width="240" /> | <img src="docs/screenshots/emergency_overlay.jpg" alt="Emergency Risk Overlay" width="240" /> | <img src="docs/screenshots/demo.jpg" alt="Viva Demo Simulator" width="240" /> |

> Note: These images are UI previews matching the current Compose screens; replace the files in `docs/screenshots/` with live physical-device captures whenever desired.

## System Design and Architecture

VeriPay-AI follows an MVVM structure with a single activity (`MainActivity`) hosting five Jetpack Compose screens driven by `VeriPayViewModel` and Kotlin `StateFlow`. Core verification works completely offline via bundled **ML Kit OCR** (`OnDeviceOcrEngine`), an offline-trained **Word (1–2) + Char (3–5) TF-IDF + Balanced Logistic Regression** smishing classifier (`SmishingClassifier` reading `assets/smishing_model.json`), TRAI DLT regex rules, Room SQLite, and Android TTS. When online, Hybrid mode escalates ambiguous or rule-disagreeing SMS messages to **Google Gemini** (via Firebase AI Logic + App Check) as a non-suppressing second opinion, or users can connect to the companion **Python FastAPI backend** (`backend/` with `PaddleOCR`, `scikit-learn`, and SQLite).

### Visual Architecture & Working Flow (`artifacts/`)

| End-to-End Working Architecture | Hybrid Two-Step SMS Safety Workflow |
| :---: | :---: |
| <img src="artifacts/working_architecture.png" alt="VeriPay-AI End-to-End Working Architecture" width="460" /> | <img src="artifacts/sms_working_flow.png" alt="Hybrid SMS Smishing Two-Step Decision and Safety Workflow" width="460" /> |

### System Design Diagram

```mermaid
flowchart TB
    subgraph UI["Presentation Layer (Jetpack Compose · Material 3)"]
        MA["MainActivity<br/>Adaptive Scaffold (NavBar / NavRail) + Voice FAB"]
        S1["HomeShieldScreen"]
        S2["MerchantScanScreen"]
        S3["SmsCheckScreen (SAFE / POSSIBLE_SCAM / SCAM)"]
        S4["RiskShieldScreen"]
        S5["VivaDemoScreen<br/>Engine Switcher + Provenance + 4 Scenarios"]
        C1["VoiceAssistantDialog"]
        C2["EmergencyRiskOverlay"]
        MA --> S1 & S2 & S3 & S4 & S5 & C1 & C2
    end

    subgraph STATE["State & Orchestration Layer"]
        VM["VeriPayViewModel<br/>3 Engine Modes · Uncertainty/Disagreement Escalation · Non-Suppression Safety"]
    end

    subgraph ONDEVICE["On-Device ML, OCR & Native OS Layer (Offline-Ready)"]
        ML["SmishingClassifier<br/>Word(1-2) + Char(3-5) Sublinear L2 TF-IDF + Balanced LogReg<br/>assets/smishing_model.json (9,214 features)"]
        OCR["OnDeviceOcrEngine<br/>Bundled ML Kit Latin OCR + Fuzzy UTR"]
        SP["SecurityParsers<br/>TRAI DLT Regex · 12-Digit UTR · Hard-Rule Override · Risk Engine"]
        BNL["BankNotificationListener<br/>NotificationListenerService + NotificationEventBus"]
        DCH["DeviceContextHelper<br/>TelephonyManager · AudioManager · PackageManager"]
        VAE["VoiceAlertEngine<br/>TextToSpeech (hi-IN/en-IN) · SpeechRecognizer · Vibrator"]
    end

    subgraph DATA["Local Persistence Layer"]
        PREFS["UserPreferencesRepository<br/>DataStore: language, shieldMode, engineMode, fastApiUrl"]
        REPO["VeriPayRepository -> VeriPayDao"]
        ROOM[("Room SQLite<br/>veripay_ai_ledger.db<br/>bank_alerts | scam_vpas | risk_events")]
        REPO <--> ROOM
    end

    subgraph OPTIONAL["Optional Boost / Companion Backends (Auto-Fallback to On-Device ML)"]
        GSS["GeminiSecurityService (Firebase AI Logic + App Check)<br/>Visual Tampering Boost · SMS Explanation · Voice Q&A"]
        FA["FastApiSecurityClient (OkHttp) -> backend/main.py<br/>FastAPI · PaddleOCR · scikit-learn TF-IDF LogReg · SQLite"]
    end

    UI <--> VM
    VM --> ML & OCR & SP
    VM <--> BNL & DCH & VAE & PREFS & REPO
    BNL --> REPO
    VM -.-> GSS
    VM -.-> FA
```

### Local Database Schema (`veripay_ai_ledger.db`)

```mermaid
erDiagram
    bank_alerts {
        INTEGER id PK
        TEXT utrNumber UK
        REAL amount
        TEXT senderHeader
        TEXT payerName
        TEXT rawText
        INTEGER receivedAt
    }

    scam_vpas {
        TEXT vpa PK
        INTEGER reportCount
        TEXT category
        INTEGER lastReported
    }

    risk_events {
        INTEGER id PK
        TEXT eventType
        INTEGER riskScore
        TEXT riskLevel
        TEXT hindiWarning
        TEXT englishWarning
        INTEGER latencyMs
        INTEGER createdAt
    }
```

## Core Workflows

### 1. Merchant Payment Screenshot Verification Workflow

```mermaid
sequenceDiagram
    actor Merchant
    participant UI as MerchantScanScreen
    participant VM as VeriPayViewModel
    participant OCR as OnDeviceOcrEngine (ML Kit)
    participant BOOST as Optional Gemini / FastAPI PaddleOCR
    participant DB as Room (bank_alerts / risk_events)
    participant TTS as VoiceAlertEngine

    Merchant->>UI: Take Photo / Pick Screenshot / Test Sample
    UI->>VM: verifyScreenshotUri() or verifyBundledSampleScreenshot()
    alt Offline ML Only
        VM->>OCR: extractReceiptFields(bitmap)
        OCR-->>VM: UTR, amount, payer, app
    else Hybrid (ML + Gemini)
        VM->>OCR: extractReceiptFields(bitmap)
        VM->>BOOST: analyzePaymentScreenshot(bitmap) [auto-fallback to ML Kit if offline]
        BOOST-->>VM: Merged UTR, amount, tamperingFlags
    else FastAPI Server
        VM->>BOOST: POST /api/v1/verify-screenshot (PaddleOCR + SQLite)
        Note over VM,OCR: Auto-falls back to local ML Kit OCR + Room if server unreachable
    end
    VM->>DB: findBankAlertByUtr(extractedUtr) & logRiskEvent()
    VM-->>UI: ScreenshotUiState.Result (Engine badge + Verified/Fake + latency ms)
    alt Verified
        VM->>TTS: speak(Hindi/English confirmation)
    else Fake or Unverified
        VM->>TTS: vibrateEmergency() + speak(fraud warning)
    end
```

### 2. Live Bank Notification Ingestion & SMS Scam Analysis Workflow

```mermaid
flowchart TD
    N["Incoming OS Notification<br/>(SMS / GPay / PhonePe / Paytm / Bank)"] --> BNL["BankNotificationListener.onNotificationPosted()"]
    BNL --> FILT{"Matches monitored package hint<br/>or payment/bank keywords?"}
    FILT -- No --> IGN["Ignore notification"]
    FILT -- Yes --> CRED{"SecurityParsers.isLikelyBankCreditNotification()"}

    CRED -- Yes --> SAVE["Insert BankAlertEntity into Room (bank_alerts)<br/>Log LIVE_BANK_CREDIT to risk_events"]
    SAVE --> BUS1["NotificationEventBus -> VeriPayViewModel"]
    BUS1 --> SPEAK1["Auto-speak credit amount in Hindi/English (TTS)"]

    CRED -- No --> HEUR["SecurityParsers.evaluateSmsHeuristics()"]
    HEUR --> SUS{"Heuristic flags or<br/>collect/KYC cue?"}
    SUS -- Yes --> BUS2["Queue CapturedSmsPreview in SmsCheckScreen"]
    BUS2 --> SMSUI["User submits SMS in SmsCheckScreen"]
    PASTE["User pastes SMS or taps preset"] --> SMSUI
    SMSUI --> LOCAL["Step 1 (Instant, Offline): SecurityParsers Rules + SmishingClassifier<br/>Word(1-2) + Char(3-5) TF-IDF + LogReg · Hard-Rule Override -> >= POSSIBLE_SCAM"]
    LOCAL --> EMIT["Emit Verdict Immediately ('On-device check') + Speak Warning"]
    EMIT --> MODE{"Active AnalysisEngineMode"}
    MODE -- "Offline ML Only" --> FINAL["Final Verdict Logged to Room (risk_events)"]
    MODE -- "Hybrid (ML + Gemini)" --> GATE{"mlProb in [0.30, 0.70]<br/>OR Rules != ML?"}
    GATE -- No --> FINAL
    GATE -- Yes --> GEM["Step 2: Async Gemini Second Opinion<br/>Non-Suppression Merge (On-device SCAM + Gemini SAFE -> POSSIBLE_SCAM)<br/>Offline / Timeout -> Keep Step 1 Intact"] --> FINAL
    MODE -- "FastAPI Server" --> FAST["POST /api/v1/analyze-sms<br/>(Auto-keeps Step 1 On-Device Verdict if Unreachable)"] --> FINAL
    FINAL --> VERDICT["Show SAFE / POSSIBLE_SCAM / SCAM Card + Source Badge + Top Risk Tokens"]
```

### 3. Elderly Context Risk Scoring & Emergency Overlay Workflow

```mermaid
flowchart TD
    TRIG["User checks UPI request in RiskShieldScreen<br/>(or triggers Viva Demo Scenario 03)"] --> CTX["DeviceContextHelper.captureSnapshot()"]
    CTX --> CALL["Check Cellular / WhatsApp VoIP Call<br/>(TelephonyManager + AudioManager)"]
    CTX --> REM["Check Installed Remote-Access Apps<br/>(AnyDesk, TeamViewer, QuickSupport, RustDesk)"]
    TRIG --> VPA["VeriPayRepository.findScamVpa(payeeVpa)"]

    CALL --> SCORE["SecurityParsers.computeContextRisk()<br/>Active Call: +45 | Remote App: +50<br/>COLLECT_REQUEST: +35 | Scam VPA: +40<br/>(Capped at 100)"]
    REM --> SCORE
    VPA --> SCORE

    SCORE --> LOG["Log CONTEXT_RISK_* to Room (risk_events)"]
    LOG --> LEVEL{"Final Risk Score"}
    LEVEL -- "< 35 (LOW)" --> LOW["Show Safe Result Card + TTS"]
    LEVEL -- "35 to 69 (MEDIUM)" --> MED["Show Caution Result Card + TTS"]
    LEVEL -- ">= 70 (CRITICAL)" --> CRIT["Launch Full-Screen EmergencyRiskOverlay<br/>Pulsing Red Border + Vibration + Urgent Hindi/English TTS"]
    CRIT --> ACT{"User Action"}
    ACT -- "Speak Again" --> REPLAY["Replay Voice Warning"]
    ACT -- "Block & Report" --> BLOCK["Upsert VPA in Room (scam_vpas) + Dismiss"]
    ACT -- "Dismiss" --> CLOSE["Stop TTS + Close Overlay"]
```

### 4. Voice Shield Assistant Workflow

```mermaid
sequenceDiagram
    actor User
    participant Dialog as VoiceAssistantDialog
    participant VAE as VoiceAlertEngine
    participant VM as VeriPayViewModel
    participant Local as Room + DeviceContextHelper
    participant AI as GeminiSecurityService

    User->>Dialog: Tap Mic (RECORD_AUDIO) / Quick Chip / Type Question
    opt Voice Input
        Dialog->>VAE: startListening(hi-IN or en-IN)
        VAE-->>VM: Transcribed query
    end
    VM->>Local: Fetch last 5 bank_alerts + live DeviceContextSnapshot
    Local-->>VM: Ledger summary + call/remote-app status
    VM->>AI: answerVoiceQuery(query, ledgerSummary, deviceContext, language)
    AI-->>VM: JSON (answerHindi, answerEnglish)
    VM-->>Dialog: VoiceUiState.Answered (text + latency ms)
    VM->>VAE: speak(localized answer)
```

## Smishing ML Model & Honest Evaluation

> **Synthetic & Provisional Provenance Notice**:
> 1. **100% Synthetic Dataset (`source=synthetic`, `real=0`)**: All `800` messages in `ml/data/smishing_dataset.csv` are synthetic with placeholder identifiers only. Reported metrics measure performance on this synthetic benchmark and **do not represent real-world production accuracy**.
> 2. **Provisional Fallback Weights (`provisional: true`)**: Because `pip` and `scikit-learn` were unavailable in the offline build container, the currently exported `app/src/main/assets/smishing_model.json` and `ml/outputs/metrics.json` were produced by the exact pure-Python TF-IDF + balanced Logistic Regression fallback (`backend: "pure-python fallback"`, `random_seed: 42`). Rerun `pip install -r ml/requirements.txt && python3 ml/train_smishing.py` on a laptop or Google Colab to regenerate non-provisional `scikit-learn` weights before citing numbers in final papers or slides.

### Model Architecture (Trained Offline, Executed On-Device)

- **Feature Extraction (Text-Only)**: Concatenated `FeatureUnion` of **Word 1–2 grams** (`2,714` features, regex `[a-z0-9\u0900-\u097f]+` covering English, Hinglish, and Devanagari) and **Character 3–5 grams** (`6,500` features, catching lookalikes like `SBl`, `b1t.ly`, and Hinglish spelling drift), using sublinear TF (`1 + ln(tf)`) and independent L2 normalization per block (**`9,214` total features**). `SecurityParsers` DLT/sender/URL rule outputs are **not** fed into ML features so baseline comparisons remain clean.
- **Classifier & Validation-Only Tuning**: Balanced Logistic Regression (`class_weight="balanced"`, `random_state=42`). Regularization `C = 2.0` was selected via **5-fold CV on the training split** (`mean F1 = 0.9790 ± 0.0114`), and the decision threshold (`0.50`) was tuned strictly on `val.csv`. The test split (`test.csv`) was evaluated **once**.
- **On-Device Inference & Safety Rules (`SmishingClassifier.kt`)**:
  - **Step 1 (Instant, Offline)**: Runs `SecurityParsers` rules + `SmishingClassifier` immediately (`"On-device check"`). A **hard-rule safety override** guarantees at least `POSSIBLE_SCAM` when multiple severe rule flags fire together (non-DLT/10-digit sender + short link + urgency words), even if ML probability is low.
  - **Step 2 (Conditional Hybrid Second Opinion)**: Escalates to Gemini **only** when `mlProb ∈ [0.30, 0.70]` (verified to bracket threshold `0.50`) **or** when DLT/URL rules disagree with ML. Gemini may raise a warning but **never silently removes one** (if on-device flagged scam and Gemini leans safe, the card renders amber `POSSIBLE_SCAM` with a bilingual disagreement notice).
  - **Exact Kotlin ↔ Python Parity**: Verified by JUnit (`ExampleUnitTest.kt`) across `20` locked test samples (`6` Devanagari Hindi, `6` Hinglish, `8` English) with `|Kotlin prob - Python prob| <= 1e-4` on all 20 messages.

### Dataset Summary (`ml/data/DATASET.md`)

- **Raw pool -> Cleaned**: `818` candidates -> `13` exact duplicates removed, `5` near-duplicates removed (after digit/URL normalization) -> **`800` cleaned messages** (`400` scam / `400` genuine).
- **Difficulty Quadrants**: `200` easy scams, `200` hard scams (polite wording without links, lookalikes, subtle Hindi/Hinglish, DLT-looking scam headers), `200` easy genuine, `200` hard genuine (real bank KYC reminders, bank alerts with valid links or `"urgent"`, registered promos with short links, telecom/delivery/EMI notices).
- **Languages**: `373` English (`en`), `215` Hindi Devanagari (`hi`), `212` Hinglish (`hinglish`).
- **Group-Aware Stratified Splits (`random_state=42`, zero skeleton overlap)**: `train.csv` = `560` (70%), `val.csv` = `120` (15%), `test.csv` = `120` (15%, including `60` hard messages).

### Locked Test Set Metrics & Baseline Comparison (`ml/outputs/metrics.json`)

| Model / Baseline | Test Split | Accuracy | Precision (Scam) | Recall (Scam) | F1 (Scam) | Macro-F1 | Weighted-F1 | ROC-AUC |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| **TF-IDF (Word 1–2 + Char 3–5) + LogReg** *(provisional)* | Full Test (`n=120`) | `0.9917` | `1.0000` | `0.9833` | `0.9916` | `0.9917` | `0.9917` | `1.0000` |
| **TF-IDF (Word 1–2 + Char 3–5) + LogReg** *(provisional)* | Hard Subset (`n=60`) | `0.9833` | `1.0000` | `0.9667` | `0.9831` | `0.9833` | `0.9833` | `1.0000` |
| **Rules Only (`SecurityParsers` Baseline)** | Full Test (`n=120`) | `0.6167` | `1.0000` | `0.2333` | `0.3784` | `0.5506` | `0.5506` | `0.7635` |
| **Rules Only (`SecurityParsers` Baseline)** | Hard Subset (`n=60`) | `0.5000` | `0.0000` | `0.0000` | `0.0000` | `0.3333` | `0.3333` | `0.5861` |
| **Gemini Baseline (`ml/evaluate_gemini.py`)** | Full Test (`n=120`) | `not measured` *(no `GEMINI_API_KEY` set locally)* | — | — | — | — | — | — |

### Confusion Matrices (Locked Test Set)

**TF-IDF + LogReg — Full Test (`n=120`, Provisional)**

| | Predicted Genuine (`0`) | Predicted Scam (`1`) |
| --- | ---: | ---: |
| **Actual Genuine (`0`)** | **TN = 60** | **FP = 0** |
| **Actual Scam (`1`)** | **FN = 1** | **TP = 59** |

**TF-IDF + LogReg — Hard Subset (`n=60`, Provisional)** vs. **Rules-Only Full Test (`n=120`)**

| Model & Split | TN | FP | FN | TP |
| --- | ---: | ---: | ---: | ---: |
| TF-IDF + LogReg — Hard Subset (`n=60`) | `30` | `0` | `1` | `29` |
| Rules Only (`SecurityParsers`) — Full Test (`n=120`) | `60` | `0` | `46` | `14` |
| Rules Only (`SecurityParsers`) — Hard Subset (`n=60`) | `30` | `0` | `30` | `0` |

### Visual Evaluation Artifacts (`artifacts/`)

All charts below are generated directly from `ml/outputs/metrics.json`, `ml/outputs/cv_scores.json`, and `ml/data/*.csv` via `python3 ml/generate_artifacts.py`.

| Confusion Matrix — Full Test & Hard Subset (`artifacts/confusion_matrix.png`) | ROC Curve & Escalation Band (`artifacts/roc_curve.png`) |
| :---: | :---: |
| <img src="artifacts/confusion_matrix.png" alt="Confusion Matrix (Full Test and Hard Subset)" width="460" /> | <img src="artifacts/roc_curve.png" alt="ROC Curve and Hybrid Escalation Threshold Analysis" width="460" /> |
| **Baseline Comparison: Rules-Only vs. ML (`artifacts/baseline_comparison.png`)** | **Dataset Composition & Splits (`artifacts/dataset_distribution.png`)** |
| <img src="artifacts/baseline_comparison.png" alt="Baseline Comparison: Rules-Only vs TF-IDF + LogReg" width="460" /> | <img src="artifacts/dataset_distribution.png" alt="Dataset Composition and Group-Aware Split Breakdown" width="460" /> |

### Error Analysis (`ml/outputs/error_analysis.csv`)

- **TF-IDF + LogReg (1 error / 120 test messages)**: Single False Negative on the hard subset — `SMS_0498` (`en`, `hard`, `otp_phishing`, sender `VK-BNKVER`, `prob = 0.473143`), a polite, link-free card-fee waiver lure asking the victim to read out a verification code when an agent calls. Because `0.4731` sits inside `[0.30, 0.70]`, Hybrid mode automatically escalates it to Gemini for a second opinion.
- **Rules-Only Baseline (46 errors / 120 test messages)**: Missed `46/60` scams overall (`30/30` hard scams) whenever phishing messages avoided obvious short links, personal mobile numbers, or fixed English keywords—demonstrating why adding multilingual word+char TF-IDF ML significantly improves recall.

## Tech Stack

All Android library versions below are taken directly from `gradle/libs.versions.toml`, `gradle/wrapper/gradle-wrapper.properties`, and `app/build.gradle.kts`.

| Category | Library / Tool | Version / Details |
| --- | --- | --- |
| Language & Build | Kotlin (`org.jetbrains.kotlin.plugin.compose`) | `2.4.21` |
| Build System | Android Gradle Plugin (AGP) / Gradle Wrapper | `9.1.1` / `9.3.1` |
| Symbol Processing | KSP (`com.google.devtools.ksp`) | `2.3.14` |
| UI Framework | Jetpack Compose BOM (Material 3, UI, Preview, Material Icons) | `2024.09.00` |
| AndroidX Core & Activity | `androidx.core:core-ktx` / `androidx.activity:activity-compose` | `1.18.0` / `1.10.1` |
| Lifecycle & State | `androidx.lifecycle` (Runtime KTX, Runtime Compose, ViewModel Compose) | `2.8.7` |
| Async | `kotlinx-coroutines-core` & `kotlinx-coroutines-android` | `1.10.2` |
| Local Database | AndroidX Room (`room-runtime`, `room-ktx`, `room-compiler`) | `2.7.0` |
| Preferences | AndroidX DataStore Preferences (`datastore-preferences`) | `1.1.7` |
| On-Device Smishing ML | Custom Kotlin `SmishingClassifier` (Word 1–2 + Char 3–5 sublinear L2 TF-IDF + Balanced LogReg, `assets/smishing_model.json`) | Bundled (`9,214` features) |
| Offline ML Pipeline (`ml/`) | Python 3.11+, `scikit-learn`, `pandas`, `numpy`, `matplotlib`, `joblib` (with pure-Python stdlib fallback) | See `ml/requirements.txt` |
| On-Device OCR | Google ML Kit Text Recognition (`com.google.mlkit:text-recognition`) | `16.0.1` |
| Networking | OkHttp (`com.squareup.okhttp3:okhttp`) for optional FastAPI server mode | `4.10.0` |
| Cloud AI & Attestation | Firebase BOM (`firebase-ai`, `firebase-appcheck-recaptcha`, `firebase-appcheck-debug`) | `35.1.0` |
| Firebase Plugin | Google Services Gradle Plugin (`com.google.gms.google-services`) | `4.5.0` |
| Secrets Plugin | Secrets Gradle Plugin (`secrets-gradle-plugin`) | `2.0.1` |
| Companion Backend (`backend/`) | Python 3, FastAPI, Uvicorn, `scikit-learn`, `PaddleOCR`, SQLite | See `backend/requirements.txt` |
| Voice & Telemetry | Android `TextToSpeech` (`hi-IN`/`en-IN`), `SpeechRecognizer`, `NotificationListenerService`, `TelephonyManager`, `AudioManager` | Platform SDK (`minSdk 24`, `targetSdk 36`) |
| Typography | Bundled TTF fonts (`Plus Jakarta Sans`, `Noto Sans Devanagari`, `JetBrains Mono`) | Local assets |
| Image Loading | Coil Compose (`io.coil-kt:coil-compose`) *(declared in Gradle, not currently invoked in UI)* | `2.7.0` |
| Testing | JUnit 4 / Robolectric / Coroutines Test / AndroidX Test & Espresso | `4.13.2` / `4.16.1` / `1.10.2` / `1.3.0` |

Note: CameraX, Navigation Compose, Retrofit, Firebase Auth, and Firebase Firestore are not used in this build.

## Project Structure

```text
.
├── app/
│   ├── build.gradle.kts                  # App module config (minSdk 24, targetSdk 36, dependencies)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml       # Permissions, targeted <queries>, BankNotificationListener, FileProvider, networkSecurityConfig
│       │   ├── assets/
│       │   │   └── smishing_model.json   # Exported Word(1-2)+Char(3-5) TF-IDF + LogReg weights & metadata
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt       # App entry point, configureAppCheck(), adaptive Scaffold & navigation shell
│       │   │   ├── ai/
│       │   │   │   ├── AppCheckSetup.kt          # Firebase App Check init (debug provider vs reCAPTCHA)
│       │   │   │   └── GeminiSecurityService.kt  # Optional Gemini boost for tampering detection, SMS & voice Q&A
│       │   │   ├── ml/
│       │   │   │   ├── SmishingClassifier.kt     # Offline Word(1-2)+Char(3-5) TF-IDF + LogReg classifier (exact Python parity)
│       │   │   │   └── OnDeviceOcrEngine.kt      # Bundled ML Kit Text Recognition + fuzzy 12-digit UTR extractor
│       │   │   ├── network/
│       │   │   │   └── FastApiSecurityClient.kt  # OkHttp client for companion Python FastAPI backend (/health, OCR, SMS)
│       │   │   ├── data/local/
│       │   │   │   ├── Entities.kt               # Room entities: BankAlertEntity, ScamVpaEntity, RiskEventEntity
│       │   │   │   ├── VeriPayDao.kt             # Room DAO queries for alerts, scam VPAs, and audit events
│       │   │   │   ├── VeriPayDatabase.kt        # Room singleton database (veripay_ai_ledger.db)
│       │   │   │   ├── VeriPayRepository.kt      # Local data repository + initial demo seed data
│       │   │   │   └── UserPreferencesRepository.kt # DataStore preferences (language, mode, engineMode, fastApiUrl)
│       │   │   ├── domain/
│       │   │   │   ├── AppModels.kt              # Enums, engine modes, ML metadata, server health, UI state models
│       │   │   │   └── SecurityParsers.kt        # DLT regex, UTR/amount extraction, SMS heuristics, risk scoring
│       │   │   ├── service/
│       │   │   │   ├── BankNotificationListener.kt # NotificationListenerService + NotificationEventBus
│       │   │   │   ├── DeviceContextHelper.kt    # Cellular/VoIP call detection & remote-access package checks
│       │   │   │   └── VoiceAlertEngine.kt       # Android TextToSpeech, SpeechRecognizer, and emergency vibration
│       │   │   └── ui/
│       │   │       ├── VeriPayViewModel.kt       # Central MVVM state holder, 3-mode ML/OCR/AI/FastAPI orchestration
│       │   │       ├── components/
│       │   │       │   ├── EmergencyRiskOverlay.kt  # Full-screen pulsing critical scam alert dialog
│       │   │       │   └── VoiceAssistantSheet.kt   # Voice & text Q&A dialog with quick prompts
│       │   │       ├── screens/
│       │   │       │   ├── HomeShieldScreen.kt      # Dual-mode home dashboard, status banner, ledger, activity feed
│       │   │       │   ├── MerchantScanScreen.kt    # Camera/gallery/sample screenshot verification screen
│       │   │       │   ├── SmsCheckScreen.kt        # SMS input, quick presets, ML probability & top-token verdict screen
│       │   │       │   ├── RiskShieldScreen.kt      # Live OS telemetry, context risk form, scam VPA registry
│       │   │       │   └── VivaDemoScreen.kt        # Engine switcher, ML metrics strip, 4-scenario live demo runner
│       │   │       └── theme/
│       │   │           ├── Color.kt                 # Light & dark semantic color palette tokens
│       │   │           ├── Theme.kt                 # VeriPayTheme and LocalVeriPayColors provider
│       │   │           └── Type.kt                  # Bundled font families and Hindi/English typography scale
│       │   └── res/
│       │       ├── drawable/             # Custom adaptive launcher icon and 2 bundled sample UPI receipts
│       │       ├── font/                 # Local TTF fonts (Plus Jakarta Sans, Noto Sans Devanagari, JetBrains Mono)
│       │       ├── values/               # strings.xml, colors.xml, themes.xml
│       │       └── xml/                  # file_paths.xml, network_security_config.xml, backup rules
│       ├── test/java/com/example/        # JVM unit tests (SecurityParsers + 20-sample SmishingClassifier parity) & Robolectric test
│       └── androidTest/java/com/example/ # Instrumented test template
├── artifacts/                            # Presentation-ready high-DPI PNG visual artifacts (embedded in README)
│   ├── confusion_matrix.png              # Side-by-side Full Test (n=120) & Hard Subset (n=60) confusion matrices + KPIs
│   ├── roc_curve.png                     # ML vs Rules-Only ROC curves, [0.30, 0.70] escalation gauge & SMS_0498 callout
│   ├── baseline_comparison.png           # Grouped bar chart comparing Rules-Only vs TF-IDF + LogReg (Full & Hard)
│   ├── dataset_distribution.png          # Language x class balance, difficulty quadrants, 70/15/15 splits & scam types
│   ├── working_architecture.png          # End-to-end VeriPay-AI offline + hybrid system working architecture diagram
│   └── sms_working_flow.png              # Two-step instant offline -> conditional Gemini -> non-suppression safety flow
├── ml/                                   # Offline smishing dataset, training, baseline evaluation, and model export
│   ├── requirements.txt                  # scikit-learn, pandas, numpy, matplotlib, joblib
│   ├── train_smishing.py                 # 5-fold CV + val threshold tuning + locked test eval + Android JSON export
│   ├── evaluate_gemini.py                # Optional Gemini baseline on test.csv (writes "not measured" without API key)
│   ├── generate_artifacts.py             # Reads real CSV/JSON outputs & drives high-DPI PNG artifact rendering
│   ├── RenderArtifacts.java              # Anti-aliased Java 21 Graphics2D renderer using bundled Plus Jakarta / Mono fonts
│   ├── data/
│   │   ├── generate_dataset.py           # Generates & cleans 800 synthetic multilingual SMS + group-aware 70/15/15 splits
│   │   ├── DATASET.md                    # Script-generated datasheet (counts, biases, limitations, synthetic disclaimer)
│   │   └── smishing_dataset.csv          # Full cleaned dataset (+ train.csv, val.csv, test.csv)
│   └── outputs/                          # metrics.json, cv_scores.json, classification_report.txt, confusion_matrix.png,
│                                         # roc_curve.png, error_analysis.csv, parity_samples.json, gemini_metrics.json
├── backend/                              # Optional companion Python FastAPI + PaddleOCR + SQLite server
│   ├── main.py                           # FastAPI REST API (/health, /api/v1/verify-screenshot, /analyze-sms, /context-risk)
│   ├── requirements.txt                  # FastAPI, Uvicorn, scikit-learn, PaddleOCR, Pillow, edge-tts
│   ├── seed_demo_data.py                 # Seeds SQLite with demo UTR 412345678901 & scam VPAs
│   ├── evaluate_pipeline.py              # Companion FastAPI/SQLite/Risk benchmark script
│   ├── database/db.py                    # SQLite schema & CRUD helpers (bank_alerts, scam_vpas, risk_events)
│   ├── models/                           # FastAPI server-side SMS model artifacts
│   └── services/
│       ├── sms_analyzer.py               # TRAI DLT regex + server-side TF-IDF LogReg inference
│       ├── ocr_verifier.py               # PaddleOCR receipt UTR/amount parser + SQLite ledger verifier
│       └── risk_engine.py                # Context-risk scoring service
├── docs/screenshots/                     # App screenshots referenced in this README
├── gradle/libs.versions.toml             # Centralized dependency version catalog
├── build.gradle.kts                      # Root Gradle plugin declarations
└── settings.gradle.kts                   # Gradle settings (rootProject.name = "VeriPay-AI")
```

## Getting Started

### Prerequisites

- **Android Studio**: Ladybug or newer with AGP 9.x support (check compatibility with AGP `9.1.1` / Gradle `9.3.1`).
- **JDK**: Java 17 or 21 runtime for Gradle (bytecode target is Java 11).
- **Android SDK**: Android SDK Platform 36 (`compileSdk = 36`, `targetSdk = 36`), minimum device API level 24 (Android 7.0).
- **Test Device or Emulator**: A physical Android device is recommended for testing `BankNotificationListener`, real call state, camera capture, vibration, and Hindi TTS. An emulator with Google Play services works for UI, Room, and Viva Demo testing.

### Clone and Open

```bash
git clone <repository-url>
cd VeriPay-AI
```

Open the project root in Android Studio and wait for Gradle sync to finish.

### Firebase Setup

VeriPay-AI uses **Firebase AI Logic** (`com.google.firebase:firebase-ai`) and **Firebase App Check** to access Gemini without embedding a Gemini API key in the APK.

`app/google-services.json`, `.env`, `local.properties`, and signing keystores (`*.keystore`, `*.jks`) are ignored by `.gitignore` and must NOT be committed to version control.

1. Create or open a project in the [Firebase Console](https://console.firebase.google.com/).
2. Register an Android app with package name `com.aistudio.veripayai.vkrmzq` (or update `applicationId` in `app/build.gradle.kts` to match your Firebase app).
3. Download `google-services.json` and place it at `app/google-services.json`.
4. In the Firebase Console, enable **Firebase AI Logic** (Gemini Developer API backend).
5. Enable **Firebase App Check** for the Android app:
   - **Debug builds**: `AppCheckSetup.kt` installs `DebugAppCheckProviderFactory`. Register the debug token printed in Logcat (or pass it via intent extra `FIREBASE_APPCHECK_DEBUG_TOKEN`) under Firebase Console -> App Check -> Apps -> Manage debug tokens.
   - **Release builds**: `AppCheckSetup.kt` uses `RecaptchaAppCheckProviderFactory` and looks up a string resource named `recaptcha_site_key` (`res/values/strings.xml` or a build-injected resource). Provide a valid reCAPTCHA site key before shipping a release build.

### Build and Run

```bash
# Build the debug APK
./gradlew assembleDebug

# Install the debug APK on a connected device or running emulator
./gradlew installDebug
```

Note: `app/build.gradle.kts` references `${rootDir}/debug.keystore` for the `debugConfig` signing configuration. If you build outside AI Studio without that keystore, generate a standard Android debug keystore at the project root or adjust the signing config locally.

### Offline ML Training & Evaluation (`ml/`)

The smishing classifier is always trained offline on a laptop or Google Colab and exported into `app/src/main/assets/smishing_model.json`. To reproduce dataset generation, train with `scikit-learn` (clearing the `provisional` flag), evaluate baselines, and verify Kotlin parity:

```bash
# 1. Install Python ML dependencies (recommended inside a virtualenv)
python3 -m venv .venv
source .venv/bin/activate   # On Windows: .venv\Scripts\activate
pip install -r ml/requirements.txt

# 2. Regenerate cleaned 800-message synthetic dataset, group-aware splits, and DATASET.md
python3 ml/data/generate_dataset.py

# 3. Train Word(1-2)+Char(3-5) TF-IDF + Balanced LogReg, evaluate on locked test.csv,
#    generate confusion_matrix.png & roc_curve.png, and export app/src/main/assets/smishing_model.json
python3 ml/train_smishing.py

# 4. Optional: evaluate Gemini baseline on the same locked test.csv (writes "not measured" if no key)
python3 ml/evaluate_gemini.py

# 5. Regenerate all 6 high-DPI PNG visual artifacts in artifacts/ (and sync ml/outputs/ plots)
python3 ml/generate_artifacts.py

# 6. Verify exact Kotlin <-> Python probability parity (<= 1e-4 across 20 multilingual test samples)
./gradlew :app:testDebugUnitTest --tests "com.example.ExampleUnitTest"
```

### Companion Python FastAPI Backend (`backend/`)

The Android app works standalone offline using bundled ML Kit OCR and `app/src/main/assets/smishing_model.json`. To run the optional **Python FastAPI + PaddleOCR + SQLite** backend on your laptop for viva demos:

```bash
pip install -r backend/requirements.txt
PYTHONPATH=backend python3 backend/seed_demo_data.py
uvicorn main:app --app-dir backend --host 0.0.0.0 --port 8000
```

To connect the Android app to the running FastAPI server:
1. Open the **Viva Demo Simulator** (flask icon in the top bar).
2. In the **Analysis Engine** card, select **FastAPI Server**.
3. Enter `http://10.0.2.2:8000` (Android Emulator) or `http://<YOUR_LAPTOP_LAN_IP>:8000` (physical phone on the same Wi-Fi) and tap **Test Server**.

### First-Run Steps on a Device

1. **Grant Notification Access**: Tap **Notification Access** on the Home screen permission banner (or open **Settings -> Notifications -> Device & app notifications / Notification access** and enable **VeriPay-AI Bank Alert Shield**).
   - **Android 13+ sideloaded APKs**: If the toggle is greyed out with "Restricted setting", open **Settings -> Apps -> VeriPay-AI -> three-dot menu (top right) -> Allow restricted settings**, authenticate, and then re-open Notification Access to enable it.
2. **Grant Call Check permission (optional but recommended)**: Tap **Call Check** on the Home banner to grant `READ_PHONE_STATE` for cellular call detection (VoIP detection via `AudioManager` still runs without it).
3. **Grant Microphone and Camera permissions**: Requested on demand when you tap the mic in **Voice Shield** or **Take Photo** in **Scan**.
4. **Install Hindi TTS Voice Data**: Open **Settings -> Accessibility / System -> Text-to-speech output -> Preferred engine (Speech Recognition and Synthesis from Google) -> Settings -> Install voice data -> Hindi (India)** so Hindi alerts are spoken clearly instead of falling back to English (`Locale.US`).

## Permissions and Privacy

### Manifest Permissions and Package Queries

| Entry in `AndroidManifest.xml` | Type | Why it is needed |
| --- | --- | --- |
| `android.permission.INTERNET` | Install-time | Calls Google Gemini via Firebase AI Logic and Firebase App Check. |
| `android.permission.ACCESS_NETWORK_STATE` | Install-time | Required by Firebase SDKs to check connectivity. |
| `android.permission.VIBRATE` | Install-time | Triggers emergency vibration pattern on fake screenshots, scam SMS, and critical context risk alerts. |
| `android.permission.READ_PHONE_STATE` | Runtime | Reads `TelephonyManager.callState` in `DeviceContextHelper` to detect active cellular calls. |
| `android.permission.RECORD_AUDIO` | Runtime | Captures spoken questions via Android `SpeechRecognizer` in `VoiceAssistantDialog`. |
| `android.permission.CAMERA` | Runtime | Takes photos of customer UPI payment proofs via `ActivityResultContracts.TakePicture` (`camera` hardware marked `required="false"`). |
| `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE` | Special system setting | Allows `BankNotificationListener` to read bank/UPI credit and suspicious SMS notifications. |
| `<queries>` (`com.anydesk.anydeskandroid`, `com.teamviewer.teamviewer.market.mobile`, `com.teamviewer.quicksupport.market`, `com.carriez.flutter_hbb`) | Package visibility | Targeted Play-policy-compliant package checks in `DeviceContextHelper` to detect installed remote-access apps without requesting `QUERY_ALL_PACKAGES`. |
| `<queries>` (`RecognitionService`, `TTS_SERVICE`) | Intent visibility | Allows querying Android speech recognition and Text-to-Speech services on Android 11+. |

### Data Handling and Cloud Transmission

- **No user account or login**: The app has no authentication, no user profile, and no custom backend server.
- **Data stored strictly on-device**:
  - Local Room SQLite database (`veripay_ai_ledger.db`): `bank_alerts`, `scam_vpas`, and `risk_events`.
  - Local DataStore (`veripay_preferences`): selected language, shield mode (Merchant vs. Elderly), and auto-speak flag.
  - Temporary camera photos are written to app-private cache (`cache/captures/`) via `FileProvider`.
  - Note: `android:allowBackup="true"` is currently enabled in `AndroidManifest.xml`.
- **Data sent to the cloud (Google Gemini via Firebase AI Logic)**:
  - **Screenshot Verifier**: In Hybrid mode, the selected or captured payment screenshot (downscaled to max 1280px) is sent to Gemini for tampering analysis; in Offline ML Only mode, it stays on-device.
  - **SMS Scam Analyzer**: Always classified on-device first (`SmishingClassifier` + DLT rules). In Hybrid mode, the sender ID, message body, and local flags are sent to Gemini **only** when the ML probability falls in the uncertainty band (`[0.30, 0.70]`) or when DLT/URL rules disagree with ML; in Offline ML Only mode, nothing leaves the device.
  - **Voice Assistant**: The spoken/typed question, a text summary of up to 5 recent local `bank_alerts` (amount, payer name, sender header, UTR), and the current call/remote-app status are sent to Gemini to answer payment and safety questions.
  - **Firebase App Check**: Device attestation tokens are exchanged with Firebase to authorize AI Logic requests.

## Demo Guide (Viva Demo Simulator)

Open the **Viva Demo Simulator** by tapping the flask icon in the top app bar or the **Viva Demo Mode** button on the Home screen.

> All four scenarios below are **local/AI simulations** designed for live project evaluation. They do not connect to any bank account or initiate real UPI transfers.

1. **Scenario 01 — Simulate Genuine Merchant Credit**
   - **Action**: Tap **Run Scenario 01**.
   - **What happens**: Inserts a simulated `VM-SBIUPI` alert for ₹500 (`UTR 412345678901`, payer `Ramesh Kumar`) into Room `bank_alerts`, logs a `DEMO_GENUINE_CREDIT` event, and triggers TTS.
   - **Expected result**: Snackbar displays confirmation, the app speaks *"500 रुपये आपके खाते में आ गए हैं।"* (or English equivalent), and the metrics footer logs `VERIFIED ₹500` with response latency in ms.

2. **Scenario 02 — Simulate Fake Screenshot Attack** *(works offline via ML Kit OCR; uses Gemini tampering boost in Hybrid mode when online)*
   - **Action**: Tap **Run Scenario 02**.
   - **What happens**: Navigates to the **Scan** screen, loads the bundled sample fake receipt (`img_fake_upi_proof_1796814817495.jpg`), extracts the UTR locally via ML Kit OCR (plus optional Gemini/FastAPI boost), and checks the UTR against Room `bank_alerts`.
   - **Expected result**: Red **FAKE / UNVERIFIED PAYMENT** verdict card appears with extracted UTR/amount and latency, phone vibrates, and TTS announces the fraud warning.

3. **Scenario 03 — Simulate Active Call + UPI Collect Scam**
   - **Action**: Tap **Run Scenario 03**.
   - **What happens**: Runs `evaluateContextRisk` with `isOnCall = true`, `screenShareAppName = "AnyDesk (com.anydesk.anydeskandroid)"`, `upiAction = "COLLECT_REQUEST"`, `amount = 4999.0`, and `payeeVpa = "refund@okaxis"`.
   - **Expected result**: Risk score computes to `100/100 (CRITICAL)`, triggers emergency vibration, speaks the urgent PIN warning, and opens the full-screen pulsing red `EmergencyRiskOverlay` with **Speak Again**, **Block & Report**, and **Dismiss** buttons.

4. **Scenario 04 — Simulate Phishing KYC SMS** *(works offline via `SmishingClassifier`; escalates to Gemini in Hybrid mode only for uncertainty band or rule/ML disagreement)*
   - **Action**: Tap **Run Scenario 04**.
   - **What happens**: Navigates to the **SMS** screen with sender `+919876543210` and a fake SBI YONO KYC expiry message containing `bit.ly/sbi-kyc-verify`, then runs instant `SecurityParsers` rules + `SmishingClassifier` (with optional Gemini second opinion in Hybrid mode).
   - **Expected result**: Red **PHISHING / SCAM SMS** card appears immediately with `"On-device check"` source badge, ML scam probability, top risk tokens, `NON-DLT` badge, latency in ms, vibration, and spoken warning.

## Testing

### Automated Tests Currently in the Repository

| Test File | Type | What it covers |
| --- | --- | --- |
| `app/src/test/java/com/example/ExampleUnitTest.kt` | JVM Unit Test (5 tests) | `SecurityParsers` (TRAI DLT header validation, 12-digit UTR & amount extraction, critical Context Risk score = `100 / CRITICAL`), `SmishingClassifier` phishing vs genuine check, and strict **20-sample multilingual parity** (`6` Devanagari Hindi, `6` Hinglish, `8` English) asserting `\|Kotlin - Python\| <= 1e-4` against `ml/outputs/parity_samples.json`. |
| `app/src/test/java/com/example/ExampleRobolectricTest.kt` | Robolectric JVM Test (1 test) | Verifies `R.string.app_name` resolves to `"VeriPay-AI"` (configured with `@Config(sdk = [36])`). |
| `app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt` | Instrumented Test (1 template test) | Verifies `BuildConfig.APPLICATION_ID` matches the target context package name. |
| `ml/train_smishing.py` & `ml/evaluate_gemini.py` | Offline ML Evaluation | Runs 5-fold train CV, validation threshold tuning, single locked test evaluation (full set & hard subset), rules-only vs ML baseline comparison, confusion matrix/ROC generation, and `error_analysis.csv`. |

Run local unit tests:

```bash
./gradlew :app:testDebugUnitTest --tests "com.example.ExampleUnitTest"
```

Run instrumented tests on a connected device or emulator:

```bash
./gradlew :app:connectedDebugAndroidTest
```

### Manual Test Checklist

- [ ] **Fake notification from another app**: Post a test notification from a non-bank app containing `"Rs 500 credited"` vs. a 10-digit mobile sender title and verify how `BankNotificationListener` filters or ingests it.
- [ ] **Screenshot with unknown UTR**: Pick a payment screenshot (or tap **Fake ₹500** in Scan) whose 12-digit UTR is not in `bank_alerts`, and verify a red `FAKE / UNVERIFIED` verdict and vibration trigger.
- [ ] **Airplane-mode behavior**: Enable Airplane Mode (or switch to **Offline ML Only** in Viva Demo) and confirm Scan (ML Kit OCR), SMS Analyze (TF-IDF + LogReg ML), Context Risk Guard, and all 4 Viva Demo scenarios work offline without crashing.
- [ ] **FastAPI Server mode**: Start `uvicorn main:app --app-dir backend --host 0.0.0.0 --port 8000`, switch to **FastAPI Server**, tap **Test Server**, and run Scenarios 01, 02, and 04.
- [ ] **Hindi TTS missing**: Disable or uninstall Hindi TTS voice data on the test device, trigger a Hindi alert, and verify the app falls back to `Locale.US` without crashing.
- [ ] **Emergency overlay trigger**: In **Guard**, enable both simulation switches (or run Demo Scenario 03) with `COLLECT_REQUEST` and `refund@okaxis`, confirm `EmergencyRiskOverlay` opens, test **Speak Again**, **Block & Report**, and **Dismiss**.

## Known Limitations and Future Work

The limitations below reflect the current implementation in code:

- **100% synthetic training corpus & provisional fallback weights**: `ml/data/smishing_dataset.csv` contains `800` synthetic English/Hindi/Hinglish messages (`real = 0`), and the currently bundled `smishing_model.json` was generated with the `pure-python fallback` (`provisional = true`) due to offline container restrictions. Rerun `ml/train_smishing.py` with `scikit-learn` locally/on Colab and re-validate on real consented Indian SMS traffic before production use.
- **Heuristic context-risk scoring**: `SecurityParsers.computeContextRisk` uses fixed additive weights (`+45` call, `+50` remote app, `+35` collect request, `+40` scam VPA) rather than a trained behavioral classifier.
- **Voice Assistant requires network**: While screenshot OCR and SMS scam classification work fully offline via ML Kit and `SmishingClassifier`, the open-ended Voice Shield Q&A dialog still requires internet connectivity for Gemini AI.
- **PaddleOCR runs on the companion server**: Because PaddleOCR requires Python native runtimes, Android uses bundled **ML Kit Text Recognition** locally and connects to **PaddleOCR** when **FastAPI Server** mode is active.
- **No automatic system-wide overlay over UPI apps**: `EmergencyRiskOverlay` is an in-app Compose `Dialog` shown only when a risk check is run inside VeriPay-AI. It does not draw over external apps like GPay, PhonePe, or Paytm.
- **Remote-access check detects installation, not active sessions**: `DeviceContextHelper` checks whether AnyDesk, TeamViewer, QuickSupport, or RustDesk are *installed* via `PackageManager`, not whether screen sharing is actively running.
- **VoIP call detection false positives**: Checking `AudioManager.MODE_IN_COMMUNICATION` can flag non-scam voice apps, conferencing tools, or games that hold communication audio mode.
- **Permissive notification matching**: `BankNotificationListener` relies on package-name substring hints and keywords (`credited`, `received`, `paid you`, currency symbols). If a matched credit notification lacks a 12-digit UTR, it synthesizes a `LIVE<8 digits>` placeholder, sets `payerName` to `"UPI Customer"`, and logs a fixed `45L` ms latency.
- **Pre-seeded demo records on first launch**: `VeriPayRepository.seedDemoDataIfEmpty()` inserts 5 sample `bank_alerts` (including UTR `412345678901` for ₹500), 10 sample `scam_vpas`, and 1 initial `risk_events` entry whenever those tables are empty.
- **Release App Check site key**: Release builds require defining a `recaptcha_site_key` string resource; it is not yet bundled in `strings.xml`.

### Planned Future Work

- Rerun `ml/train_smishing.py` with `scikit-learn` on a laptop or Google Colab and expand training data with real, consented Indian SMS samples (including regional scripts beyond Hindi/English/Hinglish).
- Measure the Gemini baseline via `ml/evaluate_gemini.py` with a configured `GEMINI_API_KEY` on the locked `test.csv` split.
- Add a UI setting for toggling auto-speak and clearing pre-seeded demo data for production use.
- Expand automated Compose UI and ViewModel test coverage across all screens and Room DAOs.
- Add authenticated synchronization of community-reported scam VPAs between Android clients and the FastAPI backend.
