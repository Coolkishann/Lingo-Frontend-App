package com.lingofloat.app.data

import android.content.Context

class LingoPreferences(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var backendUrl: String
        get() = prefs.getString(KEY_BACKEND_URL, DEFAULT_BACKEND_URL) ?: DEFAULT_BACKEND_URL
        set(value) {
            prefs.edit().putString(KEY_BACKEND_URL, value.trim().trimEnd('/')).apply()
        }

    var defaultStyle: WritingStyle
        get() = WritingStyle.fromId(prefs.getString(KEY_DEFAULT_STYLE, WritingStyle.IMPROVE.id))
        set(value) {
            prefs.edit().putString(KEY_DEFAULT_STYLE, value.id).apply()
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

    companion object {
        private const val PREFS_NAME = "lingofloat_prefs"
        private const val KEY_BACKEND_URL = "backend_url"
        private const val KEY_DEFAULT_STYLE = "default_style"
        private const val KEY_BUBBLE_X = "bubble_x"
        private const val KEY_BUBBLE_Y = "bubble_y"
        const val DEFAULT_BACKEND_URL = "https://lingo-backend-8w6q.onrender.com"
    }
}
