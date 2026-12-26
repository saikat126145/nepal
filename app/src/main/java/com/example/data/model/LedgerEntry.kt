package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class EntryType(val raw: String) {
    INCOME("income"),
    EXPENSE("expense");

    companion object {
        fun fromRaw(raw: String): EntryType =
            if (raw.equals("expense", ignoreCase = true)) EXPENSE else INCOME
    }
}

@Entity(tableName = "ledger_entries")
data class LedgerEntry(
    @PrimaryKey val id: String = "id_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}",
    val name: String,
    val type: String, // "income" or "expense"
    val amount: Double,
    val date: String, // yyyy-MM-dd
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
) {
    val entryType: EntryType
        get() = EntryType.fromRaw(type)
}

data class ParsedBackupPayload(
    val entries: List<LedgerEntry>,
    val updatedAtMillis: Long,
)

object LedgerJsonCodec {

    private const val SCHEMA_VERSION = 3

    /**
     * Serializes all entries into a clean JSON backup object (no Recycle Bin section).
     */
    fun toJson(entries: List<LedgerEntry>, updatedAtMillis: Long = System.currentTimeMillis()): String {
        val entriesArr = JSONArray()
        for (e in entries) {
            val obj = JSONObject().apply {
                put("id", e.id)
                put("name", e.name)
                put("type", e.type)
                put("amount", e.amount)
                put("date", e.date)
                put("note", e.note)
                put("createdAt", e.createdAt)
            }
            entriesArr.put(obj)
        }
        return JSONObject().apply {
            put("schemaVersion", SCHEMA_VERSION)
            put("updatedAt", updatedAtMillis)
            put("entries", entriesArr)
        }.toString(2)
    }

    /**
     * Merges [localEntries] into [existingBackupEntries] by entry ID:
     * - Entries already in the backup (even if deleted locally on the phone) remain preserved.
     * - Entries added or edited on the phone are added or updated in the merged result.
     */
    fun mergeEntries(
        existingBackupEntries: List<LedgerEntry>,
        localEntries: List<LedgerEntry>,
    ): List<LedgerEntry> {
        val merged = LinkedHashMap<String, LedgerEntry>(existingBackupEntries.size + localEntries.size)
        for (entry in existingBackupEntries) {
            merged[entry.id] = entry
        }
        for (entry in localEntries) {
            merged[entry.id] = entry
        }
        return merged.values.sortedWith(
            compareByDescending<LedgerEntry> { it.date }.thenByDescending { it.createdAt }
        )
    }

    /**
     * Parses [existingBackupRawJson] (if present and non-blank), merges [localEntries] into it
     * without erasing entries deleted locally, and returns the updated JSON payload.
     */
    fun mergeAndSerialize(
        existingBackupRawJson: String?,
        localEntries: List<LedgerEntry>,
        updatedAtMillis: Long = System.currentTimeMillis(),
    ): String {
        val existingEntries = if (!existingBackupRawJson.isNullOrBlank()) {
            parseBackup(existingBackupRawJson).entries
        } else {
            emptyList()
        }
        val merged = mergeEntries(existingEntries, localEntries)
        return toJson(merged, updatedAtMillis)
    }

    /**
     * Returns only entries present in [backupEntries] that are currently missing/deleted on the phone
     * (not present in [localEntries] by ID), sorted newest-first so recently deleted items appear on top.
     */
    fun findMissingEntries(
        backupEntries: List<LedgerEntry>,
        localEntries: List<LedgerEntry>,
    ): List<LedgerEntry> {
        val localIds = localEntries.mapTo(HashSet(localEntries.size)) { it.id }
        return backupEntries
            .filter { it.id !in localIds }
            .sortedWith(compareByDescending<LedgerEntry> { it.date }.thenByDescending { it.createdAt })
    }

    /**
     * Removes entries with IDs in [idsToRemove] from [existingBackupRawJson] and serializes the cleaned backup JSON.
     */
    fun removeEntriesAndSerialize(
        existingBackupRawJson: String,
        idsToRemove: Set<String>,
        updatedAtMillis: Long = System.currentTimeMillis(),
    ): String {
        val existingEntries = parseBackup(existingBackupRawJson).entries
        val remaining = existingEntries.filterNot { it.id in idsToRemove }
        return toJson(remaining, updatedAtMillis)
    }

    fun fromJson(rawJson: String): List<LedgerEntry> = parseBackup(rawJson).entries

    /**
     * Parses v3 backup objects (`{ entries: [...] }`), legacy v2 backup objects
     * (`{ entries: [...], recycleBin: [...] }`, flattening both into one list so previously
     * backed-up entries restore directly), and legacy v1 JSON arrays (`[...]`).
     */
    fun parseBackup(rawJson: String): ParsedBackupPayload {
        val trimmed = rawJson.trim()
        val combined = LinkedHashMap<String, LedgerEntry>()
        val updatedAt: Long

        if (trimmed.startsWith("{")) {
            val wrapper = JSONObject(trimmed)
            updatedAt = wrapper.optLong("updatedAt", 0L)
            val entriesArr = wrapper.optJSONArray("entries") ?: JSONArray()
            val legacyRecycleArr = wrapper.optJSONArray("recycleBin")

            // Put legacy recycleBin entries first so active entries win on ID collision
            if (legacyRecycleArr != null) {
                parseEntryArray(legacyRecycleArr).forEach { entry ->
                    combined[entry.id] = entry
                }
            }
            parseEntryArray(entriesArr).forEach { entry ->
                combined[entry.id] = entry
            }
        } else {
            val arr = JSONArray(trimmed)
            updatedAt = 0L
            parseEntryArray(arr).forEach { entry ->
                combined[entry.id] = entry
            }
        }

        val sorted = combined.values.sortedWith(
            compareByDescending<LedgerEntry> { it.date }.thenByDescending { it.createdAt }
        )
        return ParsedBackupPayload(
            entries = sorted,
            updatedAtMillis = updatedAt,
        )
    }

    private fun parseEntryArray(arr: JSONArray): List<LedgerEntry> {
        val list = ArrayList<LedgerEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            val amount = obj.optDouble("amount", 0.0)
            val date = obj.optString("date", "").trim()
            if (name.isEmpty() || amount <= 0.0 || date.isEmpty()) continue
            val typeRaw = obj.optString("type", "income").let {
                if (it.equals("expense", ignoreCase = true)) "expense" else "income"
            }
            val id = obj.optString("id", "").ifBlank {
                "id_${System.currentTimeMillis()}_$i"
            }
            val note = obj.optString("note", "")
            val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
            list.add(
                LedgerEntry(
                    id = id,
                    name = name,
                    type = typeRaw,
                    amount = amount,
                    date = date,
                    note = note,
                    createdAt = createdAt,
                )
            )
        }
        return list
    }
}
