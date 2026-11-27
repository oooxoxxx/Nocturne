package com.example.util

import android.content.Context

object ObsidianPrefs {
    private const val PREFS_NAME = "obsidian_journal_prefs"
    private const val KEY_AI_REFLECTION_ENABLED = "ai_reflection_enabled"

    fun isAiReflectionEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_AI_REFLECTION_ENABLED, true)
    }

    fun setAiReflectionEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AI_REFLECTION_ENABLED, enabled)
            .apply()
    }
}
