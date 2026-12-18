package com.lingofloat.app.data

enum class StyleCategory(val label: String) {
    EVERYDAY("Everyday"),
    WORK("Work"),
    REWRITE("Rewrite"),
    HINGLISH("Hinglish")
}

enum class WritingStyle(
    val id: String,
    val label: String,
    val subtitle: String,
    val sampleInput: String,
    val sampleOutput: String,
    val category: StyleCategory
) {
    IMPROVE(
        id = "improve",
        label = "Improve",
        subtitle = "Fix grammar & sentence flow",
        sampleInput = "Is thier anu problem with meeting?",
        sampleOutput = "Is there any problem with the meeting?",
        category = StyleCategory.EVERYDAY
    ),
    NATURAL(
        id = "natural",
        label = "Natural",
        subtitle = "Sound fluent and effortless",
        sampleInput = "Tell me when you are free for call.",
        sampleOutput = "Let me know whenever you're free for a quick call.",
        category = StyleCategory.EVERYDAY
    ),
    CASUAL(
        id = "casual",
        label = "Casual",
        subtitle = "Friendly & relaxed tone",
        sampleInput = "Can we meet tomorrow at 12 for lunch?",
        sampleOutput = "Hey, are you free for lunch tomorrow? Let's do 12 if that works for you!",
        category = StyleCategory.EVERYDAY
    ),
    PROFESSIONAL(
        id = "professional",
        label = "Professional",
        subtitle = "Clear corporate & email tone",
        sampleInput = "I am not coming today because i have some personal work.",
        sampleOutput = "I won't be able to make it today due to personal commitments.",
        category = StyleCategory.WORK
    ),
    REPHRASE(
        id = "rephrase",
        label = "Rephrase",
        subtitle = "Fresh wording, same meaning",
        sampleInput = "Please send me the file as soon as possible.",
        sampleOutput = "Could you share the file with me at your earliest convenience?",
        category = StyleCategory.REWRITE
    ),
    SHORTEN(
        id = "shorten",
        label = "Shorten",
        subtitle = "Concise and straight to the point",
        sampleInput = "I wanted to reach out and let you know that I am running about 10 minutes late.",
        sampleOutput = "Running about 10 minutes late!",
        category = StyleCategory.REWRITE
    ),
    EXPAND(
        id = "expand",
        label = "Expand",
        subtitle = "Add clarity and polite detail",
        sampleInput = "Will check and update you.",
        sampleOutput = "I'll review this shortly and follow up with an update as soon as it's ready.",
        category = StyleCategory.WORK
    ),
    HINGLISH(
        id = "hinglish",
        label = "Hinglish -> EN",
        subtitle = "Convert Hinglish to natural English",
        sampleInput = "Bhai aaj meeting thoda late kar sakte hain kya?",
        sampleOutput = "Hey, could we push today's meeting back a little?",
        category = StyleCategory.HINGLISH
    );

    companion object {
        fun fromId(id: String?): WritingStyle {
            return entries.firstOrNull { it.id == id } ?: IMPROVE
        }

        fun forCategory(category: StyleCategory): List<WritingStyle> {
            return entries.filter { it.category == category }
        }
    }
}
