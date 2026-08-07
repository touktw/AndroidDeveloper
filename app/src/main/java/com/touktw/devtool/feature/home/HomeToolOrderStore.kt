package com.touktw.devtool.feature.home

import android.content.Context
import androidx.core.content.edit

private const val PREFS_NAME = "home_tool_order"
private const val KEY_ORDER = "order"

class HomeToolOrderStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadOrder(): List<String>? =
        prefs.getString(KEY_ORDER, null)?.split(",")?.filter { it.isNotBlank() }

    fun saveOrder(ids: List<String>) {
        prefs.edit { putString(KEY_ORDER, ids.joinToString(",")) }
    }
}
