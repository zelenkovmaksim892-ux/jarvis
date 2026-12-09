package com.jarvis.assistant.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.jarvis.assistant.R
import com.jarvis.assistant.Settings
import com.jarvis.assistant.agent.SpecialistAgentRunner
import java.util.concurrent.Executors

class SpecialistAgentActivity : AppCompatActivity() {

    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var agentId: String
    private lateinit var taskInput: EditText
    private lateinit var runButton: MaterialButton
    private lateinit var progress: ProgressBar
    private lateinit var result: TextView
    private lateinit var modelLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        agentId = intent.getStringExtra(EXTRA_AGENT_ID).orEmpty()
        if (agentId.isBlank()) {
            finish()
            return
        }
        setContentView(createContent())
    }

    private fun createContent(): ScrollView {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(28))
            background = ColorDrawable(ContextCompat.getColor(this@SpecialistAgentActivity, R.color.bg))
        }
        val back = TextView(this).apply {
            text = "←  " + getString(R.string.nav_agents)
            textSize = 14f
            setTextColor(ContextCompat.getColor(this@SpecialistAgentActivity, R.color.accent))
            setPadding(0, 0, 0, dp(18))
            setOnClickListener { finish() }
        }
        root.addView(back)
        root.addView(TextView(this).apply {
            text = getString(agentTitleId(agentId))
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(this@SpecialistAgentActivity, R.color.text))
        })
        root.addView(TextView(this).apply {
            text = getString(R.string.agent_phone_execution_scope)
            textSize = 13f
            setTextColor(ContextCompat.getColor(this@SpecialistAgentActivity, R.color.text_dim))
            setPadding(0, dp(10), 0, dp(18))
        })

        taskInput = EditText(this).apply {
            hint = getString(R.string.agent_task_input_hint)
            setTextColor(ContextCompat.getColor(this@SpecialistAgentActivity, R.color.text))
            setHintTextColor(ContextCompat.getColor(this@SpecialistAgentActivity, R.color.text_dim))
            setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(this@SpecialistAgentActivity, R.color.accent)
            ))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 4
            maxLines = 8
            gravity = android.view.Gravity.TOP
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        root.addView(taskInput, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) })

        runButton = MaterialButton(this).apply {
            text = getString(R.string.agent_run_task)
            setOnClickListener { runTask() }
        }
        root.addView(runButton, buttonParams())
        progress = ProgressBar(this).apply { visibility = android.view.View.GONE }
        root.addView(progress, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            topMargin = dp(12)
        })

        modelLabel = TextView(this).apply {
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@SpecialistAgentActivity, R.color.text_dim))
            setPadding(0, dp(16), 0, dp(4))
        }
        root.addView(modelLabel)
        result = TextView(this).apply {
            textSize = 14f
            setTextColor(ContextCompat.getColor(this@SpecialistAgentActivity, R.color.text))
            setPadding(0, dp(8), 0, dp(12))
            textIsSelectable = true
        }
        root.addView(result)
        val copyButton = MaterialButton(this).apply {
            text = getString(R.string.agent_copy_result)
            setOnClickListener {
                val text = result.text.toString()
                if (text.isNotBlank()) {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Jarvis agent result", text))
                    Toast.makeText(this@SpecialistAgentActivity, R.string.agent_result_copied, Toast.LENGTH_SHORT).show()
                }
            }
        }
        root.addView(copyButton, buttonParams())
        return ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
    }

    private fun runTask() {
        val task = taskInput.text.toString().trim()
        if (task.isBlank()) {
            taskInput.error = getString(R.string.agent_task_required)
            return
        }
        runButton.isEnabled = false
        progress.visibility = android.view.View.VISIBLE
        result.text = ""
        modelLabel.text = getString(R.string.agent_running)
        worker.execute {
            val outcome = runCatching {
                SpecialistAgentRunner(this, Settings(this)).run(agentId, task) { message ->
                    runOnUiThread { modelLabel.text = getString(R.string.agent_preparing_model) }
                }
            }
            runOnUiThread {
                progress.visibility = android.view.View.GONE
                runButton.isEnabled = true
                outcome.onSuccess { value ->
                    modelLabel.text = when {
                        !value.success -> getString(R.string.agent_failed)
                        value.modelName.isBlank() -> getString(R.string.agent_model_not_selected)
                        else -> getString(R.string.agent_model_used, value.modelName)
                    }
                    result.text = value.answer
                }.onFailure { error ->
                    modelLabel.text = getString(R.string.agent_failed)
                    result.text = error.message ?: getString(R.string.agent_unknown_error)
                }
            }
        }
    }

    private fun agentTitleId(id: String): Int = when (id) {
        "firmware-build-engineer" -> R.string.agent_firmware_name
        "software-engineer" -> R.string.agent_software_name
        "data-analyst" -> R.string.agent_data_name
        "market-analyst" -> R.string.agent_market_name
        "strategy-developer" -> R.string.agent_strategy_name
        "freqtrade-worker" -> R.string.agent_freqtrade_name
        "research-agent" -> R.string.agent_research_name
        else -> R.string.agents_title
    }

    private fun buttonParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_AGENT_ID = "agent_id"
    }
}
