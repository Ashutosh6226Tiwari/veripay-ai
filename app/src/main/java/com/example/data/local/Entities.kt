package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "bank_alerts",
    indices = [Index(value = ["utrNumber"], unique = true)]
)
data class BankAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val utrNumber: String,
    val amount: Double,
    val senderHeader: String,
    val payerName: String,
    val rawText: String,
    val receivedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "scam_vpas")
data class ScamVpaEntity(
    @PrimaryKey val vpa: String,
    val reportCount: Int,
    val category: String,
    val lastReported: Long = System.currentTimeMillis()
)

@Entity(tableName = "risk_events")
data class RiskEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventType: String,
    val riskScore: Int,
    val riskLevel: String,
    val hindiWarning: String,
    val englishWarning: String,
    val latencyMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)
