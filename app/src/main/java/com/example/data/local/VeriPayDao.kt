package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VeriPayDao {
    // Bank Alerts (Verified UTR Ledger)
    @Query("SELECT * FROM bank_alerts ORDER BY receivedAt DESC LIMIT 50")
    fun observeBankAlerts(): Flow<List<BankAlertEntity>>

    @Query("SELECT * FROM bank_alerts ORDER BY receivedAt DESC LIMIT 20")
    suspend fun getRecentBankAlertsOnce(): List<BankAlertEntity>

    @Query("SELECT * FROM bank_alerts WHERE utrNumber = :utr LIMIT 1")
    suspend fun findBankAlertByUtr(utr: String): BankAlertEntity?

    @Query("SELECT COUNT(*) FROM bank_alerts")
    suspend fun countBankAlerts(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBankAlert(alert: BankAlertEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBankAlerts(alerts: List<BankAlertEntity>)

    // Scam VPAs Registry
    @Query("SELECT * FROM scam_vpas ORDER BY reportCount DESC, lastReported DESC")
    fun observeScamVpas(): Flow<List<ScamVpaEntity>>

    @Query("SELECT * FROM scam_vpas WHERE LOWER(vpa) = LOWER(:vpa) LIMIT 1")
    suspend fun findScamVpa(vpa: String): ScamVpaEntity?

    @Query("SELECT COUNT(*) FROM scam_vpas")
    suspend fun countScamVpas(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScamVpa(vpa: ScamVpaEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertScamVpas(vpas: List<ScamVpaEntity>)

    // Risk Audit Events
    @Query("SELECT * FROM risk_events ORDER BY createdAt DESC LIMIT 60")
    fun observeRiskEvents(): Flow<List<RiskEventEntity>>

    @Query("SELECT COUNT(*) FROM risk_events")
    suspend fun countRiskEvents(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRiskEvent(event: RiskEventEntity): Long
}
