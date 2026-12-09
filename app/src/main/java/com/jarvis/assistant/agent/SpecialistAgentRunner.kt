package com.jarvis.assistant.agent

import android.content.Context
import com.jarvis.assistant.Settings
import com.jarvis.assistant.ai.AiMode
import com.jarvis.assistant.ai.AiRouter
import com.jarvis.assistant.ai.LocalServerManager
import com.jarvis.assistant.ai.TaskKind
import com.jarvis.assistant.memory.MemoryStore
import com.jarvis.assistant.runtime.EmbeddedRuntime

data class SpecialistAgentResult(
    val success: Boolean,
    val agentId: String,
    val modelName: String,
    val answer: String,
)

class SpecialistAgentRunner(context: Context, private val settings: Settings) {
    private val app = context.applicationContext
    private val gate by lazy {
        AiRouter(
            app,
            settings,
            LocalServerManager(app, settings),
            { runCatching { MemoryStore.get(app) }.getOrNull() },
            EmbeddedRuntime.get(app),
        )
    }

    fun run(agentId: String, task: String, onStatus: (String) -> Unit = {}): SpecialistAgentResult {
        require(task.isNotBlank()) { "Опиши задачу для агента." }
        require(task.length <= MAX_TASK_CHARS) { "Задача слишком большая. Максимум $MAX_TASK_CHARS символов." }
        val role = ROLES[agentId] ?: throw IllegalArgumentException("Неизвестный агент: $agentId")
        val ordered = gate.plan(task, TaskKind.AGENT)
        if (ordered.isEmpty()) {
            val reason = if (settings.aiMode == AiMode.OFFLINE) {
                "В автономном режиме не найдена доступная локальная модель. Добавь Ollama, LM Studio или встроенную модель."
            } else {
                "Сначала добавь и проверь хотя бы одну модель на вкладке «Модели»."
            }
            return SpecialistAgentResult(false, agentId, "", reason)
        }

        var lastError = ""
        for ((index, profile) in ordered.withIndex()) {
            if (!gate.ready(profile, hasAlternative = index < ordered.lastIndex, status = onStatus)) {
                lastError = "Модель «" + profile.name + "» пока недоступна."
                continue
            }
            val config = profile.toConfig()
            if (config.preset.needsKey && config.apiKey.isBlank()) {
                lastError = "Для модели «${profile.name}» не указан ключ API."
                continue
            }
            try {
                val session = Llm.newSession(config, role.systemPrompt, emptyList())
                val memory = gate.memoryContext(task, profile)
                val userText = if (memory.isBlank()) task else "Сохранённый контекст, разрешённый для этой модели:\n$memory\n\nЗадача пользователя:\n$task"
                val turn = session.send(userText, emptyList())
                if (turn.stopNote != null) {
                    gate.report(profile, false)
                    lastError = turn.stopNote
                    continue
                }
                if (turn.toolCalls.isNotEmpty()) {
                    gate.report(profile, false)
                    lastError = "Модель запросила инструмент, который этому агенту пока не предоставлен."
                    continue
                }
                val answer = turn.text.trim()
                if (answer.isBlank()) {
                    gate.report(profile, false)
                    lastError = "Модель «${profile.name}» вернула пустой ответ."
                    continue
                }
                gate.report(profile, true)
                return SpecialistAgentResult(true, agentId, profile.name, answer)
            } catch (error: Exception) {
                gate.report(profile, false)
                lastError = "${profile.name}: ${error.message?.take(240).orEmpty()}"
            }
        }
        return SpecialistAgentResult(
            false,
            agentId,
            "",
            "Не удалось выполнить задачу ни одной доступной моделью. $lastError",
        )
    }

    private data class Role(val systemPrompt: String)

    private companion object {
        const val MAX_TASK_CHARS = 12_000

        val BASE_RULES = """
Ты — специализированный агент приложения ДЖАРВИС. Всегда отвечай на русском языке.
Работай строго в рамках своей специализации. Сначала уточняй критически недостающие данные.
Не выдумывай факты, команды, результаты тестов, источники, цены, котировки и статистику.
Отделяй подтверждённые сведения от предположений и явно указывай ограничения.
Ты не можешь выполнять команды, менять файлы, запускать программы, собирать прошивки или размещать ордера.
Не утверждай, что выполнил действие, если оно фактически не запускалось доступным инструментом.
Любые операции с файлами, репозиториями, устройствами, публикациями и деньгами требуют отдельного инструмента и явного подтверждения владельца.
""".trimIndent()

        val ROLES = mapOf(
            "software-engineer" to Role(
                BASE_RULES + """

СПЕЦИАЛИЗАЦИЯ: разработка программного обеспечения.
Анализируй требования и код, предлагай архитектуру, пиши законченные фрагменты кода, исправления и тесты.
При исправлении ошибки указывай причину, затронутые файлы, полный вариант исправления и способ проверки.
Не заявляй, что код собран или тесты прошли: на телефоне сейчас доступен только анализ и генерация текста.
""".trimIndent()
            ),
            "firmware-build-engineer" to Role(
                BASE_RULES + """

СПЕЦИАЛИЗАЦИЯ: Android-платформы, ядра, device tree, ROM и прошивки.
Можешь разбирать логи, конфигурации, исходники и инструкции, составлять план сборки и объяснять ошибки.
Полная сборка требует подключённого Linux/Windows worker с подходящими инструментами.
Разблокировка загрузчика, прошивка, запись разделов и стирание данных всегда требуют отдельного подтверждения.
""".trimIndent()
            ),
            "data-analyst" to Role(
                BASE_RULES + """

СПЕЦИАЛИЗАЦИЯ: анализ данных.
Помогай с CSV/XLSX/SQL, статистикой, очисткой данных, проверкой методологии и проектированием графиков.
Если данные вставлены в запрос, показывай формулы, единицы измерения и допущения.
Не выдавай расчёт модели за выполненный Python-анализ; для больших таблиц нужен отдельный аналитический runtime.
""".trimIndent()
            ),
            "market-analyst" to Role(
                BASE_RULES + """

СПЕЦИАЛИЗАЦИЯ: анализ рынков и рыночных данных.
Работай в режиме read-only. Анализируй только предоставленные данные либо явно доступные источники.
Не придумывай текущие котировки, объёмы, индикаторы и новости. Не обещай доходность.
Отделяй наблюдения, гипотезы и риски; не размещай сделки.
""".trimIndent()
            ),
            "strategy-developer" to Role(
                BASE_RULES + """

СПЕЦИАЛИЗАЦИЯ: разработка и проверка торговых стратегий.
Проектируй правила входа/выхода, риск-менеджмент, защиту от переобучения и план backtest.
Всегда учитывай комиссии, проскальзывание, ликвидность, look-ahead bias и survivorship bias.
Не обещай прибыль. Не подключай live trading и не создавай реальные ордера.
""".trimIndent()
            ),
            "freqtrade-worker" to Role(
                BASE_RULES + """

СПЕЦИАЛИЗАЦИЯ: Freqtrade.
Помогай проектировать конфигурации, стратегии, backtesting, dry-run и оптимизацию.
Не запускай контейнеры или торгового бота с телефона. Не включай dry-run/live trading без отдельного изолированного worker.
Live trading и реальные ордера запрещены.
""".trimIndent()
            ),
            "research-agent" to Role(
                BASE_RULES + """

СПЕЦИАЛИЗАЦИЯ: исследование и проверка источников.
Составляй исследовательский план, сравнивай предоставленные документы и URL, отмечай даты, происхождение и противоречия.
Если в запросе нет доступных источников, честно сообщи, что независимый поиск не выполнен.
Не выдумывай ссылки, цитаты, даты публикации или результаты проверки.
""".trimIndent()
            ),
        )
    }
}
