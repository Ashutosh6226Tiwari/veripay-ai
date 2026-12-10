#!/usr/bin/env python3
"""
Generate a realistic, challenging ~800-message synthetic Indian smishing dataset
with easy/hard difficulty stratification, English/Hindi(Devanagari)/Hinglish coverage,
exact & near-duplicate cleaning, group-aware stratified 70/15/15 splits, and an
auto-generated DATASET.md datasheet.

ALL generated rows are honestly labeled source="synthetic" and use placeholders only
(no real person names, phone numbers, or account numbers).
"""

from __future__ import annotations

import csv
import hashlib
import random
import re
from collections import Counter, defaultdict
from pathlib import Path
from typing import Dict, List, Tuple

SEED = 42
DATA_DIR = Path(__file__).resolve().parent
RAW_CSV_PATH = DATA_DIR / "smishing_dataset.csv"
TRAIN_CSV_PATH = DATA_DIR / "train.csv"
VAL_CSV_PATH = DATA_DIR / "val.csv"
TEST_CSV_PATH = DATA_DIR / "test.csv"
DATASHEET_PATH = DATA_DIR / "DATASET.md"

FIELDNAMES = [
    "id",
    "text",
    "sender",
    "label",
    "language",
    "source",
    "scam_type",
    "difficulty",
]

URL_NORM_RE = re.compile(
    r"(?:https?://\S+|www\.\S+|\b(?:bit\.ly|tinyurl\.com|b1t\.ly|rb\.gy|cutt\.ly|t\.co|amzn\.to|fkrt\.it|jio\.com|sbi\.co\.in|hdfcbank\.com|icicibank\.com|paytm\.com|upi-help\.example|kyc-update\.example|claim-now\.example|verify-id\.example|secure-pay\.example|refund-desk\.example|npci-check\.example|fastag-pay\.example)/\S+)",
    re.IGNORECASE,
)
DIGIT_NORM_RE = re.compile(r"\d+")
NON_WORD_NORM_RE = re.compile(r"[^\w\u0900-\u097f<> ]+")
WS_RE = re.compile(r"\s+")

# Placeholder-only pools (no real personal names, phones, or account numbers)
BANKS = ["SBI", "HDFC Bank", "ICICI Bank", "Axis Bank", "PNB", "Kotak Bank", "Bank of Baroda", "Canara Bank"]
BANK_LOOKALIKES = ["SBl", "HDFC-KYC", "lCICI", "AXlS-UPI", "Paytm-Help", "SB1-YONO", "GPay-Desk", "PhonePe-Care"]
GENUINE_BANK_SENDERS = [
    "VM-SBIUPI", "AD-HDFCBK", "JD-ICICIB", "VK-AXISBK", "AX-PNBSMS",
    "VM-KOTAKB", "AD-BOBTXN", "JK-CANBNK", "CP-PAYTMB", "TX-GPAYIN",
]
GENUINE_NONBANK_SENDERS = [
    "DM-AIRTEL", "BW-JIOMSG", "AD-VICARE", "TD-AMZNIN", "JD-FLPKRT",
    "CP-BLUDRT", "VK-DELHVR", "AX-BSESDL", "TX-TATAPL", "VM-INDGAS",
    "AD-IRCTCR", "DM-ZOMATO", "VM-SWIGGY", "JD-MYNTRA", "AX-UIDAIA",
]
SCAM_MOBILE_SENDERS = [
    "+919000010001", "+919000010002", "+919000010003", "+919000010004",
    "+919000010005", "+919000010006", "9000020001", "9000020002",
    "9000020003", "9000020004", "9999900011", "9999900022",
]
SCAM_ODD_SENDERS = [
    "SBI-KYC", "BANKALERT", "UPI-REFUND", "KYC-DESK", "PRIZEWIN",
    "HDFC-UPD", "PAYTM-CARE", "ELEC-BILL", "NPCI-HELP", "FASTAG-UPD",
]
SCAM_DLT_LOOKING_SENDERS = [
    "VM-KYCUPD", "AD-SBIALR", "JK-RFDUPI", "TX-WINPRZ",
    "CP-PNBKYC", "DM-ELCBIL", "AX-UPICLR", "VK-BNKVER",
]
SHORT_SCAM_DOMAINS = [
    "bit.ly", "tinyurl.com", "b1t.ly", "rb.gy", "cutt.ly",
    "kyc-update.example", "verify-id.example", "refund-desk.example",
]
OFFICIAL_DOMAINS = [
    "sbi.co.in", "hdfcbank.com", "icicibank.com", "jio.com", "amzn.to", "fkrt.it",
]
MERCHANTS = ["Kirana Store", "City Medical", "Metro Mart", "Stationery Shop", "Local Bakery", "Fuel Point"]
CITIES = ["Lucknow", "Kanpur", "Jaipur", "Indore", "Nagpur", "Patna", "Surat", "Pune"]


def normalize_for_dedup(text: str) -> str:
    s = text.strip().lower()
    s = URL_NORM_RE.sub(" <url> ", s)
    s = DIGIT_NORM_RE.sub(" <num> ", s)
    s = NON_WORD_NORM_RE.sub(" ", s)
    s = WS_RE.sub(" ", s).strip()
    return s


def compute_skeleton_group(text: str, label: int, difficulty: str) -> str:
    """Group near-duplicate template variants into the same split to prevent leakage."""
    norm = normalize_for_dedup(text)
    tokens = [t for t in norm.split() if t not in {"<num>", "<url>", "the", "your", "to", "a", "in", "for", "of", "on", "is", "has", "been", "rs", "inr"}]
    # Use a compact normalized signature (first 6 + last 2 content tokens) so minor suffix variations share a group
    sig_tokens = tokens[:6] + (tokens[-2:] if len(tokens) > 8 else [])
    sig = f"{label}|{difficulty}|" + " ".join(sig_tokens)
    return hashlib.md5(sig.encode("utf-8")).hexdigest()[:12]


def _pick_unique_rows(
    candidates: List[Dict[str, object]],
    target_count: int,
    rng: random.Random,
) -> List[Dict[str, object]]:
    rng.shuffle(candidates)
    picked: List[Dict[str, object]] = []
    seen_norm = set()
    for row in candidates:
        norm = normalize_for_dedup(str(row["text"]))
        if norm in seen_norm:
            continue
        seen_norm.add(norm)
        picked.append(row)
        if len(picked) >= target_count:
            break
    return picked


def build_easy_scams(rng: random.Random) -> List[Dict[str, object]]:
    """200 easy scams: obvious KYC expiry, prize/lottery, bit.ly links, urgent threats, OTP theft."""
    rows: List[Dict[str, object]] = []

    def add(text: str, scam_type: str, lang: str, sender: str | None = None):
        if sender is None:
            sender = rng.choice(SCAM_MOBILE_SENDERS + SCAM_ODD_SENDERS)
        rows.append({
            "text": text,
            "sender": sender,
            "label": 1,
            "language": lang,
            "source": "synthetic",
            "scam_type": scam_type,
            "difficulty": "easy",
        })

    # --- English easy scams (100+ distinct templates/compositions) ---
    en_kyc_openers = [
        "URGENT: Your {bank} YONO KYC has expired today.",
        "Alert! {bank} account XX1234 KYC is suspended immediately.",
        "Final notice from {bank}: PAN and Aadhaar KYC pending.",
        "Dear customer, your {bank} netbanking will be blocked in 2 hours.",
        "WARNING: {bank} wallet KYC deactivated due to incomplete PAN.",
        "Immediate action required! Your {bank} savings account is on hold.",
        "{bank} Security Notice: KYC deadline missed today.",
        "Attention {bank} user! Your ATM card and UPI will stop tonight.",
        "Last chance to save your {bank} account from permanent freeze.",
        "Important alert: {bank} digital KYC failed verification.",
        "Your {bank} mobile banking login has been restricted today.",
        "Notice: {bank} customer profile requires instant re-KYC now.",
    ]
    en_kyc_ctas = [
        "Click {dom}/kyc-verify now to update PAN.",
        "Tap {dom}/update-yono immediately to avoid account lock.",
        "Open {dom}/rekyc-now and enter OTP to reactivate.",
        "Submit Aadhaar and UPI PIN at {dom}/bank-kyc right away.",
        "Complete verification within 30 minutes at {dom}/kyc-fix.",
        "Visit {dom}/pan-link now or Rs 5000 penalty applies.",
        "Update details urgently on {dom}/unblock-acc today.",
    ]
    for opener in en_kyc_openers:
        for cta in en_kyc_ctas:
            bank = rng.choice(BANKS)
            dom = rng.choice(SHORT_SCAM_DOMAINS[:5])
            add(f"{opener.format(bank=bank)} {cta.format(dom=dom)}", "fake_kyc", "en")

    en_prize_templates = [
        "CONGRATULATIONS! You won Rs 2500000 in KBC Lucky Draw. Claim prize at {dom}/win-cash now.",
        "JACKPOT WINNER! Your mobile number won Rs 500000 lottery reward. Click {dom}/claim-prize immediately.",
        "You are selected for Rs 100000 Diwali Bumper Cashback! Tap {dom}/lucky-claim and pay Rs 499 fee.",
        "Free iPhone 16 Pro and Rs 75000 cash waiting for your number! Collect at {dom}/gift-box today.",
        "HURRY! Mega spin wheel prize Rs 150000 expires in 15 mins. Claim at {dom}/mega-win now.",
        "Special bumper lottery alert: Ticket #9981 won Rs 800000. Verify UPI at {dom}/lottery-pay.",
        "Congratulations! Your UPI ID won Rs 49999 scratch card reward. Open {dom}/scratch-now to claim.",
        "Winner notification! Rs 1200000 jackpot credited pending fee. Click {dom}/release-prize urgently.",
        "Amazon Festive Lucky Winner! Claim Rs 50000 voucher before midnight at {dom}/fest-win.",
        "Jio Anniversary Lucky Draw: You won Rs 350000 cash! Register bank details at {dom}/jio-prize.",
        "Paytm Golden Scratch Reward Rs 25000 unlocked! Tap {dom}/paytm-bonus and enter UPI PIN.",
        "PhonePe Super Cashback Rs 9999 ready to claim! Click {dom}/cashback-now before link expires.",
        "Government digital reward Rs 15000 approved for your number! Claim instantly at {dom}/gov-bonus.",
        "Flipkart Big Billion Lucky Winner! Claim Rs 45000 gift card at {dom}/fk-winner now.",
        "State Bumper Lottery draw winner: Rs 600000 awaiting transfer. Contact 9000033445 or click {dom}/draw.",
        "VIP Reward Alert: Rs 19999 cashback expires in 10 minutes! Tap {dom}/vip-claim right now.",
    ]
    for tpl in en_prize_templates:
        add(tpl.format(dom=rng.choice(SHORT_SCAM_DOMAINS[:5])), "prize_lottery", "en")

    en_otp_short_templates = [
        "Your electricity connection will be disconnected tonight at 9:30 PM due to unpaid bill. Call officer 9000044556 immediately.",
        "Power cut warning! Electricity meter will be cut within 1 hour. Pay Rs 12 via {dom}/elec-pay now.",
        "Share your 6 digit OTP right now to stop unauthorized Rs 49999 debit from {bank} account.",
        "Urgent: Someone tried Rs 35000 transfer. Click {dom}/cancel-txn and enter UPI PIN to cancel.",
        "Income Tax refund of Rs 18450 approved! Click {dom}/it-refund and enter debit card CVV to receive.",
        "Your SIM card will be deactivated in 2 hours for missing eKYC. Call 9000055667 or open {dom}/sim-kyc.",
        "FASTag blacklisted! Recharge immediately at {dom}/fastag-fix or double toll penalty starts tonight.",
        "Courier parcel held at customs due to incomplete address. Pay Rs 25 fee at {dom}/parcel-fee urgently.",
        "Download AnyDesk app and share 9-digit code with support 9000066778 to receive Rs 4999 refund.",
        "Your credit card reward points worth Rs 9850 expire tonight! Redeem cash at {dom}/cc-points now.",
        "Gas pipeline connection will be disconnected at 10 PM today. Call billing desk 9000077889 immediately.",
        "Traffic challan unpaid alert! Vehicle will be seized unless paid today at {dom}/echallan-pay.",
        "PM Kisan Rs 6000 installment blocked! Enter Aadhaar OTP at {dom}/kisan-claim immediately.",
        "Urgent UPI Collect request of Rs 4999 sent to refund your failed order. Enter UPI PIN to receive money.",
        "Bank alert: Your ATM card is blocked. Send card number and OTP to 9000088990 to unblock instantly.",
        "Install QuickSupport from {dom}/support-apk to reverse wrongful Rs 15000 debit immediately.",
        "Loan approved Rs 500000 with zero CIBIL check! Pay Rs 999 processing fee at {dom}/instant-loan.",
        "Free 5G recharge for 1 year! Click {dom}/free-5g and verify with bank OTP now.",
    ]
    for i, tpl in enumerate(en_otp_short_templates):
        stype = "otp_phishing" if ("OTP" in tpl or "PIN" in tpl or "CVV" in tpl) else (
            "refund_collect" if "refund" in tpl.lower() else "short_link"
        )
        add(tpl.format(bank=rng.choice(BANKS), dom=rng.choice(SHORT_SCAM_DOMAINS[:5])), stype, "en")

    # --- Hinglish easy scams ---
    hinglish_easy = [
        ("URGENT: Aapka SBI KYC aaj expire ho gaya hai. 2 ghante mein account block hoga, turant {dom}/sbi-kyc par update karein.", "fake_kyc"),
        ("Aapka HDFC bank khata band hone wala hai! PAN update karne ke liye abhi {dom}/hdfc-pan par click karein.", "fake_kyc"),
        ("Badhai ho! Aapne KBC lottery mein Rs 25 lakh jeeta hai. Inaam lene ke liye {dom}/kbc-win par form bharein.", "prize_lottery"),
        ("Aaj raat 9:30 baje aapki bijli kat jayegi kyunki bill jama nahi hua. Turant officer 9000011223 ko call karein.", "other"),
        ("Aapka Rs 4999 ka UPI refund ready hai! Paisa paane ke liye collect request accept karein aur UPI PIN dalein.", "refund_collect"),
        ("Paytm cashback Rs 5000 jeeta hai aapne! Claim karne ke liye {dom}/paytm-win kholein aur OTP batayein.", "prize_lottery"),
        ("Aapka ICICI ATM card aaj raat block ho jayega. Chalu rakhne ke liye abhi {dom}/icici-card par click karein.", "bank_impersonation"),
        ("Turant dhyan dein: Aapke khaate se Rs 30000 katne wale hain. Rokne ke liye OTP bhejein ya {dom}/stop-pay kholein.", "otp_phishing"),
        ("Aapka Jio SIM 2 ghante mein band ho jayega! Turant eKYC karne ke liye {dom}/jio-ekyc link par click karein.", "short_link"),
        ("Free Rs 10000 Diwali gift voucher mila hai! Abhi {dom}/gift-claim par jaakar bank details bharein.", "prize_lottery"),
        ("Aapka FASTag blacklist ho gaya hai. Penalty se bachne ke liye abhi {dom}/fastag-kyc par update karein.", "short_link"),
        ("Sarkari yojana ke tahat Rs 12000 mil rahe hain! Turant {dom}/yojana-cash par Aadhaar aur OTP dalein.", "otp_phishing"),
        ("Aapka PNB netbanking lock kar diya gaya hai. Unblock karne ke liye turant {dom}/pnb-open par click karein.", "bank_impersonation"),
        ("Galti se Rs 25000 aapke UPI par bhej diye hain. Wapas karne ke liye AnyDesk install karein aur 9000022334 par call karein.", "refund_collect"),
        ("Aapka Axis credit card points Rs 8500 aaj khatam ho jayenge! Cash lene ke liye {dom}/axis-pts kholein.", "short_link"),
        ("Traffic challan nahi bhara to gaadi zabt hogi! Abhi {dom}/challan-now par Rs 500 jama karein.", "short_link"),
        ("Aapke Gas connection ka bill baaki hai, aaj shaam line kat jayegi. Turant 9000033445 par sampark karein.", "other"),
        ("PhonePe scratch card Rs 9999 jeeta! Paisa account mein lene ke liye collect request par UPI PIN enter karein.", "refund_collect"),
        ("Aapka Kotak bank KYC pending hai. Turant {dom}/kotak-kyc par click karein warna account freeze ho jayega.", "fake_kyc"),
        ("Bumper lucky draw mein aapka number chuna gaya hai! Rs 10 lakh lene ke liye {dom}/bumper-win par click karein.", "prize_lottery"),
        ("Aapka courier Customs mein fasa hai. Rs 49 charge bharne ke liye abhi {dom}/post-fee par click karein.", "short_link"),
        ("SBI YONO user alert: Aapka account aaj band hoga, turant PAN card verify karein {dom}/yono-pan par.", "fake_kyc"),
        ("Bank manager bol raha hun, aapka OTP jaldi bhejein warna Rs 40000 ka fraud transaction ho jayega.", "otp_phishing"),
        ("Instant loan Rs 3 lakh bina kagaz ke! Turant {dom}/easy-loan par Rs 499 fee jama karein.", "short_link"),
        ("Aapka Google Pay reward Rs 4500 expire hone wala hai. Abhi {dom}/gpay-rew par click karke PIN dalein.", "otp_phishing"),
        ("Income tax refund Rs 14200 pending hai! Account mein paane ke liye {dom}/tax-ref par debit card details dalein.", "short_link"),
        ("Aapka Aadhaar PAN link fail ho gaya hai, bank account seal hoga. Abhi {dom}/pan-fix par update karein.", "fake_kyc"),
        ("Aapka electricity bill update nahi hua hai, 1 ghante mein bijli kategi. Call 9000044556 ya {dom}/bijli-pay kholein.", "short_link"),
        ("Dhyan dein! Aapka UPI ID block hone wala hai, turant {dom}/upi-active par click karke verify karein.", "bank_impersonation"),
        ("Aapne Rs 50000 Amazon Spin Win jeeta hai! Claim karne ke liye {dom}/amzn-spin par UPI PIN dalein.", "prize_lottery"),
        ("Aapka debit card CVV verify karna zaroori hai warna card band hoga. Abhi {dom}/cvv-check kholein.", "otp_phishing"),
        ("Customer care refund Rs 3500 bhej raha hai, aap bas UPI request accept karke apna 4-digit PIN daal dein.", "refund_collect"),
    ]
    for tpl, stype in hinglish_easy:
        add(tpl.format(dom=rng.choice(SHORT_SCAM_DOMAINS[:5])), stype, "hinglish")

    # --- Hindi Devanagari easy scams ---
    hindi_easy = [
        ("चेतावनी! आपका एसबीआई केवाईसी आज समाप्त हो गया है। 2 घंटे में खाता बंद हो जाएगा, तुरंत {dom}/sbi-kyc पर अपडेट करें।", "fake_kyc"),
        ("बधाई हो! आपके नंबर ने केबीसी लॉटरी में 25 लाख रुपये जीते हैं। इनाम पाने के लिए अभी {dom}/kbc-win पर क्लिक करें।", "prize_lottery"),
        ("जरूरी सूचना: आज रात 9:30 बजे आपकी बिजली काट दी जाएगी। बिल अपडेट करने के लिए तुरंत 9000011223 पर कॉल करें।", "other"),
        ("आपका एचडीएफसी बैंक खाता पैन अपडेट न होने से बंद होने वाला है। तुरंत {dom}/hdfc-pan लिंक खोलें।", "fake_kyc"),
        ("आपका 4999 रुपये का यूपीआई रिफंड तैयार है। पैसे लेने के लिए कलेक्ट रिक्वेस्ट स्वीकार करें और यूपीआई पिन डालें।", "refund_collect"),
        ("तुरंत ध्यान दें! आपके खाते से 35000 रुपये कटने वाले हैं। रोकने के लिए अभी ओटीपी बताएं या {dom}/stop-txn खोलें।", "otp_phishing"),
        ("आपका जियो सिम 2 घंटे में बंद हो जाएगा। ई-केवाईसी पूरा करने के लिए तुरंत {dom}/sim-kyc पर क्लिक करें।", "short_link"),
        ("बंपर इनाम! आपको 50000 रुपये का दिवाली कैशबैक मिला है। पाने के लिए {dom}/cash-win पर बैंक विवरण भरें।", "prize_lottery"),
        ("आपका एटीएम कार्ड आज रात ब्लॉक कर दिया जाएगा। चालू रखने के लिए तुरंत {dom}/atm-open पर पिन अपडेट करें।", "otp_phishing"),
        ("इनकम टैक्स रिफंड 18500 रुपये मंजूर हुआ है। खाते में पाने के लिए {dom}/it-ref पर कार्ड नंबर और सीवीवी डालें।", "short_link"),
        ("आपका फास्टैग ब्लैकलिस्ट हो गया है। दोगुने जुर्माने से बचने के लिए अभी {dom}/fastag-pay पर रिचार्ज करें।", "short_link"),
        ("सरकारी योजना के तहत 15000 रुपये सीधे खाते में पाने के लिए अभी {dom}/gov-cash पर आधार ओटीपी डालें।", "otp_phishing"),
        ("आपका आईसीआईसीआई बैंक केवाईसी अधूरा है। खाता फ्रीज होने से बचाने के लिए {dom}/icici-kyc पर तुरंत क्लिक करें।", "fake_kyc"),
        ("फोनपे स्क्रैच कार्ड में आपने 9999 रुपये जीते हैं। राशि लेने के लिए यूपीआई पिन दर्ज करें।", "prize_lottery"),
        ("आपका पार्सल कस्टम में अटका है। डिलीवरी के लिए 49 रुपये शुल्क अभी {dom}/parcel-pay पर जमा करें।", "short_link"),
        ("तुरंत एनीडेस्क ऐप डाउनलोड करें और 9000055667 पर कोड बताएं ताकि आपका 5000 रुपये का रिफंड मिल सके।", "refund_collect"),
        ("आपका पीएनबी योनो खाता लॉक हो गया है। अनलॉक करने के लिए अभी {dom}/pnb-fix लिंक पर क्लिक करें।", "bank_impersonation"),
        ("आपके क्रेडिट कार्ड के 8500 रुपये के रिवॉर्ड पॉइंट आज खत्म हो जाएंगे। कैश लेने के लिए {dom}/cc-cash खोलें।", "short_link"),
        ("बिना किसी जांच के 5 लाख का तुरंत लोन पाएं। प्रोसेसिंग फीस 499 रुपये अभी {dom}/loan-now पर भरें।", "short_link"),
        ("ट्रैफिक चालान बकाया है, गाड़ी जब्त हो सकती है। तुरंत {dom}/challan-pay पर भुगतान करें।", "short_link"),
        ("आपका गैस कनेक्शन आज शाम काट दिया जाएगा। बिल जमा करने के लिए तुरंत 9000066778 पर संपर्क करें।", "other"),
        ("आपका पेटीएम केवाईसी रद्द हो गया है। वॉलेट चालू रखने के लिए अभी {dom}/paytm-kyc पर ओटीपी डालें।", "fake_kyc"),
        ("पीएम किसान के 6000 रुपये खाते में अटक गए हैं। तुरंत {dom}/kisan-kyc खोलकर आधार और पिन सत्यापित करें।", "otp_phishing"),
        ("बैंक अलर्ट: आपका यूपीआई खाता आज बंद होगा। तुरंत {dom}/upi-verify पर जाकर सत्यापन करें।", "bank_impersonation"),
        ("लकी ड्रॉ विजेता! आपको मुफ्त स्मार्टफोन और 75000 रुपये मिले हैं। क्लेम करने के लिए {dom}/lucky-gift खोलें।", "prize_lottery"),
        ("गलती से आपके नंबर पर 12000 रुपये भेज दिए गए हैं। वापस करने के लिए कलेक्ट रिक्वेस्ट पर पिन डालें।", "refund_collect"),
        ("आपका एक्सिस बैंक खाता सस्पेंड होने वाला है। पैन कार्ड अपडेट करने के लिए तुरंत {dom}/axis-pan पर क्लिक करें।", "fake_kyc"),
        ("मुफ्त 1 साल का 5जी रिचार्ज पाने के लिए अभी {dom}/free-5g पर क्लिक करें और ओटीपी दर्ज करें।", "short_link"),
        ("आपका केनरा बैंक डेबिट कार्ड बंद हो रहा है। तुरंत चालू करने के लिए 9000077889 पर कॉल करके सीवीवी बताएं।", "otp_phishing"),
        ("आपका कोटक बैंक प्रोफाइल अमान्य है। 1 घंटे में खाता फ्रीज होगा, अभी {dom}/kotak-fix पर क्लिक करें।", "fake_kyc"),
        ("तुरंत अलर्ट! आपका पीएनबी डेबिट कार्ड लॉक हो गया है, {dom}/pnb-card पर पिन डालकर अनलॉक करें।", "bank_impersonation"),
        ("बंपर ऑफर: 25000 रुपये का सरकारी इनाम जीतने के लिए अभी {dom}/sarkar-win पर रजिस्टर करें।", "prize_lottery"),
        ("आपका व्हाट्सएप खाता 2 घंटे में बंद होगा, वेरीफाई करने के लिए 6 अंकों का कोड 9000088112 पर भेजें।", "otp_phishing"),
        ("आपका ऑनलाइन ऑर्डर रिफंड 2500 रुपये तैयार है, अभी {dom}/order-ref खोलकर यूपीआई पिन डालें।", "refund_collect"),
        ("तुरंत चेतावनी: आपका बिजली मीटर सील होने वाला है, 10 रुपये फीस {dom}/meter-pay पर भरें।", "other"),
        ("आपका एयरटेल नंबर आज बंद हो जाएगा, तुरंत {dom}/airtel-kyc पर आधार नंबर और ओटीपी भरें।", "fake_kyc"),
        ("मुफ्त लैपटॉप योजना में आपका नाम चुना गया है! क्लेम के लिए {dom}/free-lap पर 299 रुपये भरें।", "prize_lottery"),
        ("आपका बैंक ऑफ बड़ौदा खाता रोक दिया गया है, चालू करने हेतु {dom}/bob-unblock पर लॉगिन करें।", "bank_impersonation"),
        ("सावधान! आपके कार्ड से 45000 रुपये की खरीदारी हुई है, रद्द करने के लिए तुरंत 9000099221 पर ओटीपी बताएं।", "otp_phishing"),
        ("गैस सब्सिडी 3000 रुपये लेने के लिए अभी {dom}/lpg-bonus पर बैंक खाता और पिन दर्ज करें।", "short_link"),
    ]
    for tpl, stype in hindi_easy:
        add(tpl.format(dom=rng.choice(SHORT_SCAM_DOMAINS[:5])), stype, "hi")

    hinglish_easy_extra = [
        ("URGENT: Aapka Canara Bank debit card aaj block ho jayega, abhi {dom}/canara-open par PIN update karein.", "bank_impersonation"),
        ("Free laptop sarkari yojana mein aap select hue hain! {dom}/free-laptop par Rs 299 registration fee bharein.", "prize_lottery"),
        ("Aapka WhatsApp number 1 ghante mein band hoga, chalu rakhne ke liye 6 digit code 9000088112 par bhejein.", "otp_phishing"),
        ("Airtel SIM alert: KYC fail hone se number aaj band hoga, turant {dom}/airtel-fix par Aadhaar dalein.", "fake_kyc"),
        ("Aapke credit card se Rs 45000 ka transaction hua hai, cancel karne ke liye abhi 9000099221 par OTP batayein.", "otp_phishing"),
        ("Bank of Baroda khata freeze hone wala hai! Turant {dom}/bob-kyc kholein aur netbanking password dalein.", "bank_impersonation"),
        ("Aapka LPG subsidy bonus Rs 3000 pending hai! Abhi {dom}/lpg-win par bank aur PIN details bharein.", "short_link"),
        ("Bumper reward alert: Rs 20000 cashback jeetne ke liye {dom}/win-20k par turant claim karein.", "prize_lottery"),
        ("Bijli meter seal warning! Aaj shaam connection katega, abhi Rs 15 fee {dom}/meter-fix par jama karein.", "other"),
        ("Online order return Rs 2500 UPI refund ready hai! Paisa lene ke liye {dom}/ref-now par UPI PIN dalein.", "refund_collect"),
    ]
    for tpl, stype in hinglish_easy_extra:
        add(tpl.format(dom=rng.choice(SHORT_SCAM_DOMAINS[:5])), stype, "hinglish")

    return _pick_unique_rows(rows, 200, rng)


def build_hard_scams(rng: random.Random) -> List[Dict[str, object]]:
    """
    200 hard scams: polite wording without links, DLT-looking headers on some scams,
    subtle bank lookalikes (SBl, HDFC-KYC, b1t.ly), UPI Collect refund lures,
    and subtle Hinglish/Hindi phrasing.
    """
    rows: List[Dict[str, object]] = []

    def add(text: str, scam_type: str, lang: str, dlt_looking: bool = False):
        if dlt_looking:
            sender = rng.choice(SCAM_DLT_LOOKING_SENDERS)
        else:
            sender = rng.choice(SCAM_MOBILE_SENDERS + SCAM_ODD_SENDERS + SCAM_DLT_LOOKING_SENDERS[:3])
        rows.append({
            "text": text,
            "sender": sender,
            "label": 1,
            "language": lang,
            "source": "synthetic",
            "scam_type": scam_type,
            "difficulty": "hard",
        })

    # --- English hard scams (polite, no link, lookalike, or DLT-looking header) ---
    en_hard_items = [
        ("Dear Customer, your {look} account periodic re-verification is due. Please reply with your registered date of birth and last 4 card digits to avoid service interruption.", "bank_impersonation", True),
        ("Hello from {bank} Customer Care. We noticed a duplicate EMI charge of Rs 3450 on your account. Kindly approve the UPI reversal request sent to your phone to receive the refund.", "refund_collect", True),
        ("Greetings! As a valued {bank} account holder, your pending refund of Rs 1890 has been initiated. Open your UPI app and authorize the incoming collect prompt with your PIN.", "refund_collect", False),
        ("Dear {look} user, a complimentary upgrade to Platinum Debit Card is available. To confirm delivery, please share the 6-digit verification code sent to your mobile.", "otp_phishing", True),
        ("Hello, I accidentally transferred Rs 2500 to your UPI ID while paying Kirana Store. I have raised a return request on PhonePe, kindly approve it with your PIN so I can recover my money.", "refund_collect", False),
        ("{bank} Support Desk: Your recent NEFT reversal of Rs 4200 is queued. Please install our official remote assistance tool and call our desk at 9000012345 to complete credit.", "refund_collect", True),
        ("Dear Valued Member, your {look} KYC record shows an address mismatch. Kindly update your profile through our partner portal {dom}/profile-sync at your earliest convenience.", "fake_kyc", True),
        ("Namaste from Merchant Onboarding Team. Your shop QR settlement of Rs 1250 is on hold pending verification. Please approve the Rs 1 test collect request in GPay to release full settlement.", "refund_collect", False),
        ("Dear Customer, thank you for banking with {look}. To continue receiving SMS alerts without interruption, confirm your identity using the one-time code shared on call with our executive.", "otp_phishing", True),
        ("Notice from {bank} Card Services: An annual fee of Rs 1999 is scheduled for tomorrow. To waive this charge politely reply WAIVE and read out the verification code when our agent calls.", "otp_phishing", True),
        ("Hello! Your online order refund of Rs 1499 from City Medical could not be credited automatically. We sent a UPI receive prompt; kindly enter your UPI PIN to accept the refund amount.", "refund_collect", False),
        ("Dear {bank} customer, your Aadhaar seeding status requires re-confirmation for subsidy credit. Please call our helpdesk representative on 9000023456 with your ATM expiry date.", "fake_kyc", False),
        ("Hi, this is regarding your listed item on the local marketplace. I am sending Rs 8000 via Army canteen QR code; please scan the QR and enter your PIN to receive payment directly.", "refund_collect", False),
        ("{look} Compliance Team: Routine account review found missing nominee PAN details. Update securely via {dom}/nominee-update to keep outbound UPI transfers active.", "fake_kyc", True),
        ("Dear User, your telecom SIM upgrade to 5G is ready. Simply forward the 6-digit porting code sent to your SMS inbox to our verification desk 9000034567 to activate high-speed data.", "otp_phishing", False),
        ("Warm greetings from {bank} Wealth Desk. You qualify for a pre-approved zero-interest credit limit increase. Share the confirmation OTP with your relationship manager to activate.", "otp_phishing", True),
        ("Dear Senior Citizen Member, your pension life certificate verification is incomplete. Our field officer can assist remotely via screen-share app; please call 9000045678.", "bank_impersonation", False),
        ("Hello from Electricity Billing Helpdesk. Your previous online payment of Rs 1840 was not reconciled in our records. Kindly send a screenshot and approve our Rs 10 verification request.", "other", True),
        ("Dear Customer, {look} detected a small international test charge on your card. If not done by you, please share the cancellation OTP we just triggered so we can reverse it.", "otp_phishing", True),
        ("Hi, your courier from Metro Mart needs a minor address confirmation before dispatch. Please confirm your delivery slot and pay the refundable Rs 5 verification charge at {dom}/slot-confirm.", "short_link", True),
        ("Dear Account Holder, your {bank} fixed deposit maturity instructions are pending. Please provide your netbanking user ID and verification code to our branch desk on 9000056789.", "bank_impersonation", False),
        ("Congratulations on completing 50 UPI transactions this month! A merchant loyalty bonus of Rs 750 is awaiting confirmation; accept the PhonePe collect prompt to credit your account.", "refund_collect", True),
        ("Dear Customer, your health insurance cashless card renewal requires quick verification. Please share the Aadhaar OTP received on your phone with our renewal advisor.", "otp_phishing", False),
        ("Hello from {look} Grievance Cell. Your failed UPI transaction of Rs 2200 is eligible for instant settlement. Open your payment app and approve the incoming payout request.", "refund_collect", True),
        ("Dear Patron, your gas subsidy bank mapping appears inactive. Please update your bank account and debit card details on {dom}/subsidy-sync to resume monthly credits.", "short_link", False),
        ("Hi, I am calling from your bank branch regarding cheque clearing. Since the server is slow, please forward the security SMS code you just received to confirm clearance.", "otp_phishing", False),
        ("Dear {bank} user, your FASTag wallet KYC needs a quick one-time refresh as per new highway norms. Please verify your vehicle RC at {dom}/nhai-kyc without visiting any office.", "fake_kyc", True),
        ("Hello, your hotel booking refund of Rs 3100 is ready for instant UPI payout. Kindly scan the refund QR code sent on WhatsApp and enter your 4-digit PIN.", "refund_collect", False),
        ("Dear Customer, {look} has enabled enhanced fraud protection on your account. Please confirm your current UPI PIN on our automated IVR 9000067890 to finalize enrollment.", "bank_impersonation", True),
        ("Greetings from Tax Refund Facilitation Desk. Your assessment year excess tax credit of Rs 6420 is ready. Confirm your bank IFSC and ATM PIN at {dom}/it-credit.", "short_link", True),
        ("Dear Merchant, your soundbox monthly rent waiver has been approved. Please accept the Rs 2 verification collect request in Paytm to activate the free plan.", "refund_collect", True),
        ("Hello! Your mobile postpaid bill was charged twice this cycle. Our billing advisor will credit Rs 899 immediately once you share the 6-digit approval code.", "otp_phishing", False),
        ("Dear {look} Customer, your dormant account reactivation request is half complete. Kindly visit {dom}/reactivate-acc and log in with your customer ID and password.", "bank_impersonation", True),
        ("Hi, this is the delivery partner for your ordered medicine. Cash on delivery is disabled today; please open {dom}/cod-switch and pay Rs 10 to unlock delivery.", "short_link", False),
        ("Dear Customer, your credit score update requires manual consent. Please share the verification code from your SMS inbox so our advisor can remove the late payment mark.", "otp_phishing", False),
        ("Hello from {bank} UPI Helpdesk. To raise your daily UPI limit from Rs 25000 to Rs 100000, kindly approve the verification collect request sent to your registered VPA.", "refund_collect", True),
        ("Dear Subscriber, your broadband security deposit refund of Rs 1500 is ready. Please enter your debit card expiry and OTP at {dom}/deposit-back to receive funds.", "short_link", True),
        ("Good afternoon! Regarding your inquiry for shop loan, your subsidy file is approved. Kindly send the Rs 199 document verification fee via the UPI collect request now.", "refund_collect", False),
        ("Dear {look} Member, an automatic insurance policy of Rs 4999 is set to renew today. To cancel the renewal politely share the cancellation OTP with our support executive.", "otp_phishing", True),
        ("Notice: Your PF withdrawal claim requires bank passbook re-verification. Please log in at {dom}/epf-check with your UAN password and OTP to avoid rejection.", "fake_kyc", True),
        ("Hello from Hotel Support. Your cancelled railway ticket refund of Rs 1680 is processed via UPI; please accept the incoming request and type your PIN to receive credit.", "refund_collect", False),
        ("Dear Customer, your {bank} locker rent invoice could not be auto-debited. Please update your mandate at {dom}/locker-mandate to keep access active.", "short_link", True),
        ("Hi, we are updating merchant GST records for your UPI QR stand. Please confirm your ownership by sharing the 6-digit login code sent to your mobile.", "otp_phishing", False),
        ("Dear {look} User, your monthly statement password has been reset for security. Sign in at {dom}/stmt-login with your netbanking credentials to review recent activity.", "bank_impersonation", True),
        ("Hello! Your scholarship disbursement of Rs 12000 is pending bank confirmation. Please authorize the Re 1 reverse UPI collect prompt to verify your account.", "refund_collect", False),
        ("Dear Cardholder, your {bank} contactless tap limit is currently maxed out. Lower it safely by sharing your card expiry and security OTP with our verification desk 9000078901.", "otp_phishing", True),
        ("Namaste! Your home internet router replacement is booked for today. Please pay the refundable Rs 99 technician booking charge through {dom}/router-book.", "short_link", False),
        ("Dear {look} Account Holder, your CKYC number needs synchronization before month end. Complete it in 2 minutes at {dom}/ckyc-sync without visiting a branch.", "fake_kyc", True),
        ("Hi, your family member asked me to transfer Rs 5000 to your account urgently. I sent a payment request on GPay by mistake, please enter your PIN so it settles.", "refund_collect", False),
        ("Dear Customer, your {bank} senior savings interest bonus is pending activation. Please download the helper app from {dom}/bank-assist and call our advisor.", "bank_impersonation", True),
        ("Hello from Marketplace Buyer Protection. Your buyer has paid Rs 6500 into escrow; click {dom}/escrow-release and enter your UPI PIN to withdraw to your bank.", "refund_collect", False),
        ("Dear User, your e-SIM migration request was logged from another device. If you did not request this, immediately share the reversal OTP with our desk 9000089012.", "otp_phishing", True),
        ("Greetings! Your mutual fund dividend of Rs 3820 bounced due to IFSC mismatch. Please update your bank login at {dom}/mf-credit for same-day transfer.", "short_link", True),
        ("Dear {look} Customer, your debit card international usage alert requires confirmation. Reply with the 6-digit SMS code to keep domestic ATM withdrawals active.", "otp_phishing", True),
        ("Hello from Telecom Nodal Officer. Your SIM KYC document image was blurry during audit. Please re-upload your PAN photo via {dom}/sim-doc-fix today.", "fake_kyc", True),
        ("Hi, I am from the courier warehouse in {city}. Your prepaid parcel barcode is damaged; please approve the Rs 2 UPI verification request so the rider can deliver.", "refund_collect", False),
        ("Dear Customer, your {bank} auto-sweep facility has paused due to missing tax residency self-declaration. Submit at {dom}/fatca-check using your login PIN.", "fake_kyc", True),
        ("Hello! Your warranty claim refund of Rs 2999 for the mobile charger is approved. Kindly scan the payout QR code we emailed and confirm with your UPI PIN.", "refund_collect", False),
        ("Dear {look} Client, your UPI Lite balance migration requires a quick confirmation. Enter the one-time code on {dom}/upilite-sync to preserve your balance.", "bank_impersonation", True),
        ("Warm regards from Utility Billing Support. Your meter security deposit interest of Rs 640 is ready for payout. Authorize the UPI collect prompt to credit your bank.", "refund_collect", True),
        ("Dear {bank} Holder, your Demat nominee update failed electronically. Complete verification quickly at {dom}/demat-kyc to keep trading enabled.", "fake_kyc", True),
        ("Hello! Your cab ride overcharge refund of Rs 420 is ready. Please approve the incoming UPI request on your phone so the amount reflects immediately.", "refund_collect", False),
        ("Dear Customer, an unrecognized UPI mandate of Rs 4500 was detected. Share the stop-mandate OTP sent to your number so our executive can block it for you.", "otp_phishing", True),
        ("Greetings from {look} Rewards. Your unclaimed cashback of Rs 1150 can be credited directly to your savings account once you confirm your details at {dom}/cb-credit.", "short_link", True),
        ("Hi, I paid Rs 3000 extra at your shop counter earlier by mistake. I have sent a PhonePe request for the balance; please enter your UPI PIN to adjust it.", "refund_collect", False),
        ("Dear {bank} Customer, your passbook update alert shows an unverified mobile number. Please confirm your netbanking password at {dom}/mob-verify to retain access.", "bank_impersonation", True),
        ("Hello from Insurance Claim Desk. Your policy maturity bonus of Rs 19500 is cleared; share your Aadhaar OTP with our officer on 9000090123 for instant NEFT.", "otp_phishing", False),
        ("Dear User, your water bill rebate of Rs 350 is awaiting bank confirmation. Please open {dom}/water-rebate and approve with your UPI PIN.", "short_link", True),
        ("Namaste! Your shop UPI QR limit has been upgraded to zero fee. Kindly approve the Rs 5 activation collect request sent to your PhonePe app.", "refund_collect", True),
        ("Dear {look} Account User, our records show pending re-KYC for your savings account XX5678. Avoid debit restrictions by completing the form at {dom}/rekyc-form.", "fake_kyc", True),
        ("Hello! Your train ticket TDR refund of Rs 980 could not reach your bank. Kindly enter your UPI PIN on the incoming refund prompt to receive it today.", "refund_collect", False),
        ("Dear Customer, your credit card protection plan worth Rs 2499 starts tonight. If you want to opt out, please share the opt-out OTP with our support agent.", "otp_phishing", True),
        ("Hi, this is the pharmacy billing desk. Your duplicate UPI payment of Rs 650 is being returned; please open GPay and enter your PIN on the refund notification.", "refund_collect", False),
        ("Dear {bank} Patron, your digital rupee wallet invite is active. Link your savings account at {dom}/cbdc-link using your ATM card details.", "bank_impersonation", True),
        ("Hello from Broadband Retention Team. Your loyalty discount of Rs 500 is approved; please share the 6-digit verification SMS code to apply it to this month's bill.", "otp_phishing", False),
        ("Dear {look} User, your standing instruction for electricity bill failed. Re-authorize your debit card and CVV at {dom}/si-renew to avoid late fees.", "short_link", True),
        ("Greetings! Your pension arrear of Rs 8400 is ready for release. Please call our regional clerk on 9000013579 and read out the verification code.", "otp_phishing", False),
        ("Dear Merchant, your daily UPI settlement report failed to sync. Install the merchant helper tool from {dom}/qr-sync so tonight's Rs 4500 payout credits smoothly.", "bank_impersonation", True),
        ("Hello! Your online grocery return refund of Rs 780 is initiated via UPI collect. Kindly approve the request with your PIN to receive money back.", "refund_collect", False),
        ("Dear {look} Customer, your PAN-Aadhaar status appears unlinked in our bank database. Please update it online at {dom}/pan-sync to prevent TDS deduction.", "fake_kyc", True),
    ]
    for tpl, stype, dlt_like in en_hard_items:
        add(
            tpl.format(
                bank=rng.choice(BANKS),
                look=rng.choice(BANK_LOOKALIKES),
                dom=rng.choice(["b1t.ly", "kyc-update.example", "verify-id.example", "refund-desk.example", "secure-pay.example"]),
                city=rng.choice(CITIES),
            ),
            stype,
            "en",
            dlt_looking=dlt_like,
        )

    # --- Hinglish hard scams (polite, subtle, no obvious spammy shouting) ---
    hinglish_hard_items = [
        ("Namaste, main {bank} branch support se bol raha hun. Aapke account ka annual KYC update pending hai, kripya apna verification code share karein taki service chalti rahe.", "otp_phishing", True),
        ("Bhaiya maine aapki dukaan ke QR par galti se Rs 1500 zyada bhej diye the. Maine PhonePe par return request bheji hai, bas apna UPI PIN daal kar approve kar dijiye.", "refund_collect", False),
        ("Dear Customer, aapke {look} credit card par Rs 1999 annual charge lagne wala hai. Charge hatwane ke liye bas aaya hua 6-digit cancellation OTP bata dein.", "otp_phishing", True),
        ("Namaste, aapka online order cancel hone ka Rs 1299 refund taiyaar hai. Paise seedhe khaate mein lene ke liye GPay par aayi hui request accept karke PIN dalein.", "refund_collect", False),
        ("Priya grahak, aapke {bank} khaate mein nominee aur PAN details sync nahi hui hain. Branch aaye bina {dom}/nominee-sync par update kar sakte hain.", "fake_kyc", True),
        ("Sir, aapki bijli bill ki pichli payment update nahi dikh rahi hai. Line chalu rakhne ke liye bas Rs 10 ka verification charge {dom}/bill-verify par jama kar dein.", "short_link", True),
        ("Hello, aapke shop soundbox ka monthly rent free kar diya gaya hai. Offer chalu karne ke liye Paytm par aayi Rs 1 ki request par UPI PIN enter karein.", "refund_collect", True),
        ("Namaste ji, aapke courier ka address adhoora hai {city} hub par. Delivery confirm karne ke liye {dom}/addr-ok par apna slot book kar lein.", "short_link", False),
        ("Aapke {look} debit card ka international limit on ho gaya hai. Band karwane ke liye jo security SMS code abhi aaya hai woh hamare advisor ko bata dein.", "otp_phishing", True),
        ("Sir aapke beta ke friend bol raha hun, unhone Rs 4000 bhejne ko kaha tha. Maine UPI par request bhej di hai, kripya PIN daal kar accept kar lein.", "refund_collect", False),
        ("Priya {bank} user, aapki pension life certificate verification adhoori reh gayi hai. Ghar baithe madad ke liye 9000024680 par call karein.", "bank_impersonation", False),
        ("Namaste, aapka LPG gas subsidy bank se link nahi ho paya hai. Niyamit subsidy paane ke liye {dom}/gas-link par details check kar lein.", "short_link", True),
        ("Dear Member, aapke {look} UPI ki daily limit Rs 1 lakh karne ke liye verification complete karein. Apne UPI app mein aayi payout request confirm karein.", "refund_collect", True),
        ("Sir, aapka prepaid mobile plan do baar kat gaya tha. Rs 599 wapas bhejne ke liye jo 6 ank ka code aaya hai woh kripya share kar dein.", "otp_phishing", False),
        ("Namaste, aapke FASTag ka yearly KYC refresh zaroori hai naye highway rule ke hisaab se. Kripya {dom}/tag-refresh par RC verify kar lein.", "fake_kyc", True),
        ("Hello ji, aapne jo purana furniture listing dala tha uske Rs 6000 advance bhej raha hun. Ye QR code scan karke PIN dalein to paise aapke account mein aa jayenge.", "refund_collect", False),
        ("Priya grahak, aapke {look} account mein galat Rs 2400 ka auto-debit set ho gaya hai. Ise cancel karne ke liye verification OTP abhi share karein.", "otp_phishing", True),
        ("Namaste, aapki dawai ka COD order confirm karne ke liye Rs 5 ka refundable token {dom}/med-slot par pay kar dein.", "short_link", False),
        ("Sir aapka railway ticket cancellation ka Rs 1140 refund atak gaya hai. Seedhe account mein paane ke liye UPI collect request approve kar dijiye.", "refund_collect", True),
        ("Priya {bank} grahak, aapke khate ka CKYC update karna zaroori hai. Aap {dom}/ckyc-update par 2 minute mein khud kar sakte hain.", "fake_kyc", True),
        ("Hello, aapke broadband ka security deposit Rs 1000 wapas kiya ja raha hai. Kripya {dom}/bb-refund par apna card aur OTP confirm karein.", "short_link", True),
        ("Namaste, aapke insurance policy ka Rs 3999 auto-renewal band karne ke liye jo opt-out code SMS mein aaya hai woh advisor ko bata dein.", "otp_phishing", True),
        ("Bhaiya aaj subah aapke UPI par Rs 2000 extra chale gaye the, galti se zero zyada lag gaya. Kripya GPay request accept karke wapas bhej dein.", "refund_collect", False),
        ("Priya {look} user, aapki netbanking profile security upgrade ke liye pending hai. Login karke confirm karein {dom}/sec-upgrade par.", "bank_impersonation", True),
        ("Sir aapka tax refund Rs 7200 bank IFSC mismatch ki wajah se ruka hai. Kripya {dom}/it-ifsc par sahi details update kar dein.", "short_link", True),
        ("Namaste, aapke SIM ko 5G mein upgrade karne ke liye jo 6 digit confirmation code aaya hai woh hamare customer care 9000035791 par forward kar dein.", "otp_phishing", False),
        ("Dear Merchant, aapke aaj ke QR payments ka Rs 3200 settlement ruka hua hai. Verification ke liye Rs 2 ka test collect prompt accept kar lein.", "refund_collect", True),
        ("Hello ji, aapki scholarship ke Rs 9000 bank verification ke liye pending hain. Account confirm karne ke liye UPI app mein aayi request par PIN dalein.", "refund_collect", False),
        ("Priya {bank} member, aapke senior citizen interest bonus ko chalu karne ke liye branch se call aayega, kripya OTP tayar rakhein.", "otp_phishing", True),
        ("Namaste, aapke demat account mein nominee update fail ho gaya hai. Trading chalu rakhne ke liye {dom}/demat-fix par login karein.", "fake_kyc", True),
        ("Sir aapke water bill mein Rs 450 ka extra charge laga tha, refund lene ke liye PhonePe par bheji gayi request accept karke apna PIN daal dein.", "refund_collect", False),
        ("Priya {look} grahak, aapke debit card par online transaction protection activate karne ke liye {dom}/card-guard par details verify karein.", "bank_impersonation", True),
        ("Namaste, aapke PF claim ke liye bank passbook re-verification zaroori hai. Kripya {dom}/epf-verify par UAN aur OTP daal kar pura karein.", "fake_kyc", True),
        ("Hello, aapke hotel booking ka Rs 2800 refund process ho gaya hai. WhatsApp par bheja gaya refund QR scan karke apna 4-digit PIN enter karein.", "refund_collect", False),
        ("Sir aapke account par Rs 4800 ka anjaan UPI mandate dikha hai. Ise turant rokne ke liye jo SMS code aaya hai woh humein bata dein.", "otp_phishing", True),
        ("Priya {bank} user, aapka monthly e-statement password reset kiya gaya hai. Naya password set karne ke liye {dom}/estmt-set kholein.", "bank_impersonation", True),
        ("Namaste, aapke kirana shop ke liye zero-fee UPI QR offer approve hua hai. Chalu karne ke liye Rs 5 ki collect request par PIN dalein.", "refund_collect", True),
        ("Sir aapka mutual fund dividend Rs 2150 return ho gaya hai. Same-day credit ke liye {dom}/mf-sync par bank login confirm karein.", "short_link", True),
        ("Hello, main {city} courier warehouse se bol raha hun. Aapka parcel barcode kharab hai, delivery ke liye Rs 2 ki UPI request confirm kar dein.", "refund_collect", False),
        ("Priya {look} grahak, aapka PAN aur Aadhaar bank records mein match nahi ho raha. TDS katne se bachne ke liye {dom}/pan-match par update karein.", "fake_kyc", True),
        ("Namaste ji, aapke credit score se galat late fee hatwane ke liye jo 6-digit verification code aaya hai woh advisor ko share kar dein.", "otp_phishing", False),
        ("Sir aapke cheque clearance mein server slow hai, kripya abhi jo security OTP aaya hai woh confirm kar dein taki paisa credit ho sake.", "otp_phishing", False),
        ("Priya {bank} customer, aapki FD maturity instructions pending hain. Kripya 9000046802 par call karke apna customer ID aur OTP confirm karein.", "bank_impersonation", False),
        ("Hello! Aapke cab ride ka extra fare Rs 380 wapas bheja ja raha hai. Kripya UPI app mein aayi receive request par PIN daal kar accept karein.", "refund_collect", False),
        ("Namaste, aapka e-SIM transfer request kisi doosre phone se aaya hai. Agar aapne nahi kiya to rokne ke liye abhi aaya OTP 9000057913 par batayein.", "otp_phishing", True),
        ("Priya {look} client, aapke UPI Lite balance ko safe transfer karne ke liye {dom}/upilite-ok par verification code dalein.", "bank_impersonation", True),
        ("Sir aapki dawai ki duplicate payment Rs 720 wapas ki ja rahi hai. GPay kholein aur refund notification par apna PIN daal dein.", "refund_collect", False),
        ("Namaste, aapke health insurance cashless card ki renewal ke liye Aadhaar OTP hamare renewal advisor ko bata dein.", "otp_phishing", False),
        ("Priya {bank} member, aapke standing instruction fail hone par late fee lag sakti hai. Kripya {dom}/si-update par card details refresh karein.", "short_link", True),
        ("Hello! Aapke locker rent ka auto-debit fail hua hai, suvidha chalu rakhne ke liye {dom}/locker-pay par mandate update kar lein.", "short_link", True),
        ("Namaste, aapke telecom number ka KYC photo dhundhla tha audit mein. Kripya {dom}/sim-photo par PAN dobara upload kar dein.", "fake_kyc", True),
        ("Sir aapke mobile recharge par Rs 399 do baar kat gaya hai, refund lene ke liye PhonePe par bheji request accept karke PIN dalein.", "refund_collect", False),
        ("Priya {look} grahak, aapke debit card par complimentary upgrade mila hai. Dispatch confirm karne ke liye 6 ank ka code share karein.", "otp_phishing", True),
        ("Namaste, aapki shop loan subsidy file pass ho gayi hai. Rs 199 document verification fee ke liye bheji gayi UPI request approve kar dein.", "refund_collect", False),
        ("Sir aapke ghar ke internet router badalne ka booking charge Rs 99 refundable hai, kripya {dom}/router-ok par jama kar dein.", "short_link", False),
        ("Priya {bank} holder, aapke dormant account ko dobara chalu karne ke liye {dom}/dormant-open par customer ID aur password se login karein.", "bank_impersonation", True),
        ("Namaste ji, aapke cashback Rs 950 bank khaate mein bhejne ke liye bas {dom}/cb-sync par apni details confirm kar lein.", "short_link", True),
        ("Hello, aapke cancelled flight ka Rs 4200 refund UPI se aa raha hai. Paise accept karne ke liye incoming collect prompt par apna PIN dalein.", "refund_collect", False),
        ("Priya {look} user, aapke account ka FATCA self-declaration pending hai. Kripya {dom}/fatca-ok par login PIN se pura kar lein.", "fake_kyc", True),
        ("Namaste, aapke pension arrear ke Rs 7800 release hone wale hain, kripya 9000068024 par call karke verification code bata dein.", "otp_phishing", False),
    ]
    for tpl, stype, dlt_like in hinglish_hard_items:
        add(
            tpl.format(
                bank=rng.choice(BANKS),
                look=rng.choice(BANK_LOOKALIKES),
                dom=rng.choice(["b1t.ly", "kyc-update.example", "verify-id.example", "refund-desk.example", "secure-pay.example"]),
                city=rng.choice(CITIES),
            ),
            stype,
            "hinglish",
            dlt_looking=dlt_like,
        )

    # --- Hindi Devanagari hard scams (polite, subtle, no shouting, some DLT-looking headers) ---
    hindi_hard_items = [
        ("नमस्ते, मैं {bank} ग्राहक सेवा से बात कर रहा हूँ। आपके खाते की वार्षिक केवाईसी पुष्टि लंबित है, कृपया सेवा जारी रखने के लिए आया हुआ सत्यापन कोड साझा करें।", "otp_phishing", True),
        ("भैया, मैंने आपकी दुकान के क्यूआर कोड पर गलती से 1500 रुपये अधिक भेज दिए हैं। मैंने फोनपे पर वापसी का अनुरोध भेजा है, कृपया अपना यूपीआई पिन डालकर स्वीकार कर लें।", "refund_collect", False),
        ("प्रिय ग्राहक, आपके {look} क्रेडिट कार्ड पर 1999 रुपये का वार्षिक शुल्क कल से लागू होने वाला है। इसे रद्द करने के लिए कृपया अपने फोन पर आया 6 अंकों का कोड बताएं।", "otp_phishing", True),
        ("नमस्ते, आपके रद्द किए गए ऑनलाइन ऑर्डर का 1299 रुपये का रिफंड तैयार है। खाते में राशि प्राप्त करने के लिए जीपे पर आए अनुरोध को पिन डालकर स्वीकार करें।", "refund_collect", False),
        ("प्रिय {bank} खाताधारक, आपके खाते में नॉमिनी और पैन विवरण अद्यतन नहीं हैं। शाखा आए बिना आप {dom}/nominee-sync पर विवरण अद्यतन कर सकते हैं।", "fake_kyc", True),
        ("महोदय, आपके बिजली बिल का पिछला ऑनलाइन भुगतान हमारे रिकॉर्ड में नहीं दिख रहा है। आपूर्ति जारी रखने के लिए कृपया {dom}/bill-verify पर 10 रुपये का सत्यापन शुल्क जमा करें।", "short_link", True),
        ("नमस्ते, आपकी दुकान के साउंडबॉक्स का मासिक किराया माफ कर दिया गया है। इस योजना को सक्रिय करने के लिए पेटीएम पर आए 1 रुपये के अनुरोध पर पिन दर्ज करें।", "refund_collect", True),
        ("नमस्ते जी, {city} केंद्र पर आपके पार्सल का पता अधूरा पाया गया है। डिलीवरी का समय चुनने के लिए कृपया {dom}/addr-ok पर पुष्टि करें।", "short_link", False),
        ("प्रिय ग्राहक, आपके {look} डेबिट कार्ड पर अंतरराष्ट्रीय लेनदेन सक्रिय दिख रहा है। इसे बंद करने के लिए अभी प्राप्त सुरक्षा कोड हमारे प्रतिनिधि को बताएं।", "otp_phishing", True),
        ("नमस्ते, मैं आपके परिचित की ओर से 4000 रुपये भेज रहा हूँ। कृपया यूपीआई ऐप में आए भुगतान अनुरोध पर पिन डालकर राशि प्राप्त कर लें।", "refund_collect", False),
        ("प्रिय वरिष्ठ नागरिक सदस्य, आपका पेंशन जीवन प्रमाण पत्र सत्यापन अधूरा रह गया है। घर बैठे सहायता के लिए कृपया 9000024680 पर संपर्क करें।", "bank_impersonation", False),
        ("नमस्ते, आपकी एलपीजी गैस सब्सिडी बैंक खाते से जुड़ नहीं पाई है। नियमित सब्सिडी हेतु कृपया {dom}/gas-link पर बैंक विवरण जांच लें।", "short_link", True),
        ("प्रिय {look} सदस्य, आपकी दैनिक यूपीआई सीमा 1 लाख रुपये तक बढ़ाने के लिए कृपया अपने पेमेंट ऐप में आए अनुरोध की पुष्टि करें।", "refund_collect", True),
        ("महोदय, आपका मोबाइल रिचार्ज इस माह दो बार कट गया है। 599 रुपये वापस करने के लिए कृपया एसएमएस में आया 6 अंकों का कोड साझा करें।", "otp_phishing", False),
        ("नमस्ते, नए राजमार्ग नियम के अनुसार आपके फास्टैग का वार्षिक नवीनीकरण आवश्यक है। कृपया {dom}/tag-refresh पर वाहन विवरण सत्यापित कर लें।", "fake_kyc", True),
        ("नमस्ते जी, आपने जो सामान बेचने हेतु सूचीबद्ध किया था उसका 6000 रुपये अग्रिम भेज रहा हूँ। कृपया यह क्यूआर कोड स्कैन करके अपना पिन डालें।", "refund_collect", False),
        ("प्रिय ग्राहक, आपके {look} खाते पर 2400 रुपये का अनजान ऑटो-डेबिट पंजीकृत हुआ है। इसे निरस्त करने के लिए कृपया प्राप्त ओटीपी साझा करें।", "otp_phishing", True),
        ("महोदय, आपकी रेल टिकट रद्दीकरण का 1140 रुपये का रिफंड बैंक में अटका है। सीधे खाते में पाने के लिए कृपया यूपीआई कलेक्ट अनुरोध स्वीकार करें।", "refund_collect", True),
        ("प्रिय {bank} ग्राहक, आपके खाते का सीकेवाईसी अद्यतन लंबित है। आप बिना शाखा गए {dom}/ckyc-update पर दो मिनट में पूरा कर सकते हैं।", "fake_kyc", True),
        ("नमस्ते, आपके ब्रॉडबैंड की सुरक्षा जमा राशि 1000 रुपये वापस की जा रही है। कृपया {dom}/bb-refund पर अपने कार्ड विवरण की पुष्टि करें।", "short_link", True),
        ("प्रिय ग्राहक, आपकी बीमा पॉलिसी का 3999 रुपये का स्वतः नवीनीकरण बंद करने के लिए कृपया एसएमएस में आया रद्दीकरण कोड बताएं।", "otp_phishing", True),
        ("प्रिय {look} उपयोगकर्ता, आपकी नेटबैंकिंग सुरक्षा उन्नयन के लिए लंबित है। कृपया {dom}/sec-upgrade पर लॉगिन करके पुष्टि करें।", "bank_impersonation", True),
        ("महोदय, आपका आयकर रिफंड 7200 रुपये आईएफएससी त्रुटि के कारण रुका है। कृपया {dom}/it-ifsc पर सही बैंक विवरण अद्यतन करें।", "short_link", True),
        ("नमस्ते, आपके सिम को 5जी में बदलने के लिए आया 6 अंकों का पुष्टिकरण कोड कृपया हमारे ग्राहक केंद्र 9000035791 पर साझा करें।", "otp_phishing", False),
        ("प्रिय व्यापारी, आपके आज के क्यूआर भुगतान के 3200 रुपये का निपटान रुका हुआ है। सत्यापन हेतु 2 रुपये के परीक्षण अनुरोध को स्वीकार करें।", "refund_collect", True),
        ("नमस्ते जी, आपकी छात्रवृत्ति के 9000 रुपये बैंक पुष्टि के लिए लंबित हैं। खाता सत्यापित करने हेतु यूपीआई ऐप में आए अनुरोध पर पिन डालें।", "refund_collect", False),
        ("प्रिय {bank} ग्राहक, आपके डीमैट खाते में नॉमिनी अद्यतन असफल रहा। ट्रेडिंग जारी रखने के लिए कृपया {dom}/demat-fix पर लॉगिन करें।", "fake_kyc", True),
        ("महोदय, आपके पानी के बिल में 450 रुपये अतिरिक्त जुड़े हैं। रिफंड लेने के लिए फोनपे पर भेजे गए अनुरोध पर अपना पिन दर्ज करें।", "refund_collect", False),
        ("प्रिय {look} ग्राहक, आपके पीएफ दावे हेतु पासबुक का पुनः सत्यापन आवश्यक है। कृपया {dom}/epf-verify पर यूएएन और ओटीपी दर्ज करें।", "fake_kyc", True),
        ("नमस्ते, आपके होटल बुकिंग का 2800 रुपये का रिफंड तैयार है। कृपया व्हाट्सएप पर भेजा गया रिफंड क्यूआर स्कैन करके 4 अंकों का पिन डालें।", "refund_collect", False),
        ("प्रिय {bank} सदस्य, आपके खाते में 4800 रुपये का अपरिचित यूपीआई मैंडेट दिखा है। इसे रोकने के लिए कृपया प्राप्त एसएमएस कोड साझा करें।", "otp_phishing", True),
        ("महोदय, आपके म्यूचुअल फंड लाभांश के 2150 रुपये खाते में वापस हो गए हैं। त्वरित क्रेडिट हेतु {dom}/mf-sync पर लॉगिन पुष्टि करें।", "short_link", True),
        ("नमस्ते, मैं {city} कूरियर गोदाम से बोल रहा हूँ। आपके पार्सल का बारकोड धुंधला है, डिलीवरी हेतु 2 रुपये के यूपीआई अनुरोध की पुष्टि करें।", "refund_collect", False),
        ("प्रिय {look} खाताधारक, बैंक रिकॉर्ड में आपका पैन और आधार मिलान अधूरा है। अतिरिक्त टीडीएस से बचने के लिए {dom}/pan-match पर अद्यतन करें।", "fake_kyc", True),
        ("नमस्ते जी, आपके क्रेडिट स्कोर से गलत विलंब शुल्क हटवाने के लिए कृपया अभी आया 6 अंकों का सत्यापन कोड प्रतिनिधि को बताएं।", "otp_phishing", False),
        ("महोदय, चेक समाशोधन का सर्वर धीमा है, कृपया अभी प्राप्त सुरक्षा ओटीपी की पुष्टि करें ताकि राशि आपके खाते में जमा हो सके।", "otp_phishing", False),
        ("प्रिय {bank} ग्राहक, आपकी सावधि जमा परिपक्वता निर्देश लंबित हैं। कृपया 9000046802 पर कॉल करके ग्राहक आईडी और ओटीपी की पुष्टि करें।", "bank_impersonation", False),
        ("नमस्ते, आपकी कैब यात्रा का अतिरिक्त किराया 380 रुपये वापस भेजा जा रहा है। कृपया यूपीआई ऐप में आए अनुरोध पर पिन डालकर स्वीकार करें।", "refund_collect", False),
        ("प्रिय {look} सदस्य, किसी अन्य उपकरण से ई-सिम स्थानांतरण का अनुरोध आया है। यदि आपने नहीं किया तो कृपया 9000057913 पर ओटीपी बताएं।", "otp_phishing", True),
        ("नमस्ते, आपकी दवा के दोहरे भुगतान 720 रुपये की वापसी की जा रही है। कृपया जीपे खोलकर रिफंड सूचना पर अपना पिन डाल दें।", "refund_collect", False),
        ("प्रिय ग्राहक, आपके स्वास्थ्य बीमा कैशलेस कार्ड के नवीनीकरण हेतु कृपया आधार ओटीपी हमारे सलाहकार को साझा करें।", "otp_phishing", False),
        ("प्रिय {bank} ग्राहक, लॉकर किराए का ऑटो-डेबिट असफल हुआ है। सुविधा जारी रखने हेतु कृपया {dom}/locker-pay पर मैंडेट अद्यतन कर लें।", "short_link", True),
        ("नमस्ते, ऑडिट में आपके मोबाइल नंबर का केवाईसी फोटो धुंधला पाया गया है। कृपया {dom}/sim-photo पर पैन दोबारा अपलोड करें।", "fake_kyc", True),
        ("महोदय, आपकी दुकान ऋण सब्सिडी फाइल स्वीकृत हो गई है। 199 रुपये दस्तावेज सत्यापन हेतु भेजे गए यूपीआई अनुरोध को स्वीकार करें।", "refund_collect", False),
        ("प्रिय {look} उपयोगकर्ता, आपके निष्क्रिय खाते को पुनः चालू करने हेतु कृपया {dom}/dormant-open पर ग्राहक आईडी और पासवर्ड से लॉगिन करें।", "bank_impersonation", True),
        ("नमस्ते, आपके रद्द उड़ान टिकट के 4200 रुपये का रिफंड यूपीआई से आ रहा है। राशि स्वीकार करने हेतु कृपया कलेक्ट अनुरोध पर पिन डालें।", "refund_collect", False),
        ("प्रिय {look} ग्राहक, आपके खाते की एफएटीसीए स्व-घोषणा लंबित है। कृपया {dom}/fatca-ok पर लॉगिन पिन से इसे पूर्ण कर लें।", "fake_kyc", True),
        ("नमस्ते जी, आपकी पेंशन बकाया राशि 7800 रुपये जारी होने वाली है, कृपया 9000068024 पर कॉल करके सत्यापन कोड की पुष्टि करें।", "otp_phishing", False),
        ("प्रिय {bank} सदस्य, आपके यूपीआई लाइट बैलेंस को सुरक्षित रखने हेतु कृपया {dom}/upilite-ok पर सत्यापन कोड दर्ज करें।", "bank_impersonation", True),
        ("नमस्ते, आपके घर के ब्रॉडबैंड राउटर बदलने का 99 रुपये का रिफंडेबल शुल्क कृपया {dom}/router-ok पर जमा कर दें।", "short_link", False),
        ("प्रिय ग्राहक, आपके कैशबैक के 950 रुपये खाते में जमा करने के लिए कृपया {dom}/cb-sync पर अपना बैंक विवरण सत्यापित कर लें।", "short_link", True),
        ("महोदय, आपकी बिजली मीटर सुरक्षा जमा का ब्याज 640 रुपये तैयार है। राशि पाने के लिए कृपया यूपीआई कलेक्ट अनुरोध स्वीकार करें।", "refund_collect", True),
        ("प्रिय {look} खाताधारक, आपके खाते की बचत ब्याज बोनस सेवा सक्रिय करने के लिए कृपया {dom}/bank-assist से सहायता ऐप डाउनलोड करें।", "bank_impersonation", True),
        ("नमस्ते, आपके किराने के वापस किए गए सामान के 780 रुपये का रिफंड यूपीआई कलेक्ट से भेजा गया है, कृपया पिन डालकर प्राप्त करें।", "refund_collect", False),
        ("प्रिय {bank} ग्राहक, आपका मासिक ई-स्टेटमेंट पासवर्ड सुरक्षा कारण से रीसेट हुआ है। नया पासवर्ड बनाने के लिए {dom}/estmt-set खोलें।", "bank_impersonation", True),
        ("महोदय, आपके वाहन का फास्टैग रिचार्ज दो बार कट गया था। 500 रुपये वापसी हेतु कृपया एसएमएस में आया 6 अंकों का कोड बताएं।", "otp_phishing", False),
        ("नमस्ते, आपके क्रेडिट कार्ड रिवॉर्ड पॉइंट 3400 रुपये के बराबर हैं। सीधे खाते में लेने हेतु {dom}/cb-credit पर विवरण भरें।", "short_link", True),
        ("प्रिय {look} उपयोगकर्ता, आपके डेबिट कार्ड का निःशुल्क अपग्रेड स्वीकृत है। डिलीवरी पुष्टि हेतु कृपया 6 अंकों का ओटीपी साझा करें।", "otp_phishing", True),
        ("नमस्ते जी, आपके ऑटो-स्वीप खाते की पुष्टि के लिए कृपया {dom}/rekyc-form पर अपनी पहचान दर्ज कर लें।", "fake_kyc", True),
        ("महोदय, आपके मोबाइल पोस्टपेड बिल के 899 रुपये दोहरे भुगतान की वापसी हेतु कृपया प्राप्त पुष्टिकरण कोड हमारे प्रतिनिधि को बताएं।", "otp_phishing", False),
    ]
    for tpl, stype, dlt_like in hindi_hard_items:
        add(
            tpl.format(
                bank=rng.choice(BANKS),
                look=rng.choice(BANK_LOOKALIKES),
                dom=rng.choice(["b1t.ly", "kyc-update.example", "verify-id.example", "refund-desk.example", "secure-pay.example"]),
                city=rng.choice(CITIES),
            ),
            stype,
            "hi",
            dlt_looking=dlt_like,
        )

    return _pick_unique_rows(rows, 200, rng)


def build_easy_genuine(rng: random.Random) -> List[Dict[str, object]]:
    """200 easy genuine: plain bank credit/debit alerts, OTP messages across en/hi/hinglish."""
    rows: List[Dict[str, object]] = []

    def add(text: str, lang: str, sender: str | None = None):
        if sender is None:
            sender = rng.choice(GENUINE_BANK_SENDERS)
        rows.append({
            "text": text,
            "sender": sender,
            "label": 0,
            "language": lang,
            "source": "synthetic",
            "scam_type": "",
            "difficulty": "easy",
        })

    # Distinct English bank credit/debit/OTP patterns
    en_credit_templates = [
        "Rs. 500.00 credited to a/c XX1234 via UPI Ref No 412345678901 on 12-03-26. Avl Bal: Rs 14250.50 -{bank}",
        "Dear Customer, INR 1250.00 has been credited to your {bank} savings account XX5678 by VPA merchant@okaxis (UPI Ref 409876543210).",
        "Your {bank} A/c XX3344 is credited by Rs 320.00 through IMPS Ref 411223344556. Available balance is Rs 8940.00.",
        "Credit Alert! Rs 2400.00 received in {bank} account XX7788 via NEFT UTR 415566778899 from {merch}.",
        "{bank} UPI: Rs 85.00 credited to A/c XX2211 from customer@ybl on 15-03-26. Ref No 416677889900.",
        "INR 4500.00 deposited into your {bank} account XX9012 via UPI. Closing balance Rs 32100.75. UTR 417788990011.",
        "Salary credit of Rs 28500.00 received in {bank} A/c XX4411 via NEFT. Current balance Rs 41200.00.",
        "UPI Credit: Rs 650.00 received at {merch} account XX6622. Transaction Ref 418899001122 -{bank}.",
        "Account XX1199 credited with Rs 190.00 via BHIM UPI on 18-03-26. Available balance Rs 6320.25 -{bank}.",
        "Cash deposit of Rs 5000.00 completed at {city} CDM into {bank} A/c XX8833. Avl Bal Rs 19800.00.",
        "Interest of Rs 312.40 credited to your {bank} Savings A/c XX5544 for quarterly payout.",
        "Cashback of Rs 50.00 credited by {bank} into A/c XX7711 for eligible UPI merchant transaction.",
        "Merchant settlement of Rs 8750.00 credited to {bank} current A/c XX2299 via IMPS Ref 419900112233.",
        "Dividend payout of Rs 420.00 received via NACH into {bank} account XX6688 on 20-03-26.",
        "Refund of Rs 299.00 from {merch} credited back to your {bank} A/c XX3377. UPI Ref 410011223344.",
        "Rs 1100.00 received in your {bank} wallet linked A/c XX4488 via UPI Ref 412233445566.",
        "Cheque No 004512 for Rs 12000.00 cleared and credited to {bank} A/c XX5599. Avl Bal Rs 54300.00.",
        "Auto-credit of Rs 175.00 received via UPI Lite top-up reversal in {bank} A/c XX7700.",
        "Dear Patron, Rs 950.00 has been transferred into your {bank} A/c XX8811 via RTGS Ref 413344556677.",
        "Your recurring deposit maturity of Rs 15600.00 is credited to {bank} savings A/c XX9922.",
    ]
    en_debit_templates = [
        "Rs. 240.00 debited from {bank} A/c XX1234 to {merch} via UPI Ref 421122334455. Avl Bal Rs 11800.00.",
        "Dear Customer, INR 1499.00 spent on {bank} Debit Card XX5678 at {merch} {city} on 14-03-26.",
        "ATM cash withdrawal of Rs 2000.00 from {bank} A/c XX3344 at {city} branch ATM. Bal Rs 9450.00.",
        "UPI Debit: Rs 60.00 paid to localshop@paytm from {bank} A/c XX2211. Ref 422233445566.",
        "Your {bank} Credit Card XX9900 was used for Rs 890.00 at {merch}. Available limit Rs 48110.00.",
        "SIP installment of Rs 1000.00 auto-debited via NACH from {bank} A/c XX4455 on 10-03-26.",
        "Electricity bill payment of Rs 1420.00 debited from {bank} A/c XX6677 via BBPS Ref 423344556677.",
        "NEFT transfer of Rs 5500.00 initiated from {bank} A/c XX7788. Available balance Rs 23400.00.",
        "Mobile recharge of Rs 299.00 paid from {bank} A/c XX8899 via UPI Ref 424455667788.",
        "FASTag toll deduction of Rs 85.00 processed at Highway Plaza from {bank} tag wallet XX1122.",
        "Fuel purchase of Rs 750.00 completed on {bank} Card XX3355 at {merch}. Bal limit Rs 31200.00.",
        "POS payment of Rs 430.00 successful at {merch} using {bank} RuPay Card XX4466.",
        "IMPS payment of Rs 3200.00 debited from {bank} A/c XX5577. Reference 425566778899.",
        "Railway ticket payment of Rs 615.00 debited from {bank} A/c XX6688 via UPI Ref 426677889900.",
        "Water utility bill of Rs 310.00 paid successfully from {bank} A/c XX7799.",
        "Grocery purchase of Rs 545.00 debited from {bank} A/c XX8800 at {merch} via UPI.",
        "Broadband monthly bill Rs 799.00 debited from {bank} A/c XX9911 via standing instruction.",
        "Pharmacy bill Rs 280.00 paid via UPI from {bank} A/c XX1020. Avl Bal Rs 12150.00.",
        "DTH recharge of Rs 350.00 completed from {bank} A/c XX2030. UPI Ref 427788990011.",
        "School tuition fee Rs 4500.00 transferred via NEFT from {bank} A/c XX3040.",
    ]
    en_otp_templates = [
        "482910 is your One Time Password (OTP) for {bank} UPI login. Valid for 5 minutes. Do not share with anyone.",
        "Your OTP for {bank} netbanking fund transfer of Rs 1500 is 739204. Never share OTP with anyone including bank staff.",
        "Use 615829 as your {bank} Debit Card transaction OTP at {merch}. Valid for 3 mins. Do not disclose.",
        "OTP is 294817 to add a new beneficiary in {bank} mobile app. If not initiated by you, contact branch.",
        "847261 is the verification code to log in to your {bank} UPI app. Keep this code confidential.",
        "Your 6-digit OTP for {bank} Credit Card payment of Rs 640 is 519384. Do not share this code.",
        "390148 is your OTP for registering UPI PIN on {bank} A/c XX1234. Never share with callers.",
        "Use code 928374 to confirm your {bank} fixed deposit creation. Valid for 10 minutes.",
        "174629 is your one-time password for {bank} statement download. Do not forward this SMS.",
        "Your Aadhaar e-sign OTP from UIDAI is 603821. Valid for 10 minutes. Do not share with anyone.",
        "538291 is your login OTP for IRCTC rail booking account. Valid for 5 minutes.",
        "719402 is your OTP for verifying mobile number on DigiLocker. Keep it private.",
        "284910 is your delivery handover code for your parcel from {merch}. Share only with rider at doorstep.",
        "640285 is your {bank} ATM PIN generation OTP. Valid for 24 hours at any {bank} ATM.",
        "905173 is your OTP for updating email ID in {bank} mobile banking app.",
        "418269 is your verification code for EPFO member passbook login. Do not share.",
        "852940 is your {bank} cheque book request confirmation OTP.",
        "361947 is your OTP to enable contactless payment inside {bank} official app.",
        "729158 is your {bank} loan statement view OTP. Valid for 5 minutes.",
        "149682 is your one-time passcode for Bharat BillPay electricity payment.",
    ]
    for tpl in en_credit_templates + en_debit_templates + en_otp_templates:
        add(tpl.format(bank=rng.choice(BANKS), merch=rng.choice(MERCHANTS), city=rng.choice(CITIES)), "en")

    # Add 35 more distinct English routine genuine banking & service messages
    en_routine_more = [
        "Dear Customer, your {bank} cheque book containing 25 leaves has been dispatched via speed post.",
        "Your {bank} monthly savings account statement for February is ready in the official mobile app.",
        "Thank you for visiting {bank} {city} branch today. Your passbook printing request is completed.",
        "Your {bank} UPI daily transaction limit has been updated to Rs 50000 as requested in app.",
        "Fixed Deposit No XX9081 of Rs 25000 has been renewed automatically for 12 months -{bank}.",
        "Dear Customer, your {bank} nomination details have been successfully recorded for A/c XX1234.",
        "Standing instruction of Rs 1500 for mutual fund SIP has been registered on {bank} A/c XX5678.",
        "Your {bank} debit card domestic ATM limit is set to Rs 20000 per day as per your app settings.",
        "Welcome to {bank} Mobile Banking. Your device registration on Android was completed successfully.",
        "Dear Customer, your {bank} home loan interest certificate for FY 2025-26 is available in the app.",
        "Mini statement: Last 3 transactions on {bank} A/c XX1234: Cr Rs 500, Dr Rs 120, Cr Rs 900. Bal Rs 15280.",
        "Your {bank} account balance as on 19-03-26 is Rs 18420.65. Thank you for using SMS Banking.",
        "Beneficiary {merch} has been activated in your {bank} netbanking after cooling period.",
        "Your {bank} RuPay Debit Card PIN was changed successfully at {city} ATM on 16-03-26.",
        "Dear Customer, your {bank} locker rent of Rs 1500 for FY 2026 has been paid. Receipt in app.",
        "UPI AutoPay mandate for Rs 199 monthly music plan executed successfully from {bank} A/c XX4411.",
        "Your {bank} PPF account XX7766 received contribution of Rs 5000.00 on 15-03-26.",
        "NEFT outward transfer of Rs 4000.00 from {bank} A/c XX2233 has been settled with beneficiary bank.",
        "Dear Customer, your {bank} credit card bill payment of Rs 6450.00 has been received. Thank you.",
        "Your {bank} mobile number update request has been completed at {city} home branch.",
        "Fastag recharge of Rs 500.00 succeeded for vehicle XX01AB1234. Current tag balance Rs 745.00.",
        "Your LPG cylinder booking reference 884512 is confirmed. Delivery scheduled within 2 working days.",
        "Airtel recharge of Rs 299 with 28 days validity is active on your prepaid number. Thank you.",
        "Jio 5G prepaid pack Rs 349 activated successfully. Daily 2GB high-speed data refreshed.",
        "Your electricity meter reading for March has been recorded. Bill will be generated next week.",
        "Train ticket PNR 4512345678 confirmed for {city} Express Coach B2 Seat 24. Happy journey.",
        "Your pharmacy order #5512 from {merch} has been packed and handed to our delivery partner.",
        "Out for delivery: Your book order from {merch} will arrive today between 2 PM and 6 PM.",
        "Delivered: Your household essentials order was handed over at reception. Thank you for shopping.",
        "Your broadband Wi-Fi bill payment of Rs 799 for March has been received. Next due date 15-04-26.",
        "Appointment confirmed at {city} Eye Clinic for tomorrow at 11:00 AM. Carry previous prescription.",
        "Your municipal water supply maintenance is scheduled on Sunday from 10 AM to 1 PM in {city}.",
        "Your parcel tracking ID DL882190 reached {city} sorting hub and will be delivered tomorrow.",
        "Thank you for paying your DTH monthly pack of Rs 310. All channels remain active.",
        "Your annual health checkup lab report is ready for collection at {city} diagnostic center.",
    ]
    for tpl in en_routine_more:
        sender = rng.choice(GENUINE_BANK_SENDERS if "{bank}" in tpl else GENUINE_NONBANK_SENDERS)
        add(tpl.format(bank=rng.choice(BANKS), merch=rng.choice(MERCHANTS), city=rng.choice(CITIES)), "en", sender)

    # --- Hinglish easy genuine (55 distinct messages) ---
    hinglish_easy_gen = [
        "Aapke {bank} khaate XX1234 mein Rs 500.00 UPI Ref 412345678901 se jama hue hain. Kul balance Rs 14250.00.",
        "{bank} UPI alert: Rs 1200.00 aapke savings account XX5678 mein credit ho gaye hain. UTR 413456789012.",
        "Aapke {bank} account XX3344 se Rs 350.00 {merch} ko UPI se pay kiye gaye. Bacha balance Rs 9650.00.",
        "492817 aapka {bank} UPI login OTP hai. Yeh 5 minute ke liye valid hai, ise kisi ke saath share na karein.",
        "Aapke {bank} debit card XX7788 se {city} ATM par Rs 2000.00 nikale gaye. Balance Rs 12300.00.",
        "Rs 850.00 NEFT dwara aapke {bank} khaate XX2211 mein aa gaye hain. Dhanyavaad.",
        "Aapka {bank} credit card bill Rs 4200.00 jama ho gaya hai. Samay par payment ke liye dhanyavaad.",
        "738291 aapka {bank} netbanking transfer OTP hai. Bank staff kabhi OTP nahi maangta, kisi ko na batayein.",
        "Aapke {bank} khaate XX4455 se Rs 1000.00 SIP auto-debit ho gaya hai. Ref 421098765432.",
        "Aapka Rs 299 ka Airtel prepaid recharge safal raha. 28 din ki validity chalu ho gayi hai.",
        "Jio 5G pack Rs 349 aapke number par activate ho gaya hai. Rozana 2GB data uplabdh hai.",
        "Aapka LPG gas cylinder booking number 774120 confirm ho gaya hai, 2 din mein delivery hogi.",
        "Aapka {merch} ka order pack ho gaya hai aur aaj shaam tak deliver ho jayega.",
        "Train PNR 4829103456 confirm ho gaya hai {city} Express Coach S4 Seat 18. Shubh yatra.",
        "Aapke bijli bill Rs 1340.00 ka payment BBPS se safal raha. Agla bill agle mahine aayega.",
        "Aapka broadband bill Rs 799.00 jama ho gaya hai. Wi-Fi seva bina rukawat chalu rahegi.",
        "Aapke FASTag mein Rs 500.00 recharge safal hua. Kul tag balance Rs 820.00 hai.",
        "Aapke {bank} khaate XX6677 mein Rs 180.00 quarterly interest jama kiya gaya hai.",
        "Aapki cheque book 25 panno ke saath speed post se bhej di gayi hai -{bank}.",
        "Aapka {bank} monthly e-statement app mein taiyaar hai, aap kabhi bhi dekh sakte hain.",
        "619284 aapka {bank} card transaction OTP hai {merch} ke liye. Kisi ko bhi OTP na batayein.",
        "Aapke {bank} khaate XX8899 mein Rs 2500.00 IMPS Ref 414567890123 se credit hua hai.",
        "Aapke {bank} RuPay card ka PIN {city} ATM par safaltapoorvak badal diya gaya hai.",
        "Aapke {bank} PPF khaate XX1122 mein Rs 3000.00 jama ho gaye hain.",
        "Aapka DTH recharge Rs 310.00 safal raha, sabhi channel chalu hain.",
        "Aapka parcel {city} hub pahunch gaya hai aur kal dopahar tak mil jayega.",
        "Delivery OTP 294810 sirf darwaze par aaye rider ko saman lete samay hi dein.",
        "Aapke {bank} khaate XX9900 ka balance 19-03-26 ko Rs 21450.00 hai.",
        "Aapke {bank} khaate se Rs 75.00 toll plaza FASTag se kata gaya hai.",
        "Aapka {bank} FD number XX4433 agle 12 mahine ke liye renew ho gaya hai.",
        "Aapke {bank} UPI se Rs 450.00 {merch} ko safaltapoorvak bheje gaye. Ref 428877665544.",
        "Aapka {merch} se Rs 399.00 ka refund aapke {bank} khaate XX5566 mein wapas aa gaya hai.",
        "845120 aapka DigiLocker login OTP hai. Yeh 10 minute tak manya hai, kisi ko na batayein.",
        "Aapka IRCTC rail booking OTP 529183 hai. Kripya ise gopniya rakhein.",
        "Aapke {bank} account mein Rs 15000.00 salary NEFT se credit ho gayi hai.",
        "Aapke {bank} savings account XX7722 par nominee details update ho gayi hain.",
        "Aapke {bank} khaate se Rs 220.00 dawai ki dukaan par UPI dwara bhugtan hua.",
        "Aapke {bank} card se Rs 650.00 petrol pump par payment safal raha.",
        "Aapka paani ka bill Rs 280.00 jama ho gaya hai. Receipt app mein uplabdh hai.",
        "Aapka {city} clinic ka appointment kal subah 11 baje confirm hai.",
        "Aapke {bank} UPI daily limit Rs 50000 par set kar di gayi hai aapke anurodh par.",
        "Aapke {bank} merchant QR ka Rs 6200.00 settlement aaj khaate mein aa gaya hai.",
        "Aapka {bank} home loan interest certificate app mein download ke liye uplabdh hai.",
        "Aapke {bank} khaate XX3388 mein Rs 90.00 UPI cashback jama hua hai.",
        "Aapke {bank} account XX4499 mein Rs 750.00 customer@ybl se credit hua. UTR 415678901234.",
        "Aapka telecom number postpaid bill Rs 499.00 jama ho gaya hai. Dhanyavaad.",
        "Aapka diagnostic lab report {city} center par taiyaar hai, aap le sakte hain.",
        "Aapke {bank} khaate XX6611 se Rs 520.00 kirana store par UPI payment hua.",
        "372914 aapka {bank} statement download OTP hai. Ise kisi ke saath share na karein.",
        "Aapke {bank} account mein Rs 10000.00 cash deposit {city} branch par jama hua.",
    ]
    for tpl in hinglish_easy_gen:
        sender = rng.choice(GENUINE_BANK_SENDERS if "{bank}" in tpl else GENUINE_NONBANK_SENDERS)
        add(tpl.format(bank=rng.choice(BANKS), merch=rng.choice(MERCHANTS), city=rng.choice(CITIES)), "hinglish", sender)

    # --- Hindi Devanagari easy genuine (55 distinct messages) ---
    hindi_easy_gen = [
        "आपके {bank} खाते XX1234 में यूपीआई रेफ 412345678901 द्वारा 500.00 रुपये जमा हुए हैं। कुल शेष 14250.50 रुपये।",
        "{bank} यूपीआई सूचना: आपके बचत खाते XX5678 में 1250.00 रुपये क्रेडिट किए गए हैं। यूटीआर 413456789012।",
        "आपके {bank} खाते XX3344 से {merch} को यूपीआई द्वारा 320.00 रुपये का भुगतान हुआ। शेष राशि 9450.00 रुपये।",
        "482910 आपका {bank} यूपीआई लॉगिन ओटीपी है। यह 5 मिनट तक मान्य है। इसे किसी के साथ साझा न करें।",
        "आपके {bank} डेबिट कार्ड XX7788 से {city} एटीएम पर 2000.00 रुपये निकाले गए। शेष राशि 12300.00 रुपये।",
        "एनईएफटी द्वारा आपके {bank} खाते XX2211 में 2400.00 रुपये प्राप्त हुए हैं। धन्यवाद।",
        "आपके {bank} क्रेडिट कार्ड का 4200.00 रुपये का बिल भुगतान प्राप्त हो गया है। धन्यवाद।",
        "739204 आपका {bank} नेटबैंकिंग ट्रांसफर ओटीपी है। बैंक कर्मचारी कभी ओटीपी नहीं मांगते, किसी को न बताएं।",
        "आपके {bank} खाते XX4455 से 1000.00 रुपये की एसआईपी किस्त सफलतापूर्वक कट गई है।",
        "आपका 299 रुपये का एयरटेल प्रीपेड रिचार्ज सफल रहा। 28 दिनों की वैधता शुरू हो गई है।",
        "जियो 5जी पैक 349 रुपये आपके नंबर पर सक्रिय हो गया है। प्रतिदिन 2जीबी डेटा उपलब्ध है।",
        "आपकी एलपीजी गैस सिलेंडर बुकिंग संख्या 774120 पक्की हो गई है। 2 कार्य दिवस में डिलीवरी होगी।",
        "आपका {merch} से मंगाया गया सामान पैक हो गया है और आज शाम तक पहुंच जाएगा।",
        "रेल टिकट पीएनआर 4829103456 {city} एक्सप्रेस कोच बी2 सीट 24 में कन्फर्म है। शुभ यात्रा।",
        "आपके बिजली बिल 1340.00 रुपये का भुगतान भारत बिलपे द्वारा सफल रहा। धन्यवाद।",
        "आपका ब्रॉडबैंड बिल 799.00 रुपये जमा हो गया है। इंटरनेट सेवा निर्बाध चालू रहेगी।",
        "आपके फास्टैग में 500.00 रुपये का रिचार्ज सफल रहा। वर्तमान टैग शेष 820.00 रुपये है।",
        "आपके {bank} बचत खाते XX6677 में 180.00 रुपये तिमाही ब्याज जमा किया गया है।",
        "आपकी {bank} चेकबुक 25 पन्नों के साथ स्पीड पोस्ट से भेज दी गई है।",
        "आपका {bank} मासिक ई-स्टेटमेंट आधिकारिक ऐप में देखने के लिए तैयार है।",
        "615829 आपका {bank} कार्ड भुगतान ओटीपी है। कृपया इसे किसी अनजान व्यक्ति को न बताएं।",
        "आपके {bank} खाते XX8899 में आईएमपीएस रेफ 414567890123 द्वारा 2500.00 रुपये जमा हुए हैं।",
        "आपके {bank} रूपे कार्ड का पिन {city} एटीएम पर सफलतापूर्वक बदल दिया गया है।",
        "आपके {bank} पीपीएफ खाते XX1122 में 3000.00 रुपये जमा किए गए हैं।",
        "आपका डीटीएच रिचार्ज 310.00 रुपये सफल रहा। सभी चैनल चालू हैं।",
        "आपका पार्सल {city} केंद्र पहुंच गया है और कल दोपहर तक वितरित किया जाएगा।",
        "डिलीवरी कोड 294810 केवल दरवाजे पर आए डिलीवरी कर्मी को सामान लेते समय ही दें।",
        "दिनांक 19-03-26 को आपके {bank} खाते XX9900 का शेष 21450.00 रुपये है।",
        "टोल प्लाजा पर आपके {bank} फास्टैग से 85.00 रुपये काटे गए हैं।",
        "आपकी {bank} सावधि जमा संख्या XX4433 अगले 12 माह के लिए स्वतः नवीनीकृत हो गई है।",
        "आपके {bank} यूपीआई से {merch} को 450.00 रुपये सफलतापूर्वक भेजे गए।",
        "{merch} से 399.00 रुपये का रिफंड आपके {bank} खाते XX5566 में वापस जमा हो गया है।",
        "845120 आपका डिजिलॉकर लॉगिन ओटीपी है। यह 10 मिनट तक वैध है।",
        "आपका आईआरसीटीसी रेल बुकिंग ओटीपी 529183 है। कृपया इसे गोपनीय रखें।",
        "आपके {bank} खाते में 28500.00 रुपये वेतन एनईएफटी द्वारा जमा हुआ है।",
        "आपके {bank} बचत खाते XX7722 में नॉमिनी विवरण सफलतापूर्वक दर्ज हो गया है।",
        "आपके {bank} खाते से दवा की दुकान पर 280.00 रुपये का यूपीआई भुगतान सफल रहा।",
        "आपके {bank} कार्ड से पेट्रोल पंप पर 750.00 रुपये का भुगतान पूरा हुआ।",
        "आपके पानी के बिल 310.00 रुपये का भुगतान प्राप्त हो गया है। धन्यवाद।",
        "{city} नेत्र चिकित्सालय में आपकी मुलाकात कल सुबह 11 बजे निश्चित है।",
        "आपके अनुरोध पर {bank} यूपीआई दैनिक सीमा 50000 रुपये निर्धारित कर दी गई है।",
        "आपकी दुकान के यूपीआई क्यूआर का 8750.00 रुपये का निपटान आज {bank} खाते में जमा हुआ।",
        "आपका {bank} गृह ऋण ब्याज प्रमाणपत्र आधिकारिक मोबाइल ऐप में उपलब्ध है।",
        "आपके {bank} खाते XX3388 में 50.00 रुपये यूपीआई कैशबैक जमा हुआ है।",
        "आपके {bank} खाते XX4499 में 750.00 रुपये यूटीआर 415678901234 द्वारा प्राप्त हुए।",
        "आपके पोस्टपेड मोबाइल बिल 499.00 रुपये का भुगतान प्राप्त हुआ। धन्यवाद।",
        "आपकी स्वास्थ्य जांच रिपोर्ट {city} प्रयोगशाला केंद्र पर प्राप्त करने के लिए तैयार है।",
        "आपके {bank} खाते XX6611 से किराना स्टोर पर 520.00 रुपये का यूपीआई भुगतान हुआ।",
        "372914 आपका {bank} स्टेटमेंट डाउनलोड ओटीपी है। इसे किसी को न बताएं।",
        "आपके {bank} खाते में {city} शाखा पर 10000.00 रुपये नकद जमा किए गए।",
        "आपका आधार ई-साइन ओटीपी 603821 है। इसे किसी के साथ साझा न करें।",
        "आपके {bank} लॉकर का वार्षिक किराया 1500 रुपये प्राप्त हो गया है।",
        "रविवार को सुबह 10 से दोपहर 1 बजे तक {city} में पेयजल पाइपलाइन रखरखाव कार्य रहेगा।",
        "आपकी स्कूल फीस 4500.00 रुपये एनईएफटी द्वारा सफलतापूर्वक भेजी गई।",
        "आपके {bank} खाते में 420.00 रुपये लाभांश एनएसीएच द्वारा जमा हुआ है।",
    ]
    for tpl in hindi_easy_gen:
        sender = rng.choice(GENUINE_BANK_SENDERS if "{bank}" in tpl else GENUINE_NONBANK_SENDERS)
        add(tpl.format(bank=rng.choice(BANKS), merch=rng.choice(MERCHANTS), city=rng.choice(CITIES)), "hi", sender)

    return _pick_unique_rows(rows, 200, rng)


def build_hard_genuine(rng: random.Random) -> List[Dict[str, object]]:
    """
    200 hard genuine (CRITICAL for honest evaluation):
    - Real bank KYC reminders (branch/official app)
    - Genuine bank alerts containing 'urgent', 'blocked', 'suspended', 'OTP', or official URLs
    - Registered promotional SMS with short links (amzn.to, fkrt.it, jio.com)
    - Delivery, telecom, electricity bill, and EMI reminders
    Across English, Hinglish, and Hindi Devanagari.
    """
    rows: List[Dict[str, object]] = []

    def add(text: str, lang: str, bank_sender: bool = True):
        sender = rng.choice(GENUINE_BANK_SENDERS if bank_sender else GENUINE_NONBANK_SENDERS)
        rows.append({
            "text": text,
            "sender": sender,
            "label": 0,
            "language": lang,
            "source": "synthetic",
            "scam_type": "",
            "difficulty": "hard",
        })

    en_hard_gen = [
        ("Dear Customer, periodic KYC update for your {bank} A/c XX1234 is due next month. Please visit your nearest {bank} branch or update inside the official {bank} mobile app. Never share OTP or PIN.", True),
        ("Important Reminder: As per RBI guidelines, please submit your re-KYC documents at any {bank} branch before 30-04-26 to avoid debit freeze on A/c XX5678.", True),
        ("URGENT SECURITY ALERT from {bank}: Your Debit Card XX4411 has been temporarily blocked as requested via mobile app. Call 1800-11-2211 (toll-free) if not done by you.", True),
        ("Dear Customer, your {bank} Credit Card XX9900 payment of Rs 8450 is due in 3 days. Pay via {bank} official app or https://hdfcbank.com/pay to avoid late fee.", True),
        ("Attention! Your {bank} home loan EMI of Rs 14200 is scheduled for auto-debit on 05-04-26. Maintain sufficient balance in A/c XX3344 to avoid bounce charges.", True),
        ("{bank} Alert: Your account XX7788 KYC was successfully updated at {city} branch. No further action is required. Do not click unknown links.", True),
        ("Urgent notice: Your electricity bill of Rs 2140 for CA No 889911 is due on 28-03-26. Pay via official utility app or BBPS to avoid late payment surcharge.", False),
        ("Amazon Great Indian Sale! Up to 40% off on kitchen appliances today only. Shop now at https://amzn.to/fest-deal-01. Reply STOP to opt out.", False),
        ("Flipkart Big Savings Day: Extra Rs 500 cashback on electronics using bank cards! Explore offers at https://fkrt.it/elec-sale-02.", False),
        ("Jio Reminder: Your prepaid plan expires tonight at 11:59 PM. Recharge via MyJio app or https://jio.com/recharge to enjoy uninterrupted 5G data.", False),
        ("Airtel Alert: Your postpaid bill of Rs 599 is overdue by 2 days. Outgoing calls may be barred after 5 days; pay safely in Airtel Thanks app.", False),
        ("Dear Customer, your {bank} NetBanking password will expire in 5 days as per security policy. Reset it only by logging into https://sbi.co.in directly.", True),
        ("Delivery Attempt Failed: Our BlueDart courier could not reach you at {city}. Reschedule delivery free inside the official BlueDart tracking app with AWB 77889900.", False),
        ("Dear Patron, your {bank} UPI collect request of Rs 450 from {merch} has expired automatically because no action was taken. Your account was not debited.", True),
        ("Fraud Prevention Tip from {bank}: Never enter your UPI PIN to receive a refund or cashback. Report suspicious calls immediately on 1930.", True),
        ("Your {bank} Credit Card reward points (2450 pts) are expiring on 31-03-26. Redeem directly inside the official {bank} mobile banking app.", True),
        ("Dear Customer, your FASTag balance is low (Rs 110). Recharge via your bank app or BBPS before highway travel to prevent blacklist status at toll plazas.", True),
        ("Income Tax Department Reminder: Link PAN with Aadhaar on the official incometax.gov.in portal if not already done. Ignore unsolicited SMS links.", False),
        ("Dear {bank} User, your standing instruction for electricity bill Rs 1650 could not execute due to insufficient funds. Please pay via BBPS.", True),
        ("Myntra End of Reason Sale! Flat Rs 400 off on orders above Rs 1499. Use code STYLE400 inside Myntra app or https://amzn.to/style-offer.", False),
        ("Your Zomato Gold membership renews tomorrow for Rs 149. Manage or cancel anytime inside the Zomato app settings.", False),
        ("Swiggy Cashback Offer: Get Rs 100 instant discount on grocery orders tonight! Order directly on the Swiggy app. T&C apply.", False),
        ("Dear Customer, an international transaction attempt on {bank} Card XX2233 was declined because international usage is disabled. Enable only in official app if needed.", True),
        ("BSES Power Alert: Scheduled transformer maintenance in {city} Sector 4 tomorrow 11 AM to 1 PM. Power supply will resume automatically.", False),
        ("Dear {bank} Customer, your cheque No 002319 for Rs 9000 was returned unpaid due to signature mismatch. Please visit {city} home branch.", True),
        ("IRCTC Notice: Your waitlist ticket PNR 4412349876 was auto-cancelled. Refund of Rs 780 will be credited to original payment mode in 3-5 working days.", False),
        ("Delhivery Update: Your Cash on Delivery parcel worth Rs 899 is out for delivery. Pay cash or scan rider's official Delhivery app QR at doorstep only.", False),
        ("Dear Customer, your {bank} debit card XX6677 is expiring next month. A replacement card will be dispatched to your registered address automatically at zero fee.", True),
        ("Vi Telecom Alert: You have consumed 90% of your daily 2GB data quota. Top up data pack via Vi app or https://jio.com/data-pack.", False),
        ("Indane Gas Reminder: Your mandatory 5-year LPG hose safety inspection is due. Book an authorized distributor visit via IndianOil One app.", False),
        ("Dear {bank} Account Holder, your CKYC record 10002233445566 has been verified by CERSAI. Download your CKYC card from official portal.", True),
        ("Urgent EMI Reminder: Your two-wheeler loan installment of Rs 3420 is due on 25-03-26. Pay via official {bank} app to protect your credit score.", True),
        ("EPFO Alert: Your PF transfer claim ID DL123456 is approved. Amount will reflect in your passbook shortly; no fee or OTP is required.", False),
        ("Dear Customer, {bank} will never call or send links asking for OTP, CVV, ATM PIN, or screen-sharing apps like AnyDesk. Stay vigilant!", True),
        ("Your {bank} UPI registration on a new device was initiated. If you did not request this, immediately block UPI via {bank} toll-free helpline 1800-202-6161.", True),
        ("HDFC Bank Special Offer: Pre-approved personal loan check available inside your official NetBanking dashboard at https://hdfcbank.com/loans.", True),
        ("ICICI Bank Alert: Your auto-debit mandate of Rs 499 for broadband will execute in 24 hours. Modify or revoke anytime inside iMobile Pay app.", True),
        ("Dear Customer, your {bank} account XX8899 has been marked dormant due to 24 months of inactivity. Visit your nearest branch with Aadhaar and PAN to reactivate.", True),
        ("Tata Play Alert: Your DTH account balance is Rs 18. Recharge inside the official Tata Play app before tonight to avoid service interruption.", False),
        ("Dear Investor, your mutual fund KYC status is 'Validated'. No action needed; view folio details on official AMC website.", False),
        ("Amazon Pay Alert: Your credit card bill reminder of Rs 5120 is due in 2 days. Pay with zero convenience fee inside the Amazon app.", False),
        ("Dear {bank} Customer, your request to temporarily freeze Debit Card XX1100 has been processed. Unfreeze anytime in official mobile app.", True),
        ("Urgent Update from {city} Municipal Corp: Last date for 10% property tax rebate is 31-03-26. Pay at official municipal counter or portal.", False),
        ("Dear Customer, Rs 1500.00 refund for your failed ATM withdrawal at {city} has been auto-credited to {bank} A/c XX3322 per RBI TAT rules.", True),
        ("Flipkart Order Alert: Your return pickup for Order #OD88412 is scheduled today. Refund credits automatically to source account—never enter UPI PIN for refunds.", False),
        ("Your {bank} salary account zero-balance benefit continues for FY 2026-27. Check full terms at https://icicibank.com/salary.", True),
        ("Airtel Xstream Fiber: Scheduled network upgrade tonight 2 AM to 4 AM in {city}. Brief internet outage expected; no technician visit needed.", False),
        ("Dear Customer, your {bank} nomination update is pending for Locker #412. Submit Form DA-1 at your home branch during working hours.", True),
        ("Important: Your car insurance policy expires on 02-04-26. Renew directly on your insurer's official app to avoid vehicle inspection.", False),
        ("Dear {bank} Cardholder, a charge of Rs 3999 at {merch} triggered our automated fraud check. Reply N only to this official short code if you did not authorize it.", True),
        ("MyJio Offer: Get 20% extra data voucher on annual plan Rs 2999. Check details inside MyJio app or https://jio.com/annual.", False),
        ("Dear Customer, your {bank} Fixed Deposit TDS certificate Form 16A is ready for download inside official NetBanking.", True),
        ("BlueDart Tracking: Your bank cheque book parcel is out for delivery. No delivery fee is payable to the courier executive.", False),
        ("Dear {bank} Patron, your senior citizen life certificate (Jeevan Pramaan) was accepted for pension A/c XX5511. Pension continues smoothly.", True),
        ("Electricity Board Notice: Your net-metering solar credit of Rs 840 has been adjusted in this month's bill. View bill in official app.", False),
        ("Dear Customer, your {bank} UPI Lite limit is Rs 2000. Top up only through your verified {bank} UPI app.", True),
        ("Swiggy Dineout: Flat 25% off on family dinner bookings this weekend! Reserve tables via Swiggy app. T&C apply.", False),
        ("Dear {bank} Customer, your credit card statement of Rs 11240 is generated. Minimum due Rs 562 by 08-04-26. Pay via official app.", True),
        ("UIDAI Update: Your Aadhaar address update request SRN 44556677 is under verification. Track status only on myaadhaar.uidai.gov.in.", False),
        ("Dear Customer, your {bank} account XX9944 received a suspicious debit block alert which our system automatically declined. Your funds are safe.", True),
        ("Paytm Official Notice: Your merchant soundbox monthly rental of Rs 125 will auto-deduct from settlement on 01-04-26 as per plan.", True),
        ("Dear {bank} Holder, your quarterly minimum average balance in A/c XX2266 is below Rs 5000. Maintain balance before month end to avoid charges.", True),
        ("Flipkart Pay Later Reminder: Your monthly bill of Rs 1450 is due on 05-04-26. Clear dues inside the official Flipkart app.", False),
        ("Dear Customer, your {bank} mobile banking PIN was reset successfully after branch biometric verification.", True),
        ("Telecom TRAI Notice: Commercial SMS headers now carry a suffix indicating transactional or promotional type. Stay informed.", False),
        ("Dear {bank} Customer, your loan foreclosure NOC document is ready for pickup at {city} retail asset branch.", True),
        ("Amazon Delivery: Your prepaid package was left with security guard as requested. Check photo proof inside Your Orders in Amazon app.", False),
        ("Dear Customer, your {bank} UPI AutoPay mandate for Rs 599 OTT pack is paused as per your request in app.", True),
        ("Indane LPG Safety Alert: Always check cylinder seal before accepting delivery. Official booking helpline is 7718955555.", False),
        ("Dear {bank} User, your PAN is successfully verified with A/c XX6644. Higher TDS will not be deducted on FD interest.", True),
        ("HDFC Bank Notice: Scheduled UPI server maintenance on Sunday 1:00 AM to 3:00 AM IST. Plan urgent payments accordingly.", True),
        ("SBI YONO Alert: Never download APK files from WhatsApp or SMS links. Update YONO only via Google Play Store.", True),
        ("Your {bank} debit card annual maintenance charge of Rs 236 (incl GST) will be debited next week as per tariff schedule.", True),
        ("Airtel Thanks Offer: Claim complimentary 1GB emergency data coupon inside the Airtel Thanks app. Valid for 24 hours.", False),
        ("Dear Customer, your {bank} Demat account holdings statement for March has been sent to your registered email ID.", True),
        ("Gas Pipeline Billing: Your bi-monthly PNG gas bill of Rs 920 is generated. Due date 29-03-26; pay via official BBPS app.", False),
        ("Dear {bank} Customer, your ATM card XX3399 was blocked after 3 incorrect PIN attempts. Reset PIN at branch or official app.", True),
        ("Delhivery Alert: Your return refund of Rs 1199 will be processed by the seller after quality check. Courier does not ask for OTP or bank PIN.", False),
        ("Dear Patron, your {bank} PPF account requires minimum Rs 500 deposit before 31st March to stay active.", True),
        ("Myntra Promo: Weekend flash deal! Extra 15% off on footwear. Browse safely at https://amzn.to/weekend-shoes.", False),
    ]
    for tpl, is_bank in en_hard_gen:
        add(tpl.format(bank=rng.choice(BANKS), merch=rng.choice(MERCHANTS), city=rng.choice(CITIES)), "en", bank_sender=is_bank)

    # --- Hinglish hard genuine (60 distinct messages) ---
    hinglish_hard_gen = [
        ("Priya grahak, aapke {bank} khaate XX1234 ka periodic KYC agle mahine due hai. Kripya apni nazdeeki {bank} branch jayein ya official app se update karein. OTP kabhi share na karein.", True),
        ("Zaroori soochana: RBI niyam ke anusar 30-04-26 se pehle apni {bank} branch mein re-KYC jama karein taki A/c XX5678 chalu rahe.", True),
        ("{bank} Suraksha Alert: Aapke anurodh par aapka Debit Card XX4411 temporary block kar diya gaya hai. Agar aapne nahi kiya to toll-free 1800-11-2211 par call karein.", True),
        ("Aapka {bank} Credit Card bill Rs 8450 teen din mein due hai. Late fee se bachne ke liye official {bank} app ya https://hdfcbank.com/pay se bharein.", True),
        ("EMI Reminder: Aapki {bank} loan ki Rs 14200 ki kist 05-04-26 ko auto-debit hogi. Bounce charge se bachne ke liye khaate mein balance rakhein.", True),
        ("Aapke bijli bill Rs 2140 ki aakhiri tarikh 28-03-26 hai. Late fee se bachne ke liye official bijli app ya BBPS se samay par jama karein.", False),
        ("Amazon Festive Sale! Kitchen saman par 40% tak chhoot sirf aaj. Official store par dekhein https://amzn.to/fest-deal-01.", False),
        ("Flipkart Big Savings: Electronics par extra Rs 500 discount! Offers dekhein https://fkrt.it/elec-sale-02 par.", False),
        ("Jio Reminder: Aapka prepaid plan aaj raat 11:59 baje khatam hoga. Bina rukawat 5G ke liye MyJio app ya https://jio.com/recharge se recharge karein.", False),
        ("Airtel Alert: Aapka postpaid bill Rs 599 do din overdue hai. Samay par Airtel Thanks app se payment karein taki outgoing seva chalu rahe.", False),
        ("{bank} Suraksha Salah: Refund ya cashback paane ke liye kabhi UPI PIN na dalein. Kisi bhi fraud ki shikayat 1930 par karein.", True),
        ("Aapke {bank} Credit Card ke 2450 reward points 31-03-26 ko expire honge. Inhe sirf official {bank} mobile app ke andar hi redeem karein.", True),
        ("Aapke FASTag ka balance kam hai (Rs 110). Toll plaza par blacklist hone se bachne ke liye apne bank app ya BBPS se recharge kar lein.", True),
        ("Aapka {bank} account XX8899 24 mahine se upyog na hone ke karan dormant ho gaya hai. Chalu karwane ke liye Aadhaar aur PAN lekar branch aayein.", True),
        ("Tata Play Alert: Aapka DTH balance Rs 18 bacha hai. Seva chalu rakhne ke liye aaj raat se pehle official Tata Play app se recharge karein.", False),
        ("BlueDart Update: Aapka parcel {city} mein deliver nahi ho saka kyunki ghar band tha. Official BlueDart app par naya samay chunein, koi charge nahi hai.", False),
        ("Aapki {bank} NetBanking password 5 din mein expire hoga. Kripya seedhe https://sbi.co.in par login karke password badlein.", True),
        ("IRCTC Soochana: Aapka waitlist ticket PNR 4412349876 auto-cancel ho gaya. Rs 780 ka refund 3 se 5 din mein apne aap khaate mein aa jayega.", False),
        ("Flipkart Return Alert: Aapka pickup aaj hoga. Refund apne aap bank khaate mein aata hai, refund ke liye kabhi UPI PIN nahi dalna hota.", False),
        ("BSES Bijli Soochana: Kal subah 11 se 1 baje tak {city} mein transformer repair ke karan bijli band rahegi, fir apne aap aa jayegi.", False),
        ("Aapke {bank} debit card XX6677 ki validity agle mahine khatam ho rahi hai. Naya card aapke registered pate par muft bhej diya jayega.", True),
        ("Vi Alert: Aapka aaj ka 90% data khatam ho gaya hai. Extra data pack ke liye Vi official app kholein.", False),
        ("Indane Gas Reminder: Aapki 5 saal ki LPG pipe safety jaanch due hai. IndianOil One app se authorized technician book karein.", False),
        ("EPFO Alert: Aapka PF transfer claim manzoor ho gaya hai. Passbook mein jald dikhega, iske liye koi OTP ya fee nahi lagti.", False),
        ("{bank} Alert: Bank kabhi bhi call ya SMS par OTP, CVV, ATM PIN ya AnyDesk app nahi maangta. Savdhan rahein.", True),
        ("Aapke {bank} card par galat PIN 3 baar dalne se card temporary block ho gaya hai. Official app ya branch se PIN reset karein.", True),
        ("Aapke {bank} khaate XX2266 mein minimum balance Rs 5000 se kam hai. Charge se bachne ke liye mahine ke ant se pehle balance rakhein.", True),
        ("SBI YONO Alert: WhatsApp ya SMS se koi APK file download na karein. YONO hamesha sirf Google Play Store se update karein.", True),
        ("HDFC Bank Notice: Ravivar raat 1 baje se 3 baje tak UPI server maintenance rahega. Zaroori payment pehle kar lein.", True),
        ("Aapke {bank} UPI collect request Rs 450 {merch} se samay samapt hone par apne aap cancel ho gayi. Koi paisa nahi kata.", True),
        ("Aapke {bank} ATM se fail hue Rs 1500 ka refund RBI niyam ke tahat apne aap A/c XX3322 mein jama kar diya gaya hai.", True),
        ("Zomato Gold membership kal Rs 149 mein renew hogi. Aap Zomato app settings mein kabhi bhi cancel kar sakte hain.", False),
        ("Swiggy Offer: Aaj raat grocery order par Rs 100 ki seedhi chhoot! Sirf Swiggy app par order karein.", False),
        ("Aapka {bank} Cheque No 002319 Rs 9000 signature mismatch ke karan return hua hai. Kripya {city} branch mein sampark karein.", True),
        ("Paytm Official Notice: Aapke merchant soundbox ka Rs 125 monthly rent 01-04-26 ko settlement se apne aap katega.", True),
        ("Aapka car insurance 02-04-26 ko samapt ho raha hai. Bina inspection ke renew karne ke liye apni insurance company ki official app kholein.", False),
        ("Aapke {bank} PPF khaate ko chalu rakhne ke liye 31 March se pehle kam se kam Rs 500 jama karna zaroori hai.", True),
        ("Airtel Fiber: Aaj raat 2 se 4 baje tak {city} mein network upgrade hoga. Thodi der internet band reh sakta hai.", False),
        ("Aapka {bank} PAN verification A/c XX6644 ke saath safal raha. FD byaaj par zyada TDS nahi katega.", True),
        ("UIDAI Soochana: Aapka Aadhaar address update request jaanch mein hai. Status sirf myaadhaar.uidai.gov.in par dekhein.", False),
        ("Myntra Weekend Deal: Footwear par extra 15% off! Official store par dekhein https://amzn.to/weekend-shoes.", False),
        ("Aapke {bank} khaate mein international card usage band hone se ek videshi transaction rok diya gaya. Aapka paisa surakshit hai.", True),
        ("Aapka {bank} standing instruction bijli bill Rs 1650 kam balance ke karan fail hua. Kripya BBPS se jama karein.", True),
        ("Income Tax Reminder: Agar PAN Aadhaar link nahi hai to sirf sarkari portal incometax.gov.in par check karein.", False),
        ("Aapka {bank} credit card statement Rs 11240 ban gaya hai. Minimum due Rs 562 tarikh 08-04-26 tak official app se bharein.", True),
        ("Flipkart Pay Later: Aapka Rs 1450 ka mahine ka bill 05-04-26 ko due hai. Flipkart app ke andar se bhugtan karein.", False),
        ("Aapke {bank} locker #412 ke liye nominee form DA-1 branch mein jama karna baki hai.", True),
        ("Delhivery COD Alert: Aapka Rs 899 ka parcel delivery ke liye nikla hai. Darwaze par hi cash ya official rider QR par pay karein.", False),
        ("Aapke {bank} debit card ka varshik shulk Rs 236 agle hafte niyam ke anusar kata jayega.", True),
        ("Airtel Thanks Offer: Apne Airtel Thanks app mein 1GB muft emergency data coupon claim karein.", False),
        ("PNG Gas Bill: Aapka do mahine ka gas bill Rs 920 ban gaya hai. 29-03-26 tak official BBPS app se bharein.", False),
        ("Aapke {bank} loan ka foreclosure NOC {city} branch mein taiyaar hai, aap aakar le sakte hain.", True),
        ("Aapke {bank} senior citizen Jeevan Pramaan patra swikaar kar liya gaya hai. Pension samay par aati rahegi.", True),
        ("Amazon Delivery: Aapka prepaid parcel guard ke paas rakh diya gaya hai. Photo Amazon app ke Your Orders mein dekhein.", False),
        ("Aapke {bank} account XX9944 par ek sandigdh debit prayas hamare system ne apne aap rok diya hai.", True),
        ("Aapke {bank} FD ka Form 16A TDS certificate official NetBanking mein download ke liye uplabdh hai.", True),
        ("Aapka {bank} auto-debit mandate Rs 499 broadband ke liye 24 ghante mein chalega. Band karne ke liye official bank app kholein.", True),
        ("Aapke {bank} UPI registration naye phone par shuru hua hai. Agar aapne nahi kiya to turant 1800-202-6161 par call karein.", True),
        ("Nagar Nigam {city}: Property tax par 10% chhoot ki aakhiri tarikh 31-03-26 hai. Sarkari counter ya portal par jama karein.", False),
        ("Aapka {bank} CKYC number CERSAI dwara verify ho gaya hai. Koi aur karwai zaroori nahi hai.", True),
    ]
    for tpl, is_bank in hinglish_hard_gen:
        add(tpl.format(bank=rng.choice(BANKS), merch=rng.choice(MERCHANTS), city=rng.choice(CITIES)), "hinglish", bank_sender=is_bank)

    # --- Hindi Devanagari hard genuine (60 distinct messages) ---
    hindi_hard_gen = [
        ("प्रिय ग्राहक, आपके {bank} खाते XX1234 का आवधिक केवाईसी अगले माह देय है। कृपया अपनी नजदीकी {bank} शाखा जाएं या आधिकारिक ऐप से अद्यतन करें। ओटीपी कभी साझा न करें।", True),
        ("महत्वपूर्ण सूचना: आरबीआई निर्देशानुसार 30-04-26 से पूर्व अपनी {bank} शाखा में केवाईसी दस्तावेज जमा करें ताकि खाता XX5678 सुचारु चलता रहे।", True),
        ("{bank} सुरक्षा अलर्ट: आपके अनुरोध पर आपका डेबिट कार्ड XX4411 अस्थायी रूप से ब्लॉक किया गया है। यदि आपने नहीं किया तो टोल-फ्री 1800-11-2211 पर कॉल करें।", True),
        ("आपके {bank} क्रेडिट कार्ड बिल 8450 रुपये की अंतिम तिथि 3 दिन बाद है। विलंब शुल्क से बचने हेतु आधिकारिक {bank} ऐप या https://hdfcbank.com/pay से भुगतान करें।", True),
        ("ईएमआई अनुस्मारक: आपके {bank} ऋण की 14200 रुपये की किस्त 05-04-26 को स्वतः कटेगी। पर्याप्त शेष राशि खाते XX3344 में बनाए रखें।", True),
        ("बिजली बिल सूचना: आपके 2140 रुपये के बिजली बिल की अंतिम तिथि 28-03-26 है। विलंब शुल्क से बचने के लिए आधिकारिक ऐप या बीबीपीएस से भुगतान करें।", False),
        ("अमेज़न फेस्टिव सेल! रसोई उपकरणों पर आज 40% तक छूट। आधिकारिक स्टोर पर देखें https://amzn.to/fest-deal-01।", False),
        ("फ्लिपकार्ट बचत दिवस: इलेक्ट्रॉनिक्स पर 500 रुपये अतिरिक्त छूट! ऑफर देखें https://fkrt.it/elec-sale-02 पर।", False),
        ("जियो अनुस्मारक: आपका प्रीपेड प्लान आज रात 11:59 बजे समाप्त होगा। निर्बाध 5जी सेवा के लिए माईजियो ऐप या https://jio.com/recharge से रिचार्ज करें।", False),
        ("एयरटेल अलर्ट: आपका 599 रुपये का पोस्टपेड बिल 2 दिन से बकाया है। सेवा जारी रखने के लिए कृपया एयरटेल थैंक्स ऐप में भुगतान करें।", False),
        ("{bank} धोखाधड़ी बचाव संदेश: रिफंड या कैशबैक पाने के लिए कभी यूपीआई पिन न डालें। किसी भी ठगी की सूचना तुरंत 1930 पर दें।", True),
        ("आपके {bank} क्रेडिट कार्ड के 2450 रिवॉर्ड पॉइंट 31-03-26 को समाप्त हो रहे हैं। इन्हें केवल आधिकारिक {bank} मोबाइल ऐप में ही भुनाएं।", True),
        ("आपके फास्टैग में शेष राशि कम (110 रुपये) है। टोल प्लाजा पर ब्लैकलिस्ट होने से बचने के लिए अपने बैंक ऐप या बीबीपीएस से रिचार्ज करें।", True),
        ("आपका {bank} खाता XX8899 24 माह से लेनदेन न होने के कारण निष्क्रिय हो गया है। पुनः सक्रिय करने हेतु आधार और पैन के साथ शाखा में पधारें।", True),
        ("टाटा प्ले सूचना: आपके डीटीएच खाते में केवल 18 रुपये शेष हैं। आज रात सेवा बंद होने से बचाने के लिए आधिकारिक टाटा प्ले ऐप से रिचार्ज करें।", False),
        ("ब्लूडार्ट सूचना: {city} में घर बंद होने के कारण पार्सल नहीं दिया जा सका। आधिकारिक ब्लूडार्ट ऐप में निःशुल्क नया समय चुनें।", False),
        ("आपका {bank} नेटबैंकिंग पासवर्ड 5 दिनों में समाप्त होगा। कृपया केवल आधिकारिक वेबसाइट https://sbi.co.in पर लॉगिन करके पासवर्ड बदलें।", True),
        ("आईआरसीटीसी सूचना: आपका प्रतीक्षा सूची टिकट पीएनआर 4412349876 स्वतः रद्द हो गया। 780 रुपये का रिफंड 3 से 5 कार्य दिवस में खाते में आ जाएगा।", False),
        ("फ्लिपकार्ट वापसी सूचना: आपका सामान आज लिया जाएगा। रिफंड स्वतः बैंक खाते में आता है, इसके लिए कभी यूपीआई पिन दर्ज न करें।", False),
        ("बिजली विभाग सूचना: कल सुबह 11 से 1 बजे तक {city} में ट्रांसफार्मर मरम्मत के कारण बिजली आपूर्ति बाधित रहेगी।", False),
        ("आपके {bank} डेबिट कार्ड XX6677 की अवधि अगले माह समाप्त हो रही है। नया कार्ड आपके पंजीकृत पते पर स्वतः निःशुल्क भेजा जाएगा।", True),
        ("वीआई अलर्ट: आपने अपने दैनिक 2जीबी डेटा का 90% उपयोग कर लिया है। अतिरिक्त डेटा के लिए आधिकारिक वीआई ऐप देखें।", False),
        ("इंडेन गैस सूचना: आपके एलपीजी पाइप की 5 वर्षीय सुरक्षा जांच देय है। इंडियनऑयल वन ऐप से अधिकृत कर्मी बुलाएं।", False),
        ("ईपीएफओ सूचना: आपका पीएफ स्थानांतरण दावा स्वीकृत हो गया है। इसके लिए किसी ओटीपी या शुल्क की आवश्यकता नहीं है।", False),
        ("{bank} चेतावनी: बैंक कभी भी फोन या एसएमएस पर ओटीपी, सीवीवी, एटीएम पिन या एनीडेस्क ऐप नहीं मांगता। सतर्क रहें।", True),
        ("3 बार गलत पिन डालने के कारण आपका {bank} एटीएम कार्ड अस्थायी रूप से ब्लॉक हुआ है। आधिकारिक ऐप या शाखा से पिन रीसेट करें।", True),
        ("आपके {bank} खाते XX2266 में न्यूनतम शेष 5000 रुपये से कम है। शुल्क से बचने हेतु माह समाप्त होने से पूर्व शेष राशि रखें।", True),
        ("एसबीआई योनो सूचना: व्हाट्सएप या एसएमएस से कोई एपीके फाइल डाउनलोड न करें। योनो केवल गूगल प्ले स्टोर से ही अपडेट करें।", True),
        ("एचडीएफसी बैंक सूचना: रविवार रात 1 से 3 बजे तक यूपीआई सर्वर रखरखाव कार्य रहेगा। कृपया आवश्यक भुगतान पूर्व में कर लें।", True),
        ("{merch} से आया 450 रुपये का {bank} यूपीआई कलेक्ट अनुरोध अवधि समाप्त होने पर स्वतः रद्द हो गया। कोई राशि नहीं कटी।", True),
        ("{city} एटीएम पर असफल निकासी के 1500 रुपये आरबीआई नियम के अनुसार स्वतः आपके {bank} खाते XX3322 में जमा हो गए हैं।", True),
        ("जोमैटो गोल्ड सदस्यता कल 149 रुपये में नवीनीकृत होगी। आप जोमैटो ऐप सेटिंग में कभी भी इसे बंद कर सकते हैं।", False),
        ("स्विगी ऑफर: आज रात किराना ऑर्डर पर 100 रुपये की सीधी छूट! केवल आधिकारिक स्विगी ऐप से ऑर्डर करें।", False),
        ("आपका {bank} चेक संख्या 002319 राशि 9000 रुपये हस्ताक्षर मिलान न होने से वापस हुआ है। कृपया {city} शाखा में संपर्क करें।", True),
        ("पेटीएम आधिकारिक सूचना: आपके मर्चेंट साउंडबॉक्स का 125 रुपये मासिक किराया 01-04-26 को निपटान से स्वतः कटेगा।", True),
        ("आपका वाहन बीमा 02-04-26 को समाप्त हो रहा है। कृपया अपनी बीमा कंपनी के आधिकारिक ऐप से समय पर नवीनीकरण करें।", False),
        ("आपके {bank} पीपीएफ खाते को सक्रिय रखने हेतु 31 मार्च से पहले न्यूनतम 500 रुपये जमा करना आवश्यक है।", True),
        ("एयरटेल फाइबर: आज रात 2 से 4 बजे तक {city} में नेटवर्क उन्नयन कार्य होगा। कुछ समय इंटरनेट बाधित रह सकता है।", False),
        ("आपके {bank} खाते XX6644 के साथ पैन सत्यापन सफल रहा। सावधि जमा ब्याज पर अतिरिक्त टीडीएस नहीं कटेगा।", True),
        ("यूआईडीएआई सूचना: आपका आधार पता अद्यतन अनुरोध जांच में है। स्थिति केवल myaadhaar.uidai.gov.in पर देखें।", False),
        ("मिंत्रा सप्ताहांत ऑफर: जूतों पर अतिरिक्त 15% छूट! आधिकारिक स्टोर पर देखें https://amzn.to/weekend-shoes।", False),
        ("आपके {bank} कार्ड पर अंतरराष्ट्रीय सेवा बंद होने के कारण एक विदेशी लेनदेन स्वतः रोका गया। आपकी राशि सुरक्षित है।", True),
        ("कम शेष के कारण बिजली बिल 1650 रुपये का {bank} ऑटो-डेबिट असफल रहा। कृपया बीबीपीएस से भुगतान करें।", True),
        ("आयकर विभाग सूचना: यदि पैन आधार से नहीं जुड़ा है तो केवल आधिकारिक पोर्टल incometax.gov.in पर जांच करें।", False),
        ("आपका {bank} क्रेडिट कार्ड विवरण 11240 रुपये का जारी हुआ है। न्यूनतम देय 562 रुपये 08-04-26 तक आधिकारिक ऐप से भरें।", True),
        ("फ्लिपकार्ट पे लेटर: आपका 1450 रुपये का मासिक बिल 05-04-26 को देय है। कृपया फ्लिपकार्ट ऐप में भुगतान करें।", False),
        ("आपके {bank} लॉकर 412 हेतु नॉमिनी फॉर्म डीए-1 शाखा में जमा करना शेष है।", True),
        ("डेल्हीवरी सूचना: आपका 899 रुपये का सीओडी पार्सल वितरण हेतु निकला है। केवल दरवाजे पर नकद या आधिकारिक ऐप क्यूआर पर भुगतान करें।", False),
        ("आपके {bank} डेबिट कार्ड का वार्षिक रखरखाव शुल्क 236 रुपये अगले सप्ताह नियमानुसार काटा जाएगा।", True),
        ("एयरटेल थैंक्स ऑफर: अपने एयरटेल थैंक्स ऐप में 1जीबी मुफ्त आपातकालीन डेटा कूपन प्राप्त करें।", False),
        ("पीएनजी गैस बिल: आपका दो माह का गैस बिल 920 रुपये जारी हुआ है। अंतिम तिथि 29-03-26 तक आधिकारिक बीबीपीएस ऐप से भरें।", False),
        ("आपके {bank} ऋण की समाप्ति एनओसी {city} शाखा में तैयार है, कृपया कार्यदिवस में प्राप्त कर लें।", True),
        ("आपका {bank} वरिष्ठ नागरिक जीवन प्रमाण पत्र स्वीकृत हो गया है। आपकी पेंशन नियमित रूप से जारी रहेगी।", True),
        ("अमेज़न डिलीवरी: आपका प्रीपेड पार्सल सुरक्षा कर्मी के पास रखा गया है। फोटो अमेज़न ऐप के ऑर्डर भाग में देखें।", False),
        ("आपके {bank} खाते XX9944 पर एक संदिग्ध डेबिट प्रयास हमारी सुरक्षा प्रणाली ने स्वतः रोक दिया है।", True),
        ("आपकी {bank} सावधि जमा का फॉर्म 16ए टीडीएस प्रमाणपत्र आधिकारिक नेटबैंकिंग में डाउनलोड हेतु उपलब्ध है।", True),
        ("आपके ब्रॉडबैंड हेतु 499 रुपये का {bank} ऑटो-डेबिट मैंडेट 24 घंटे में चलेगा। बदलाव के लिए आधिकारिक बैंक ऐप खोलें।", True),
        ("नए फोन पर आपका {bank} यूपीआई पंजीकरण शुरू हुआ है। यदि आपने नहीं किया तो तुरंत 1800-202-6161 पर कॉल करें।", True),
        ("नगर निगम {city}: संपत्ति कर पर 10% छूट की अंतिम तिथि 31-03-26 है। आधिकारिक काउंटर या पोर्टल पर जमा करें।", False),
        ("आपका {bank} सीकेवाईसी नंबर सीईआरएसएआई द्वारा सत्यापित हो गया है। किसी अतिरिक्त कार्यवाही की आवश्यकता नहीं है।", True),
    ]
    for tpl, is_bank in hindi_hard_gen:
        add(tpl.format(bank=rng.choice(BANKS), merch=rng.choice(MERCHANTS), city=rng.choice(CITIES)), "hi", bank_sender=is_bank)

    return _pick_unique_rows(rows, 200, rng)


def clean_and_deduplicate(raw_rows: List[Dict[str, object]]) -> Tuple[List[Dict[str, object]], int, int]:
    """Remove exact duplicates first, then near-duplicates (digits & URLs normalized)."""
    seen_exact = set()
    after_exact = []
    exact_removed = 0
    for r in raw_rows:
        key = (str(r["text"]).strip().lower(), int(r["label"]))
        if key in seen_exact:
            exact_removed += 1
            continue
        seen_exact.add(key)
        after_exact.append(r)

    seen_near = set()
    cleaned = []
    near_removed = 0
    for r in after_exact:
        norm = normalize_for_dedup(str(r["text"]))
        if norm in seen_near:
            near_removed += 1
            continue
        seen_near.add(norm)
        cleaned.append(r)

    return cleaned, exact_removed, near_removed


def group_aware_stratified_split(
    rows: List[Dict[str, object]],
    seed: int = SEED,
) -> Tuple[List[Dict[str, object]], List[Dict[str, object]], List[Dict[str, object]]]:
    """
    Stratified group-aware 70% train / 15% val / 15% test split.
    All rows sharing a normalized skeleton group stay in the SAME split (zero leakage).
    """
    rng = random.Random(seed)
    # Stratify by (label, difficulty, language) so train/val/test have balanced easy/hard & en/hi/hinglish!
    strata_groups: Dict[Tuple[int, str, str], Dict[str, List[Dict[str, object]]]] = defaultdict(lambda: defaultdict(list))
    for r in rows:
        stratum = (int(r["label"]), str(r["difficulty"]), str(r["language"]))
        grp = compute_skeleton_group(str(r["text"]), int(r["label"]), str(r["difficulty"]))
        strata_groups[stratum][grp].append(r)

    train: List[Dict[str, object]] = []
    val: List[Dict[str, object]] = []
    test: List[Dict[str, object]] = []

    for stratum in sorted(strata_groups.keys()):
        group_map = strata_groups[stratum]
        group_items = list(group_map.items())
        rng.shuffle(group_items)

        total_in_stratum = sum(len(g_rows) for _, g_rows in group_items)
        target_val = max(1, round(total_in_stratum * 0.15))
        target_test = max(1, round(total_in_stratum * 0.15))

        s_val: List[Dict[str, object]] = []
        s_test: List[Dict[str, object]] = []
        s_train: List[Dict[str, object]] = []

        for _, g_rows in group_items:
            if len(s_test) < target_test:
                s_test.extend(g_rows)
            elif len(s_val) < target_val:
                s_val.extend(g_rows)
            else:
                s_train.extend(g_rows)

        train.extend(s_train)
        val.extend(s_val)
        test.extend(s_test)

    rng.shuffle(train)
    rng.shuffle(val)
    rng.shuffle(test)

    # Verify zero group leakage across splits
    g_train = {compute_skeleton_group(str(r["text"]), int(r["label"]), str(r["difficulty"])) for r in train}
    g_val = {compute_skeleton_group(str(r["text"]), int(r["label"]), str(r["difficulty"])) for r in val}
    g_test = {compute_skeleton_group(str(r["text"]), int(r["label"]), str(r["difficulty"])) for r in test}
    assert g_train.isdisjoint(g_val), "Leakage detected between train and val!"
    assert g_train.isdisjoint(g_test), "Leakage detected between train and test!"
    assert g_val.isdisjoint(g_test), "Leakage detected between val and test!"

    return train, val, test


def write_csv(path: Path, rows: List[Dict[str, object]]) -> None:
    with path.open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=FIELDNAMES)
        writer.writeheader()
        for r in rows:
            writer.writerow({k: r[k] for k in FIELDNAMES})


def generate_datasheet(
    full_rows: List[Dict[str, object]],
    train_rows: List[Dict[str, object]],
    val_rows: List[Dict[str, object]],
    test_rows: List[Dict[str, object]],
    raw_count: int,
    exact_removed: int,
    near_removed: int,
) -> str:
    label_counts = Counter(int(r["label"]) for r in full_rows)
    lang_counts = Counter(str(r["language"]) for r in full_rows)
    diff_counts = Counter(str(r["difficulty"]) for r in full_rows)
    source_counts = Counter(str(r["source"]) for r in full_rows)
    scam_type_counts = Counter(str(r["scam_type"]) for r in full_rows if int(r["label"]) == 1)
    quadrant_counts = Counter((int(r["label"]), str(r["difficulty"])) for r in full_rows)
    lang_class_counts = Counter((str(r["language"]), int(r["label"])) for r in full_rows)

    def split_summary(name: str, split: List[Dict[str, object]]) -> str:
        n = len(split)
        scam = sum(1 for r in split if int(r["label"]) == 1)
        gen = n - scam
        hard = sum(1 for r in split if str(r["difficulty"]) == "hard")
        en = sum(1 for r in split if str(r["language"]) == "en")
        hi = sum(1 for r in split if str(r["language"]) == "hi")
        hg = sum(1 for r in split if str(r["language"]) == "hinglish")
        pct = 100.0 * n / len(full_rows)
        return f"| {name} | {n} ({pct:.1f}%) | {scam} | {gen} | {hard} | {en} / {hi} / {hg} |"

    lines = [
        "# VeriPay-AI Smishing Dataset Datasheet (`ml/data/smishing_dataset.csv`)",
        "",
        "> **IMPORTANT — SYNTHETIC DATA DISCLAIMER**: Every message in this dataset is **100% synthetic** (`source = synthetic`, `real = 0`). No real private user SMS logs, real personal names, real phone numbers, or real bank account numbers are included. All identifiers (`XX1234`, `9000010001`, `*.example`) are synthetic placeholders. **Evaluation metrics computed on this dataset do NOT represent real-world production accuracy** and must be re-validated on real, consented Indian SMS data before any production deployment.",
        "",
        "## 1. Dataset Summary Counts (Script-Generated)",
        "",
        f"- **Total Cleaned Messages**: `{len(full_rows)}`",
        f"- **Raw Candidate Pool Before Cleaning**: `{raw_count}`",
        f"- **Exact Duplicates Removed**: `{exact_removed}`",
        f"- **Near-Duplicates Removed (after digit & URL normalization)**: `{near_removed}`",
        f"- **Random Seed**: `{SEED}`",
        "",
        "### Class Distribution",
        "",
        "| Label | Meaning | Count | Share |",
        "| --- | --- | ---: | ---: |",
        f"| `1` | Scam / Smishing | {label_counts[1]} | {100.0 * label_counts[1] / len(full_rows):.1f}% |",
        f"| `0` | Genuine / Legitimate | {label_counts[0]} | {100.0 * label_counts[0] / len(full_rows):.1f}% |",
        "",
        "### Class x Difficulty Distribution",
        "",
        "| Quadrant | Count |",
        "| --- | ---: |",
        f"| Easy Scam (`label=1, difficulty=easy`) | {quadrant_counts[(1, 'easy')]} |",
        f"| Hard Scam (`label=1, difficulty=hard`) | {quadrant_counts[(1, 'hard')]} |",
        f"| Easy Genuine (`label=0, difficulty=easy`) | {quadrant_counts[(0, 'easy')]} |",
        f"| Hard Genuine (`label=0, difficulty=hard`) | {quadrant_counts[(0, 'hard')]} |",
        "",
        "### Language Distribution",
        "",
        "| Language | Total | Scam (`1`) | Genuine (`0`) |",
        "| --- | ---: | ---: | ---: |",
        f"| English (`en`) | {lang_counts['en']} | {lang_class_counts[('en', 1)]} | {lang_class_counts[('en', 0)]} |",
        f"| Hindi Devanagari (`hi`) | {lang_counts['hi']} | {lang_class_counts[('hi', 1)]} | {lang_class_counts[('hi', 0)]} |",
        f"| Hinglish (`hinglish`) | {lang_counts['hinglish']} | {lang_class_counts[('hinglish', 1)]} | {lang_class_counts[('hinglish', 0)]} |",
        "",
        "### Source Provenance",
        "",
        "| Source | Count |",
        "| --- | ---: |",
        f"| `synthetic` | {source_counts['synthetic']} |",
        f"| `real` | {source_counts['real']} |",
        "",
        "### Scam Type Distribution (`label = 1`)",
        "",
        "| `scam_type` | Count |",
        "| --- | ---: |",
    ]
    for stype in ["fake_kyc", "prize_lottery", "bank_impersonation", "short_link", "otp_phishing", "refund_collect", "other"]:
        lines.append(f"| `{stype}` | {scam_type_counts[stype]} |")

    lines.extend([
        "",
        "### Split Sizes (Stratified, Group-Aware, `random_state = 42`)",
        "",
        "| Split | Rows (% of total) | Scam (`1`) | Genuine (`0`) | Hard Subset | Lang (`en / hi / hinglish`) |",
        "| --- | ---: | ---: | ---: | ---: | ---: |",
        split_summary("`train.csv`", train_rows),
        split_summary("`val.csv`", val_rows),
        split_summary("`test.csv`", test_rows),
        "",
        "## 2. Schema",
        "",
        "Columns in `smishing_dataset.csv`, `train.csv`, `val.csv`, and `test.csv`:",
        "`id, text, sender, label, language, source, scam_type, difficulty`.",
        "",
        "## 3. Generation Method",
        "",
        "All messages were programmatically crafted in `ml/data/generate_dataset.py` using distinct phrasing patterns across Indian UPI, banking, telecom, utility, and e-commerce scenarios:",
        "- **Easy Scams**: explicit fake KYC expiry threats, lottery/prize jackpots, obvious short links (`bit.ly`, `tinyurl.com`, `b1t.ly`), and direct OTP/PIN/CVV demands.",
        "- **Hard Scams**: polite customer-care wording without links, lookalike bank branding (`SBl`, `HDFC-KYC`, `lCICI`), UPI Collect refund lures, subtle Hindi/Hinglish social engineering, and a subset of scams using DLT-looking headers (`VM-KYCUPD`, `AD-SBIALR`, `JK-RFDUPI`).",
        "- **Easy Genuine**: standard Indian bank UPI/IMPS/NEFT credit and debit alerts, genuine OTP warnings, and routine service alerts.",
        "- **Hard Genuine**: legitimate bank periodic KYC reminders (directing to branch/official app), genuine security alerts containing words like `urgent`, `blocked`, `OTP`, or official bank URLs, registered promotional SMS with short links (`amzn.to`, `fkrt.it`, `jio.com`), delivery failures, telecom expiry notices, and electricity/EMI reminders.",
        "",
        "## 4. Cleaning & Anti-Leakage Splitting Steps",
        "",
        "1. **Exact Deduplication**: lowercased `(text, label)` duplicates are removed.",
        "2. **Near-Duplicate Deduplication**: all URLs are replaced with `<url>` and all digits with `<num>`, punctuation is stripped, and normalized duplicates are removed.",
        "3. **Group-Aware Stratified Splitting (`random_state=42`)**: messages are grouped by their normalized content skeleton so any near-duplicate phrasing family stays strictly inside one split (70% train / 15% val / 15% test), stratified across `(label, difficulty, language)` with programmatic zero-overlap assertions.",
        "",
        "## 5. Known Biases & Limitations",
        "",
        "- **100% Synthetic Distribution**: Template-authored synthetic SMS messages have cleaner grammar and less noisy telecom truncation than live carrier SMS inboxes. Real-world precision and recall will be lower on unseen scam campaigns.",
        "- **Balanced Class Prior (50/50)**: Real user SMS inboxes are heavily imbalanced (mostly genuine messages, small fraction of smishing). Threshold calibration on real traffic should prioritize controlling false positives alongside high scam recall.",
        "- **Regional Language Coverage**: Only English, Hindi (Devanagari), and Hinglish are represented; other Indian regional scripts (Marathi, Tamil, Telugu, Bengali, Gujarati, Kannada) are not covered.",
        "- **Text-Only Model Scope**: The classifier trained from this dataset uses message text only (excluding sender headers) so comparisons against `SecurityParsers` DLT/sender rules stay clean.",
        "- **Evolving Adversaries**: New scam themes (e.g., digital arrest, courier impersonation variants, newly registered domains) require ongoing real-data collection and retraining.",
        "",
    ])
    return "\n".join(lines)


def main() -> None:
    rng = random.Random(SEED)
    easy_scams = build_easy_scams(rng)
    hard_scams = build_hard_scams(rng)
    easy_genuine = build_easy_genuine(rng)
    hard_genuine = build_hard_genuine(rng)

    raw_rows = easy_scams + hard_scams + easy_genuine + hard_genuine

    # Intentionally append a small reproducible sample of exact & near-duplicate variants
    # before cleaning so deduplication logic is actively exercised and reported transparently.
    sample_exact_dups = [dict(raw_rows[i]) for i in range(0, 24, 3)]  # 8 exact duplicates
    sample_near_dups = []
    for idx in range(1, 30, 3):  # 10 near-duplicates differing only in standalone digits
        dup = dict(raw_rows[idx])
        dup["text"] = re.sub(r"\b\d+\b", "9999", str(dup["text"]))
        sample_near_dups.append(dup)
    raw_rows_with_dups = raw_rows + sample_exact_dups + sample_near_dups

    cleaned_rows, exact_removed, near_removed = clean_and_deduplicate(raw_rows_with_dups)

    # Stable deterministic ordering & IDs
    rng.shuffle(cleaned_rows)
    for idx, row in enumerate(cleaned_rows, start=1):
        row["id"] = f"SMS_{idx:04d}"

    train_rows, val_rows, test_rows = group_aware_stratified_split(cleaned_rows, seed=SEED)

    DATA_DIR.mkdir(parents=True, exist_ok=True)
    write_csv(RAW_CSV_PATH, cleaned_rows)
    write_csv(TRAIN_CSV_PATH, train_rows)
    write_csv(VAL_CSV_PATH, val_rows)
    write_csv(TEST_CSV_PATH, test_rows)

    datasheet = generate_datasheet(
        full_rows=cleaned_rows,
        train_rows=train_rows,
        val_rows=val_rows,
        test_rows=test_rows,
        raw_count=len(raw_rows_with_dups),
        exact_removed=exact_removed,
        near_removed=near_removed,
    )
    DATASHEET_PATH.write_text(datasheet, encoding="utf-8")

    print(f"[DATASET] Raw candidates: {len(raw_rows_with_dups)}")
    print(f"[DATASET] Exact duplicates removed: {exact_removed}")
    print(f"[DATASET] Near-duplicates removed: {near_removed}")
    print(f"[DATASET] Final cleaned dataset: {len(cleaned_rows)} rows -> {RAW_CSV_PATH}")
    print(f"[DATASET] Splits (group-aware, seed={SEED}): train={len(train_rows)}, val={len(val_rows)}, test={len(test_rows)}")
    print(f"[DATASET] Datasheet written -> {DATASHEET_PATH}")


if __name__ == "__main__":
    main()
