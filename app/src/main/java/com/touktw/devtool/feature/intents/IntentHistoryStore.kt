package com.touktw.devtool.feature.intents

import android.content.Context
import androidx.core.content.edit

private const val PREFS_NAME = "intent_history"
private const val KEY_HISTORY = "history"
private const val MAX_HISTORY = 20

class IntentHistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<String> =
        prefs.getString(KEY_HISTORY, null)?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()

    /** [uri]를 최상단으로 올린다. 이미 있으면 기존 위치에서 제거 후 다시 맨 앞에 추가(dedup). */
    fun record(uri: String) {
        val updated = listOf(uri) + load().filter { it != uri }
        save(updated.take(MAX_HISTORY))
    }

    fun remove(uri: String) {
        save(load().filter { it != uri })
    }

    private fun save(list: List<String>) {
        prefs.edit { putString(KEY_HISTORY, list.joinToString("\n")) }
    }
}
