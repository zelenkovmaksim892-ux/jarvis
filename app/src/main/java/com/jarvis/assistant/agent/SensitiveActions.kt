package com.jarvis.assistant.agent

/**
 * Russian/English guard for irreversible actions. Hindi phrase handling is intentionally absent:
 * the product is Russian-first and Hindi is not a supported application language.
 */
object SensitiveActions {
    private val SENSITIVE = Regex(
        """^\s*(?:(send|call|dial|post|tweet|publish|share|reply|pay|transfer|place order|buy now|confirm payment|delete|submit)\b|отправ|позвон|оплат|перев|удал|покуп|публикац|подтверд|спис|вывест)""",
        RegexOption.IGNORE_CASE,
    )
    private val YES_ENGLISH = Regex(
        """\b(yes|yeah|yep|yup|sure|ok|okay|confirm|confirmed|go ahead|do it|send it)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val NO_ENGLISH = Regex(
        """\b(no|nope|don'?t|cancel|stop|wait)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val YES_RUSSIAN = listOf("да", "ага", "подтверждаю", "можно", "отправляй", "звони", "согласен", "согласна")
    private val NO_RUSSIAN = listOf("нет", "не надо", "не отправляй", "не звони", "отмена", "подожди", "стоп")

    /** True if tapping a control with this label sends, places or deletes something. */
    fun needsConfirmation(label: String): Boolean =
        label.isNotBlank() && SENSITIVE.containsMatchIn(label)

    /** Match a complete word or phrase, never a fragment inside an unrelated word. */
    private fun containsPhrase(text: String, phrase: String): Boolean {
        val pattern = Regex(
            "(?iu)(?:^|[^\\p{L}\\p{N}_])" + Regex.escape(phrase) + "(?=$|[^\\p{L}\\p{N}_])"
        )
        return pattern.containsMatchIn(text)
    }

    /** True only for a clear yes. Anything unclear, or containing a no, counts as not confirmed. */
    fun isYes(answer: String?): Boolean {
        if (answer.isNullOrBlank()) return false
        val no = NO_ENGLISH.containsMatchIn(answer) ||
            NO_RUSSIAN.any { containsPhrase(answer, it) } ||
            containsPhrase(answer, "не да")
        val yes = YES_ENGLISH.containsMatchIn(answer) ||
            YES_RUSSIAN.any { containsPhrase(answer, it) }
        return yes && !no
    }
}
