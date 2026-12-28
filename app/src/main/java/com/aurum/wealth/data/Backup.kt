package com.aurum.wealth.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject

/** Everything you have entered or decided, as one document. Encrypted before it leaves the app. */
object Backup {
    private val tables = listOf("accounts", "ledger", "category_rules", "unread_messages", "goals", "tax_tags", "tax_rules", "moves", "reserves")
    private val preferenceFiles = listOf("aurum_setaside", "aurum_overrides", "aurum_tax", "aurum_state", "aurum_choices")

    fun export(context: Context, db: AurumDatabase): String {
        val root = JSONObject().put("version", 8)
        val data = JSONObject()
        for (table in tables) {
            val rows = JSONArray()
            db.openHelper.readableDatabase.query("SELECT * FROM $table").use { c ->
                while (c.moveToNext()) {
                    val row = JSONObject()
                    for (i in 0 until c.columnCount) {
                        row.put(
                            c.getColumnName(i),
                            when (c.getType(i)) {
                                Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                                Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                                Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                                else -> c.getString(i)
                            }
                        )
                    }
                    rows.put(row)
                }
            }
            data.put(table, rows)
        }
        val settings = JSONObject()
        for (file in preferenceFiles) {
            val values = JSONObject()
            context.getSharedPreferences(file, Context.MODE_PRIVATE).all.forEach { (key, v) ->
                val type = when (v) { is Boolean -> "b"; is Int -> "i"; is Long -> "l"; else -> "s" }
                values.put(key, JSONObject().put("t", type).put("v", v))
            }
            settings.put(file, values)
        }
        return root.put("tables", data).put("settings", settings).toString()
    }

    /** Replaces the current contents. All tables change together or not at all. */
    fun restore(context: Context, db: AurumDatabase, json: String) {
        val root = JSONObject(json)
        require(root.getInt("version") <= 8) { "This backup is from a newer version of the app" }
        val data = root.getJSONObject("tables")
        db.runInTransaction {
            val w = db.openHelper.writableDatabase
            for (table in tables) {
                val rows = data.optJSONArray(table) ?: continue
                w.execSQL("DELETE FROM $table")
                for (n in 0 until rows.length()) {
                    val row = rows.getJSONObject(n)
                    val values = ContentValues()
                    row.keys().forEach { key ->
                        val v = row.get(key)
                        when {
                            v == JSONObject.NULL -> values.putNull(key)
                            v is Int -> values.put(key, v.toLong())
                            v is Long -> values.put(key, v)
                            v is Number -> values.put(key, v.toDouble())
                            else -> values.put(key, v.toString())
                        }
                    }
                    w.insert(table, SQLiteDatabase.CONFLICT_REPLACE, values)
                }
            }
        }
        val settings = root.getJSONObject("settings")
        for (file in preferenceFiles) {
            val values = settings.optJSONObject(file) ?: continue
            val edit = context.getSharedPreferences(file, Context.MODE_PRIVATE).edit().clear()
            values.keys().forEach { key ->
                val item = values.getJSONObject(key)
                when (item.getString("t")) {
                    "b" -> edit.putBoolean(key, item.getBoolean("v"))
                    "i" -> edit.putInt(key, item.getInt("v"))
                    "l" -> edit.putLong(key, item.getLong("v"))
                    else -> edit.putString(key, item.getString("v"))
                }
            }
            edit.apply()
        }
    }
}
