package com.example.data.assets

import android.content.Context
import org.json.JSONArray

/**
 * Lightweight local storage for non-sensitive recent search terms.
 */
class SearchHistoryStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadHistory(): List<String> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addQuery(query: String): List<String> {
        val clean = query.trim()
        if (clean.isEmpty()) return loadHistory()
        val updated = (listOf(clean) + loadHistory().filterNot { it.equals(clean, ignoreCase = true) })
            .take(MAX_ITEMS)
        save(updated)
        return updated
    }

    fun removeQuery(query: String): List<String> {
        val updated = loadHistory().filterNot { it.equals(query, ignoreCase = true) }
        save(updated)
        return updated
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    private fun save(list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "rublox_search_history"
        private const val KEY_HISTORY = "queries"
        private const val MAX_ITEMS = 12
    }
}
