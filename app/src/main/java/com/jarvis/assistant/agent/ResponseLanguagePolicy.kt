package com.jarvis.assistant.agent

/**
 * Shared output-language rules for every model provider and every assistant mode.
 * Keep names and technical tokens intact while making explanations Russian-first.
 */
object ResponseLanguagePolicy {
    private const val MARKER = "[JARVIS_RESPONSE_LANGUAGE_RU_V1]"

    private const val RULES = """
$MARKER
LANGUAGE REQUIREMENTS:
- Всегда отвечай пользователю на русском языке: обычные ответы, объяснения, уточнения, голосовые реплики и краткие итоги действий.
- Если пользователь пишет по-русски, не отвечай на английском и не переключай язык из-за того, что системная инструкция, документация, экран телефона или результат инструмента написаны по-английски.
- Названия приложений, брендов, моделей устройств и ИИ, имена собственные, URL, команды, имена файлов, идентификаторы кода и общепринятые технические термины оставляй в оригинальном написании, если перевод сделает их менее понятными.
- Объяснения вокруг английских названий и терминов всегда пиши по-русски.
- Не используй хинди, хинглиш или английский как язык ответа.
- Перейти на другой язык можно только если пользователь прямо попросил ответить или перевести на этот язык.
""".trimIndent()

    fun apply(systemPrompt: String): String {
        if (systemPrompt.contains(MARKER)) return systemPrompt
        return systemPrompt.trimEnd() + "\\n\\n" + RULES
    }
}
