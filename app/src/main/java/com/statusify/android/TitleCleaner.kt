package com.statusify.android

object TitleCleaner {
    private val bracketJunk = Regex(
        "\\s*[\\(\\[]\\s*(?:official\\s*(?:music\\s*)?(?:video|audio|visualizer|lyric\\s*video)|lyrics?|lyric\\s*video|audio|video|hd|4k|hq|mv|m/v|explicit|clean|remastered\\s*\\d*|prod\\.?[^)\\]]*|ft\\.?[^)\\]]*|feat\\.?[^)\\]]*)\\s*[\\)\\]]",
        RegexOption.IGNORE_CASE
    )
    private val topicSuffix = Regex("\\s*-\\s*topic$", RegexOption.IGNORE_CASE)
    private val pipeSuffix = Regex("\\s*\\|.*$")
    private val multiSpace = Regex("\\s{2,}")

    fun cleanTitle(raw: String): String {
        if (raw.isBlank()) return raw
        var s = raw
        s = bracketJunk.replace(s, " ")
        s = pipeSuffix.replace(s, "")
        s = multiSpace.replace(s, " ").trim()
        return s.ifBlank { raw.trim() }
    }

    fun cleanArtist(raw: String): String {
        if (raw.isBlank()) return raw
        var s = raw
        s = topicSuffix.replace(s, "")
        s = multiSpace.replace(s, " ").trim()
        return s.ifBlank { raw.trim() }
    }
}
