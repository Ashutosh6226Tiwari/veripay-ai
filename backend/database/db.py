"""SQLite persistence layer for the VeriPay-AI FastAPI backend."""

from __future__ import annotations

import sqlite3
from contextlib import contextmanager
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, Generator, List, Optional

DB_PATH = Path(__file__).resolve().parent / "veripay_backend.db"


@contextmanager
def get_connection() -> Generator[sqlite3.Connection, None, None]:
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    try:
        yield conn
        conn.commit()
    finally:
        conn.close()


def init_db() -> None:
    with get_connection() as conn:
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS bank_alerts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                utr_number TEXT UNIQUE NOT NULL,
                amount REAL NOT NULL,
                sender_header TEXT NOT NULL,
                payer_name TEXT NOT NULL DEFAULT 'UPI Customer',
                raw_text TEXT NOT NULL,
                received_at TEXT NOT NULL
            )
            """
        )
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS scam_vpas (
                vpa TEXT PRIMARY KEY,
                report_count INTEGER NOT NULL DEFAULT 1,
                category TEXT NOT NULL,
                last_reported TEXT NOT NULL
            )
            """
        )
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS risk_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_type TEXT NOT NULL,
                risk_score INTEGER NOT NULL,
                risk_level TEXT NOT NULL,
                hindi_warning TEXT NOT NULL,
                english_warning TEXT NOT NULL,
                latency_ms INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL
            )
            """
        )


def _now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def insert_bank_alert(
    utr_number: str,
    amount: float,
    sender_header: str,
    raw_text: str,
    payer_name: str = "UPI Customer",
) -> None:
    with get_connection() as conn:
        conn.execute(
            """
            INSERT OR REPLACE INTO bank_alerts
                (utr_number, amount, sender_header, payer_name, raw_text, received_at)
            VALUES (?, ?, ?, ?, ?, ?)
            """,
            (utr_number, float(amount), sender_header, payer_name, raw_text, _now_iso()),
        )


def find_bank_alert_by_utr(utr_number: str) -> Optional[Dict[str, Any]]:
    with get_connection() as conn:
        row = conn.execute(
            "SELECT * FROM bank_alerts WHERE utr_number = ? LIMIT 1",
            (utr_number,),
        ).fetchone()
        return dict(row) if row else None


def list_bank_alerts(limit: int = 50) -> List[Dict[str, Any]]:
    with get_connection() as conn:
        rows = conn.execute(
            "SELECT * FROM bank_alerts ORDER BY id DESC LIMIT ?",
            (limit,),
        ).fetchall()
        return [dict(r) for r in rows]


def find_scam_vpa(vpa: str) -> Optional[Dict[str, Any]]:
    if not vpa or not vpa.strip():
        return None
    with get_connection() as conn:
        row = conn.execute(
            "SELECT * FROM scam_vpas WHERE LOWER(vpa) = LOWER(?) LIMIT 1",
            (vpa.strip(),),
        ).fetchone()
        return dict(row) if row else None


def upsert_scam_vpa(vpa: str, category: str = "User Reported Scam") -> Dict[str, Any]:
    normalized = vpa.strip().lower()
    existing = find_scam_vpa(normalized)
    count = (existing["report_count"] + 1) if existing else 1
    cat = existing["category"] if existing else category
    now = _now_iso()
    with get_connection() as conn:
        conn.execute(
            """
            INSERT OR REPLACE INTO scam_vpas (vpa, report_count, category, last_reported)
            VALUES (?, ?, ?, ?)
            """,
            (normalized, count, cat, now),
        )
    return {"vpa": normalized, "report_count": count, "category": cat, "last_reported": now}


def log_risk_event(
    event_type: str,
    risk_score: int,
    risk_level: str,
    hindi_warning: str,
    english_warning: str,
    latency_ms: int = 0,
) -> None:
    with get_connection() as conn:
        conn.execute(
            """
            INSERT INTO risk_events
                (event_type, risk_score, risk_level, hindi_warning, english_warning, latency_ms, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            (event_type, int(risk_score), risk_level, hindi_warning, english_warning, int(latency_ms), _now_iso()),
        )


def get_summary_counts() -> Dict[str, int]:
    with get_connection() as conn:
        alerts = conn.execute("SELECT COUNT(*) FROM bank_alerts").fetchone()[0]
        vpas = conn.execute("SELECT COUNT(*) FROM scam_vpas").fetchone()[0]
        events = conn.execute("SELECT COUNT(*) FROM risk_events").fetchone()[0]
        threats = conn.execute(
            "SELECT COUNT(*) FROM risk_events WHERE risk_level IN ('CRITICAL', 'MEDIUM')"
        ).fetchone()[0]
    return {
        "bank_alerts": alerts,
        "scam_vpas": vpas,
        "risk_events": events,
        "threats_caught": threats,
    }
