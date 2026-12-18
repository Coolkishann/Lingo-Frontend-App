package com.lingofloat.app.data

import android.content.Context
import android.content.SharedPreferences

enum class BubbleSize(val id: String, val label: String, val dpValue: Int) {
    SMALL("small", "Small", 42),
    MEDIUM("medium", "Medium", 48),
    LARGE("large", "Large", 56);

    companion object {
        fun fromId(id: String?): BubbleSize = entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

enum class BubbleOpacity(val id: String, val label: String, val alphaValue: Float) {
    SUBTLE("subtle", "Subtle (40%)", 0.40f),
    MEDIUM("medium", "Medium (55%)", 0.55f),
    CLEAR("clear", "Clear (75%)", 0.75f);

    companion object {
        fun fromId(id: String?): BubbleOpacity = entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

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

    var bubbleSize: BubbleSize
        get() = BubbleSize.fromId(prefs.getString(KEY_BUBBLE_SIZE, BubbleSize.MEDIUM.id))
        set(value) {
            prefs.edit().putString(KEY_BUBBLE_SIZE, value.id).apply()
        }

    var bubbleOpacity: BubbleOpacity
        get() = BubbleOpacity.fromId(prefs.getString(KEY_BUBBLE_OPACITY, BubbleOpacity.MEDIUM.id))
        set(value) {
            prefs.edit().putString(KEY_BUBBLE_OPACITY, value.id).apply()
        }

    var bubbleX: Int
        get() = prefs.getInt(KEY_BUBBLE_X, 24)
        set(value) {
            prefs.edit().putInt(KEY_BUBBLE_X, value).apply()
        }

    var bubbleY: Int
        get() = prefs.getInt(KEY_BUBBLE_Y, 320)
        set(value) {
            prefs.edit().putInt(KEY_BUBBLE_Y, value).apply()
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
        private const val KEY_BUBBLE_SIZE = "bubble_size"
        private const val KEY_BUBBLE_OPACITY = "bubble_opacity"
        private const val KEY_BUBBLE_X = "bubble_x"
        private const val KEY_BUBBLE_Y = "bubble_y"
        private const val KEY_WORDS_IMPROVED = "words_improved_count"
        private const val KEY_IMPROVEMENTS_COUNT = "improvements_count"
        const val DEFAULT_BACKEND_URL = "https://lingo-backend-8w6q.onrender.com"
    }
}
