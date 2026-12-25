package com.example.mishkat.data.audit

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.google.gson.Gson

/**
 * Completely isolated SQLite store (`mishkat_audit_store.db`) for admin audit reports,
 * narrator identity review decisions, safe repair proposals, pre-repair backups, and undo logs.
 *
 * NEVER modifies `mishkat_user_data.db` or the read-only hadith assets in `assets/data/`.
 */
class AuditStorage private constructor(
    context: Context,
    dbName: String = DB_NAME
) : SQLiteOpenHelper(context.applicationContext, dbName, null, DB_VERSION) {

    private val gson = Gson()
    private val lock = Any()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS audit_snapshots (
                snapshot_id TEXT PRIMARY KEY,
                generated_at INTEGER NOT NULL,
                total_records INTEGER NOT NULL,
                total_issues INTEGER NOT NULL,
                critical_count INTEGER NOT NULL,
                high_count INTEGER NOT NULL,
                unique_narrators INTEGER NOT NULL,
                duplicate_clusters INTEGER NOT NULL,
                summary_json TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS narrator_decisions (
                candidate_id TEXT PRIMARY KEY,
                name_a TEXT NOT NULL,
                name_b TEXT NOT NULL,
                status TEXT NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS repair_proposals (
                proposal_id TEXT PRIMARY KEY,
                target_type TEXT NOT NULL,
                target_uid TEXT NOT NULL,
                field_name TEXT NOT NULL,
                current_value TEXT NOT NULL,
                proposed_value TEXT NOT NULL,
                reason_ar TEXT NOT NULL,
                source_basis TEXT NOT NULL,
                severity TEXT NOT NULL,
                status TEXT NOT NULL,
                backup_value TEXT,
                original_hash TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS audit_history_log (
                entry_id TEXT PRIMARY KEY,
                action TEXT NOT NULL,
                target_id TEXT NOT NULL,
                previous_value TEXT NOT NULL,
                new_value TEXT NOT NULL,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS repair_backups (
                backup_id TEXT PRIMARY KEY,
                proposal_id TEXT NOT NULL,
                target_uid TEXT NOT NULL,
                field_name TEXT NOT NULL,
                original_value TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
        runCatching { db.execSQL("ALTER TABLE repair_proposals ADD COLUMN original_hash TEXT NOT NULL DEFAULT ''") }
    }

    fun saveSnapshot(snapshot: AuditReportSnapshot) = synchronized(lock) {
        val db = writableDatabase
        val compact = snapshot.copy(
            // Keep persisted snapshot light by capping embedded issue/drilldown blobs
            issues = snapshot.issues.take(400),
            drilldownUids = snapshot.drilldownUids.mapValues { it.value.take(200) },
            duplicateClusters = snapshot.duplicateClusters.take(60)
        )
        val cv = ContentValues().apply {
            put("snapshot_id", snapshot.snapshotId)
            put("generated_at", snapshot.generatedAtMs)
            put("total_records", snapshot.inventory.totalRecords)
            put("total_issues", snapshot.issues.size)
            put("critical_count", snapshot.severityCounts[AuditSeverity.CRITICAL] ?: 0)
            put("high_count", snapshot.severityCounts[AuditSeverity.HIGH] ?: 0)
            put("unique_narrators", snapshot.narrators.uniqueCanonicalNarrators)
            put("duplicate_clusters", snapshot.duplicateClusters.size)
            put("summary_json", gson.toJson(compact))
        }
        db.insertWithOnConflict("audit_snapshots", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getLatestSnapshots(limit: Int = 5): List<AuditReportSnapshot> = synchronized(lock) {
        val list = ArrayList<AuditReportSnapshot>()
        readableDatabase.rawQuery(
            "SELECT summary_json FROM audit_snapshots ORDER BY generated_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                runCatching {
                    gson.fromJson(c.getString(0), AuditReportSnapshot::class.java)
                }.getOrNull()?.let { list.add(it) }
            }
        }
        list
    }

    fun compareWithPrevious(current: AuditReportSnapshot): AuditDiffSummary? {
        val history = getLatestSnapshots(limit = 5)
        val previous = history.firstOrNull { it.snapshotId != current.snapshotId } ?: return null
        val issuesDelta = current.issues.size - previous.issues.size
        val critDelta = (current.severityCounts[AuditSeverity.CRITICAL] ?: 0) -
            (previous.severityCounts[AuditSeverity.CRITICAL] ?: 0)
        val highDelta = (current.severityCounts[AuditSeverity.HIGH] ?: 0) -
            (previous.severityCounts[AuditSeverity.HIGH] ?: 0)
        val trend = when {
            critDelta < 0 || (critDelta == 0 && issuesDelta < 0) -> "تحسّن في الجودة"
            critDelta > 0 || issuesDelta > 0 -> "تراجع يحتاج مراجعة"
            else -> "مستقرة"
        }
        return AuditDiffSummary(
            previousSnapshotId = previous.snapshotId,
            previousTimestampMs = previous.generatedAtMs,
            totalRecordsDelta = current.inventory.totalRecords - previous.inventory.totalRecords,
            issuesDelta = issuesDelta,
            criticalDelta = critDelta,
            highDelta = highDelta,
            uniqueNarratorsDelta = current.narrators.uniqueCanonicalNarrators -
                previous.narrators.uniqueCanonicalNarrators,
            duplicateClustersDelta = current.duplicateClusters.size - previous.duplicateClusters.size,
            datasetChanged = current.datasetFingerprint.isNotBlank() &&
                previous.datasetFingerprint.isNotBlank() &&
                current.datasetFingerprint != previous.datasetFingerprint,
            qualityTrendAr = trend
        )
    }

    fun saveNarratorDecision(
        candidateId: String,
        nameA: String,
        nameB: String,
        status: String,
        note: String = ""
    ) = synchronized(lock) {
        val now = System.currentTimeMillis()
        val prevStatus = getNarratorDecisions()[candidateId] ?: "pending"
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("candidate_id", candidateId)
                put("name_a", nameA)
                put("name_b", nameB)
                put("status", status)
                put("note", note)
                put("updated_at", now)
            }
            db.insertWithOnConflict("narrator_decisions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            appendHistoryLocked(db, "narrator_decision", candidateId, prevStatus, "$status ($nameA <-> $nameB)", now)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getNarratorDecisions(): Map<String, String> = synchronized(lock) {
        val map = HashMap<String, String>()
        readableDatabase.rawQuery("SELECT candidate_id, status FROM narrator_decisions", null).use { c ->
            while (c.moveToNext()) {
                map[c.getString(0)] = c.getString(1)
            }
        }
        map
    }

    fun upsertProposals(proposals: List<SafeRepairProposal>) = synchronized(lock) {
        if (proposals.isEmpty()) return@synchronized
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (p in proposals) {
                val cv = ContentValues().apply {
                    put("proposal_id", p.proposalId)
                    put("target_type", p.targetType)
                    put("target_uid", p.targetUid)
                    put("field_name", p.fieldName)
                    put("current_value", p.currentValue)
                    put("proposed_value", p.proposedValue)
                    put("reason_ar", p.reasonAr)
                    put("source_basis", p.sourceBasis)
                    put("severity", p.severity.name)
                    put("status", p.status)
                    put("original_hash", p.originalHash.ifBlank { sha256Short(p.currentValue) })
                    put("updated_at", p.updatedAt)
                }
                db.insertWithOnConflict("repair_proposals", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getProposals(): List<SafeRepairProposal> = synchronized(lock) {
        val rawList = ArrayList<SafeRepairProposal>()
        readableDatabase.rawQuery(
            "SELECT proposal_id, target_type, target_uid, field_name, current_value, proposed_value, reason_ar, source_basis, severity, status, original_hash, updated_at FROM repair_proposals ORDER BY updated_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                rawList.add(
                    SafeRepairProposal(
                        proposalId = c.getString(0),
                        targetType = c.getString(1),
                        targetUid = c.getString(2),
                        fieldName = c.getString(3),
                        currentValue = c.getString(4),
                        proposedValue = c.getString(5),
                        reasonAr = c.getString(6),
                        sourceBasis = c.getString(7),
                        severity = runCatching { AuditSeverity.valueOf(c.getString(8)) }.getOrDefault(AuditSeverity.MEDIUM),
                        status = c.getString(9),
                        originalHash = c.getString(10),
                        updatedAt = c.getLong(11)
                    )
                )
            }
        }
        // Detect conflicts: >=2 non-rejected/non-reverted proposals targeting same (uid, field)
        val activeKeys = rawList
            .filter { it.status !in setOf("rejected", "reverted") }
            .groupBy { "${it.targetUid}::${it.fieldName}" }
            .filterValues { it.size > 1 }
            .keys
        rawList.map { p ->
            val conflict = "${p.targetUid}::${p.fieldName}" in activeKeys && p.status !in setOf("rejected", "reverted")
            if (conflict) p.copy(hasConflict = true) else p
        }
    }

    /**
     * Approves a safe repair proposal by:
     *  1. Checking optional [expectedCurrentHash] to block stale proposals if the source record changed.
     *  2. Creating a pre-repair backup record first.
     *  3. Writing an append-only audit log entry supporting undo (`reverted`).
     * Original hadith assets remain strictly untouched.
     */
    fun updateProposalStatusWithBackup(
        proposalId: String,
        newStatus: String,
        expectedCurrentValue: String? = null
    ): Boolean = synchronized(lock) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            var oldStatus = "new"
            var targetUid = ""
            var fieldName = ""
            var currentVal = ""
            var savedHash = ""
            db.rawQuery(
                "SELECT status, target_uid, field_name, current_value, original_hash FROM repair_proposals WHERE proposal_id = ?",
                arrayOf(proposalId)
            ).use { c ->
                if (!c.moveToFirst()) return false
                oldStatus = c.getString(0)
                targetUid = c.getString(1)
                fieldName = c.getString(2)
                currentVal = c.getString(3)
                savedHash = c.getString(4)
            }

            // Guard: prevent approving outdated/stale proposals if source value diverged
            if (newStatus == "approved" && expectedCurrentValue != null) {
                val liveHash = sha256Short(expectedCurrentValue)
                if (savedHash.isNotBlank() && savedHash != liveHash) {
                    appendHistoryLocked(db, "repair_blocked_stale", proposalId, oldStatus, "stale_hash_mismatch", now)
                    db.setTransactionSuccessful()
                    return false
                }
            }

            if (newStatus == "approved") {
                val bcv = ContentValues().apply {
                    put("backup_id", "bkp_${proposalId}_$now")
                    put("proposal_id", proposalId)
                    put("target_uid", targetUid)
                    put("field_name", fieldName)
                    put("original_value", currentVal)
                    put("created_at", now)
                }
                db.insertWithOnConflict("repair_backups", null, bcv, SQLiteDatabase.CONFLICT_REPLACE)
            }

            val cv = ContentValues().apply {
                put("status", newStatus)
                put("backup_value", currentVal)
                put("updated_at", now)
            }
            db.update("repair_proposals", cv, "proposal_id = ?", arrayOf(proposalId))
            appendHistoryLocked(db, "repair_proposal_$newStatus", proposalId, oldStatus, newStatus, now)
            db.setTransactionSuccessful()
            true
        } finally {
            db.endTransaction()
        }
    }

    fun batchUpdateProposalStatus(proposalIds: List<String>, newStatus: String): Int {
        var updated = 0
        for (id in proposalIds) {
            if (updateProposalStatusWithBackup(id, newStatus)) updated++
        }
        return updated
    }

    fun exportRepairLogJson(): String = synchronized(lock) {
        gson.toJson(
            mapOf(
                "proposals" to getProposals(),
                "history" to getHistoryLog(250)
            )
        )
    }

    fun getHistoryLog(limit: Int = 100): List<AuditHistoryEntry> = synchronized(lock) {
        val list = ArrayList<AuditHistoryEntry>()
        readableDatabase.rawQuery(
            "SELECT entry_id, action, target_id, previous_value, new_value, timestamp FROM audit_history_log ORDER BY timestamp DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    AuditHistoryEntry(
                        entryId = c.getString(0),
                        action = c.getString(1),
                        targetId = c.getString(2),
                        previousValue = c.getString(3),
                        newValue = c.getString(4),
                        timestamp = c.getLong(5)
                    )
                )
            }
        }
        list
    }

    fun hasBackupForProposal(proposalId: String): Boolean = synchronized(lock) {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM repair_backups WHERE proposal_id = ?",
            arrayOf(proposalId)
        ).use { c ->
            c.moveToFirst() && c.getInt(0) > 0
        }
    }

    private fun appendHistoryLocked(
        db: SQLiteDatabase,
        action: String,
        targetId: String,
        prev: String,
        next: String,
        timestamp: Long
    ) {
        val cv = ContentValues().apply {
            put("entry_id", "log_${timestamp}_${targetId.hashCode().toUInt()}")
            put("action", action)
            put("target_id", targetId)
            put("previous_value", prev)
            put("new_value", next)
            put("timestamp", timestamp)
        }
        db.insert("audit_history_log", null, cv)
    }

    companion object {
        const val DB_NAME = "mishkat_audit_store.db"
        private const val DB_VERSION = 2

        @Volatile private var instance: AuditStorage? = null

        fun getInstance(context: Context): AuditStorage {
            val app = context.applicationContext
            return instance ?: synchronized(this) {
                instance ?: AuditStorage(app).also { instance = it }
            }
        }

        fun createIsolatedForTests(context: Context, dbName: String): AuditStorage {
            return AuditStorage(context.applicationContext, dbName)
        }
    }
}
