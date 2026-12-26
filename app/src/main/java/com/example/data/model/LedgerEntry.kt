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
    val isDeleted: Boolean = false,
    val deletedAt: Long = 0L,
) {
    val entryType: EntryType
        get() = EntryType.fromRaw(type)
}

data class ParsedBackupPayload(
    val activeEntries: List<LedgerEntry>,
    val trashedEntries: List<LedgerEntry>,
    val updatedAtMillis: Long,
) {
    val allEntries: List<LedgerEntry>
        get() = activeEntries + trashedEntries
}

object LedgerJsonCodec {

    private const val SCHEMA_VERSION = 2

    /**
     * Serializes both active entries and Recycle Bin items into a single JSON backup object.
     */
    fun toJson(entries: List<LedgerEntry>, updatedAtMillis: Long = System.currentTimeMillis()): String {
        val activeArr = JSONArray()
        val recycleArr = JSONArray()
        for (e in entries) {
            val obj = JSONObject().apply {
                put("id", e.id)
                put("name", e.name)
                put("type", e.type)
                put("amount", e.amount)
                put("date", e.date)
                put("note", e.note)
                put("createdAt", e.createdAt)
                if (e.isDeleted) {
                    put("isDeleted", true)
                    put("deletedAt", e.deletedAt)
                }
            }
            if (e.isDeleted) {
                recycleArr.put(obj)
            } else {
                activeArr.put(obj)
            }
        }
        return JSONObject().apply {
            put("schemaVersion", SCHEMA_VERSION)
            put("updatedAt", updatedAtMillis)
            put("entries", activeArr)
            put("recycleBin", recycleArr)
        }.toString(2)
    }

    fun fromJson(rawJson: String): List<LedgerEntry> = parseBackup(rawJson).allEntries

    /**
     * Parses v2 backup objects (with `entries` + `recycleBin`) as well as legacy v1 JSON arrays.
     */
    fun parseBackup(rawJson: String): ParsedBackupPayload {
        val trimmed = rawJson.trim()
        val activeList: MutableList<LedgerEntry>
        val trashedList: MutableList<LedgerEntry>
        val updatedAt: Long

        if (trimmed.startsWith("{")) {
            val wrapper = JSONObject(trimmed)
            updatedAt = wrapper.optLong("updatedAt", 0L)
            val entriesArr = wrapper.optJSONArray("entries") ?: JSONArray()
            val recycleArr = wrapper.optJSONArray("recycleBin") ?: JSONArray()

            activeList = mutableListOf()
            trashedList = mutableListOf()

            parseEntryArray(entriesArr, forceDeleted = false).forEach { entry ->
                if (entry.isDeleted) trashedList.add(entry) else activeList.add(entry)
            }
            parseEntryArray(recycleArr, forceDeleted = true).forEach { entry ->
                trashedList.add(entry)
            }
        } else {
            val arr = JSONArray(trimmed)
            updatedAt = 0L
            activeList = mutableListOf()
            trashedList = mutableListOf()
            parseEntryArray(arr, forceDeleted = false).forEach { entry ->
                if (entry.isDeleted) trashedList.add(entry) else activeList.add(entry)
            }
        }

        return ParsedBackupPayload(
            activeEntries = activeList,
            trashedEntries = trashedList,
            updatedAtMillis = updatedAt,
        )
    }

    private fun parseEntryArray(arr: JSONArray, forceDeleted: Boolean): List<LedgerEntry> {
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
                "id_${System.currentTimeMillis()}_${if (forceDeleted) "t" else "a"}_$i"
            }
            val note = obj.optString("note", "")
            val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
            val isDeleted = forceDeleted || obj.optBoolean("isDeleted", false)
            val deletedAt = if (isDeleted) {
                obj.optLong("deletedAt", System.currentTimeMillis()).takeIf { it > 0L }
                    ?: System.currentTimeMillis()
            } else {
                0L
            }
            list.add(
                LedgerEntry(
                    id = id,
                    name = name,
                    type = typeRaw,
                    amount = amount,
                    date = date,
                    note = note,
                    createdAt = createdAt,
                    isDeleted = isDeleted,
                    deletedAt = deletedAt,
                )
            )
        }
        return list
    }
}
