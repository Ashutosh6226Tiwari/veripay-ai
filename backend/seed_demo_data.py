"""Seed realistic Indian UPI bank alerts and scam VPAs into SQLite."""

from __future__ import annotations

from datetime import datetime, timezone

from database.db import get_connection, init_db


def seed_demo_data() -> None:
    init_db()
    now = datetime.now(timezone.utc).isoformat()

    sample_alerts = [
        (
            "412345678901",
            500.0,
            "VM-SBIUPI",
            "Ramesh Kumar",
            "Rs. 500.00 credited to a/c XX1234 via UPI Ref No 412345678901 from Ramesh Kumar -SBI",
            now,
        ),
        (
            "412345678902",
            240.0,
            "AD-HDFCBK",
            "Sunita Devi",
            "INR 240.00 credited to A/c XX8821 via UPI Ref 412345678902 (Sunita Devi) -HDFC Bank",
            now,
        ),
        (
            "412345678903",
            1250.0,
            "JD-ICICIB",
            "Vikram Singh",
            "Rs 1250.00 credited via UPI Ref No 412345678903 from Vikram Singh -ICICI Bank",
            now,
        ),
        (
            "412345678904",
            85.0,
            "AX-AXISBK",
            "Ananya Verma",
            "Rs. 85.00 received via UPI Ref 412345678904 in your Axis Bank a/c",
            now,
        ),
        (
            "412345678905",
            750.0,
            "VM-PYTMUP",
            "Mohit Traders",
            "Rs 750.00 credited via UPI Ref 412345678905 from Mohit Traders -Paytm Payments",
            now,
        ),
    ]

    sample_scam_vpas = [
        ("refund@okaxis", 142, "Fake Refund Collect", now),
        ("kycupdate@ybl", 118, "Fake Bank KYC", now),
        ("lotteryclaim@paytm", 95, "Lottery / Cashback Fraud", now),
        ("sbibankhelp@oksbi", 89, "Impersonated Customer Care", now),
        ("electricitybill@ybl", 76, "Power Disconnection Scam", now),
        ("cashbackwin@okicici", 64, "Fake Reward Collect", now),
        ("customercare99@okhdfcbank", 58, "Fake Helpline VPA", now),
        ("pmkisanclaim@upi", 51, "Fake Govt Subsidy", now),
        ("fastagrefund@axl", 47, "FASTag Refund Trap", now),
        ("airtelkyc@ibl", 39, "SIM Block KYC Scam", now),
    ]

    with get_connection() as conn:
        conn.executemany(
            """
            INSERT OR IGNORE INTO bank_alerts
                (utr_number, amount, sender_header, payer_name, raw_text, received_at)
            VALUES (?, ?, ?, ?, ?, ?)
            """,
            sample_alerts,
        )
        conn.executemany(
            """
            INSERT OR IGNORE INTO scam_vpas (vpa, report_count, category, last_reported)
            VALUES (?, ?, ?, ?)
            """,
            sample_scam_vpas,
        )


if __name__ == "__main__":
    seed_demo_data()
    print("Seeded 5 sample bank_alerts and 10 sample scam_vpas into veripay_backend.db")
