package com.jarvis.assistant.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.card.MaterialCardView
import com.jarvis.assistant.R
import org.json.JSONObject

/** Read-only view of the versioned, deny-by-default specialist-agent catalog. */
class AgentsFragment : Fragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val root = inflater.inflate(R.layout.fragment_agents, container, false)
        root.findViewById<View>(R.id.computer_button).setOnClickListener {
            startActivity(Intent(requireContext(), ComputerActivity::class.java))
        }
        val list = root.findViewById<LinearLayout>(R.id.agents_list)
        val catalog = requireContext().resources.openRawResource(R.raw.agents_catalog)
            .bufferedReader().use { JSONObject(it.readText()) }
        val agents = catalog.optJSONArray("agents") ?: return root

        for (index in 0 until agents.length()) {
            val agent = agents.optJSONObject(index) ?: continue
            list.addView(createAgentCard(agent), LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) })
        }
        return root
    }

    private fun createAgentCard(agent: JSONObject): View {
        val context = requireContext()
        val id = agent.optString("id")
        val status = agent.optString("status", "planned")
        val titleId = when (id) {
            "firmware-build-engineer" -> R.string.agent_firmware_name
            "software-engineer" -> R.string.agent_software_name
            "data-analyst" -> R.string.agent_data_name
            "market-analyst" -> R.string.agent_market_name
            "strategy-developer" -> R.string.agent_strategy_name
            "freqtrade-worker" -> R.string.agent_freqtrade_name
            "research-agent" -> R.string.agent_research_name
            else -> 0
        }
        val statusId = when (status) {
            "prototype" -> R.string.agent_status_prototype
            "available" -> R.string.agent_status_active
            else -> R.string.agent_status_planned
        }
        val card = MaterialCardView(context).apply {
            radius = dp(16).toFloat()
            cardElevation = 0f
            setCardBackgroundColor(ContextCompat.getColor(context, R.color.surface_high))
            strokeWidth = dp(1)
            setStrokeColor(ContextCompat.getColor(context, R.color.stroke))
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val title = TextView(context).apply {
            text = if (titleId != 0) getString(titleId) else agent.optString("name")
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text))
        }
        val badge = TextView(context).apply {
            text = getString(statusId)
            textSize = 12f
            setTextColor(ContextCompat.getColor(context, if (status == "prototype") R.color.warn else R.color.text_dim))
            setPadding(0, dp(5), 0, dp(5))
        }
        val runtime = TextView(context).apply {
            text = getString(R.string.agent_runtime, localizedRuntime(agent.optString("runtime")))
            textSize = 12f
            setTextColor(ContextCompat.getColor(context, R.color.text_dim))
        }
        val capabilities = agent.optJSONArray("capabilities")
        val capabilityText = (0 until (capabilities?.length() ?: 0))
            .mapNotNull { capabilities?.optString(it) }
            .map(::localizedCapability)
            .joinToString(" · ")
        val detail = TextView(context).apply {
            text = getString(R.string.agent_capabilities, capabilityText)
            textSize = 12f
            setTextColor(ContextCompat.getColor(context, R.color.text_dim))
            setPadding(0, dp(7), 0, 0)
        }
        content.addView(title)
        content.addView(badge)
        content.addView(runtime)
        content.addView(detail)
        card.addView(content)
        card.isClickable = true
        card.isFocusable = true
        card.setOnClickListener {
            startActivity(
                Intent(context, SpecialistAgentActivity::class.java)
                    .putExtra(SpecialistAgentActivity.EXTRA_AGENT_ID, id)
            )
        }
        return card
    }

    private fun localizedRuntime(value: String): String = when (value) {
        "linux-worker" -> "Linux-компьютер"
        "local-or-linux-worker" -> "Телефон или Linux-компьютер"
        "python-worker" -> "Python-среда на компьютере"
        "isolated-linux-or-docker" -> "Изолированная Linux/Docker-среда"
        "android-library" -> "Модуль Android"
        else -> value
    }

    private fun localizedCapability(value: String): String = when (value) {
        "source-analysis" -> "анализ исходников"
        "android-build" -> "сборка Android"
        "kernel-build" -> "сборка ядра"
        "device-tree-analysis" -> "анализ device tree"
        "log-analysis" -> "анализ логов"
        "repository-read" -> "чтение репозитория"
        "code-generation" -> "генерация кода"
        "tests" -> "тестирование"
        "lint" -> "статический анализ"
        "build" -> "сборка"
        "csv" -> "CSV"
        "xlsx" -> "Excel"
        "sql" -> "SQL"
        "statistics" -> "статистика"
        "charts" -> "графики"
        "public-market-data" -> "публичные рыночные данные"
        "indicators" -> "индикаторы"
        "risk-report" -> "отчёт о рисках"
        "strategy-templates" -> "шаблоны стратегий"
        "backtesting" -> "тестирование на истории"
        "historical-data" -> "исторические данные"
        "dry-run" -> "симуляция без реальных сделок"
        "strategy-optimization" -> "оптимизация стратегий"
        "user-configured-search" -> "поиск по настроенным источникам"
        "https-source-fetch" -> "загрузка HTTPS-источников"
        "host-allowlist" -> "список разрешённых сайтов"
        "evidence-provenance" -> "происхождение данных"
        "freshness-and-conflict-checks" -> "проверка актуальности и противоречий"
        else -> value
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}