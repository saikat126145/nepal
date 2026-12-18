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

object LedgerJsonCodec {
    fun toJson(entries: List<LedgerEntry>): String {
        val arr = JSONArray()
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
            arr.put(obj)
        }
        return arr.toString(2)
    }

    fun fromJson(rawJson: String): List<LedgerEntry> {
        val trimmed = rawJson.trim()
        val arr = if (trimmed.startsWith("{")) {
            val wrapper = JSONObject(trimmed)
            wrapper.optJSONArray("entries") ?: JSONArray()
        } else {
            JSONArray(trimmed)
        }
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
