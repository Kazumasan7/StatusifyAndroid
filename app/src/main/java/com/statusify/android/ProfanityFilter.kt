package com.statusify.android

object ProfanityFilter {
    private val words = listOf(
        "fuck", "fucking", "fucked", "fucker", "motherfucker",
        "shit", "shitty", "bullshit", "bitch", "bitches",
        "asshole", "bastard", "damn", "dick", "cunt"
    )

    private val pattern = Regex(
        "\\b(" + words.joinToString("|") + ")\\b",
        RegexOption.IGNORE_CASE
    )

    fun censor(text: String): String {
        return pattern.replace(text) { match ->
            val w = match.value
            if (w.length <= 1) "*" else w.first() + "*".repeat(w.length - 1)
        }
    }
}
