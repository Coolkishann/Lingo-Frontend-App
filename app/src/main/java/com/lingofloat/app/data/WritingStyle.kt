package com.lingofloat.app.data

enum class WritingStyle(val id: String, val label: String) {
    IMPROVE("improve", "Improve"),
    NATURAL("natural", "Natural"),
    PROFESSIONAL("professional", "Professional"),
    CASUAL("casual", "Casual"),
    REPHRASE("rephrase", "Rephrase"),
    SHORTEN("shorten", "Shorten"),
    HINGLISH("hinglish", "Hinglish -> EN");

    companion object {
        fun fromId(id: String?): WritingStyle {
            return entries.firstOrNull { it.id == id } ?: IMPROVE
        }
    }
}
