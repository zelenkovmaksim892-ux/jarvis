package com.jarvis.assistant.router

/**
 * Normalizes Russian and English speech-recognition output for the fast command router.
 * No Hindi, Hinglish or Devanagari processing is included.
 */
object Lexicon {
    private val AM_PM = Regex("""\b([ap])\.\s?m\b\.?""")
    // Android ICU rejects the embedded (?U) flag; explicit Unicode categories are portable.
    private val PUNCTUATION = Regex("""[^\p{L}\p{M}\p{N}:+\p{Z}\t\n\r\f]""")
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

    fun normalize(raw: String): String {
        var text = raw.lowercase()
        text = AM_PM.replace(text) { "\${it.groupValues[1]}m" }
        text = PUNCTUATION.replace(text, " ")
        return text.split(Regex("\\\\s+"))
            .filter(String::isNotEmpty)
            .joinToString(" ") { RUSSIAN_APP_NAMES[it] ?: it }
    }

    fun clean(raw: String): String {
        val words = normalize(raw).split(' ').filter(String::isNotEmpty).toMutableList()
        while (words.isNotEmpty() && words.first() in LEADING) words.removeAt(0)
        while (words.isNotEmpty() && words.last() in TRAILING) words.removeAt(words.lastIndex)
        return words.joinToString(" ")
    }
}
