package com.jarvis.assistant.router

/**
 * Normalizes Russian and English speech-recognition output for the fast command router.
 * This class deliberately contains no Hindi, Hinglish or Devanagari handling.
 */
object Lexicon {
    private val AM_PM = Regex("""\\b([ap])\\.\\s?m\\b\\.?""")
    // Android's ICU regex engine does not accept Java's embedded (?U) flag.
    // Explicit Unicode categories keep Cyrillic and other letters while removing punctuation.
    private val PUNCTUATION = Regex("""[^\\p{L}\\p{M}\\p{N}:+\\p{Z}\\t\\n\\r\\f]""")
    private val RUSSIAN_APP_NAMES = mapOf(
        "джарвис" to "jarvis",
        "джарвиз" to "jarvis",
        "ютуб" to "youtube",
        "ютьюб" to "youtube",
        "ватсап" to "whatsapp",
        "вотсап" to "whatsapp",
        "ватсапп" to "whatsapp",
        "телеграм" to "telegram",
        "инстаграм" to "instagram",
        "инста" to "instagram",
        "фейсбук" to "facebook",
        "гугл" to "google",
        "хром" to "chrome"
    )
    private val LEADING = setOf("hey", "hi", "ok", "okay", "jarvis", "please", "plz", "pls", "kindly", "пожалуйста", "плиз", "привет", "здравствуй")
    private val TRAILING = setOf("please", "plz", "pls", "пожалуйста", "плиз")

    /** Lower-case text with Russian/English app aliases normalized and punctuation removed. */
    fun normalize(raw: String): String {
        var text = raw.lowercase()
        text = AM_PM.replace(text) { "${it.groupValues[1]}m" }
        text = PUNCTUATION.replace(text, " ")
        return text.split(Regex("\\s+"))
            .filter(String::isNotEmpty)
            .joinToString(" ") { RUSSIAN_APP_NAMES[it] ?: it }
    }

    /** Removes wake words and politeness words without changing the command itself. */
    fun clean(raw: String): String {
        val words = normalize(raw).split(' ').filter(String::isNotEmpty).toMutableList()
        while (words.isNotEmpty() && words.first() in LEADING) words.removeAt(0)
        while (words.isNotEmpty() && words.last() in TRAILING) words.removeAt(words.lastIndex)
        return words.joinToString(" ")
    }
}
