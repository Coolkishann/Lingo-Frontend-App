package com.lingofloat.app.data

import android.content.Context
import android.content.SharedPreferences

class LingoPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val backendUrl: String
        get() = DEFAULT_BACKEND_URL

    var defaultStyle: WritingStyle
        get() = WritingStyle.fromId(prefs.getString(KEY_DEFAULT_STYLE, WritingStyle.IMPROVE.id))
        set(value) {
            prefs.edit().putString(KEY_DEFAULT_STYLE, value.id).apply()
        }

    var wordsImprovedCount: Int
        get() = prefs.getInt(KEY_WORDS_IMPROVED, 0)
        private set(value) {
            prefs.edit().putInt(KEY_WORDS_IMPROVED, value).apply()
        }

    var improvementsCount: Int
        get() = prefs.getInt(KEY_IMPROVEMENTS_COUNT, 0)
        private set(value) {
            prefs.edit().putInt(KEY_IMPROVEMENTS_COUNT, value).apply()
        }

    fun recordImprovement(wordCount: Int) {
        prefs.edit()
            .putInt(KEY_WORDS_IMPROVED, wordsImprovedCount + wordCount.coerceAtLeast(1))
            .putInt(KEY_IMPROVEMENTS_COUNT, improvementsCount + 1)
            .apply()
    }

    fun resetStats() {
        prefs.edit()
            .putInt(KEY_WORDS_IMPROVED, 0)
            .putInt(KEY_IMPROVEMENTS_COUNT, 0)
            .apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        private const val PREFS_NAME = "lingofloat_prefs"
        private const val KEY_DEFAULT_STYLE = "default_style"
        private const val KEY_WORDS_IMPROVED = "words_improved_count"
        private const val KEY_IMPROVEMENTS_COUNT = "improvements_count"
        const val DEFAULT_BACKEND_URL = "https://lingo-backend-8w6q.onrender.com"
    }
}
