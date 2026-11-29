package com.jarvis.assistant.ui

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.jarvis.assistant.R
import com.jarvis.assistant.databinding.FragmentAgentsBinding

/**
 * Honest directory of agent integrations. Prototype/planned entries are labelled clearly;
 * the screen never pretends that an unfinished connector can already be launched.
 */
class AgentsFragment : Fragment() {

    private var _ui: FragmentAgentsBinding? = null
    private val ui get() = _ui!!

    private data class AgentEntry(
        val name: String,
        val status: String,
        val detail: String,
        val prototype: Boolean,
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        _ui = FragmentAgentsBinding.inflate(inflater, container, false)
        renderAgents()
        return ui.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _ui = null
    }

    private fun renderAgents() {
        val ctx = requireContext()
        val entries = listOf(
            AgentEntry(getString(R.string.agent_research_name), getString(R.string.agent_prototype),
                getString(R.string.agent_research_detail), true),
            AgentEntry(getString(R.string.agent_software_name), getString(R.string.agent_planned),
                getString(R.string.agent_software_detail), false),
            AgentEntry(getString(R.string.agent_data_name), getString(R.string.agent_planned),
                getString(R.string.agent_data_detail), false),
            AgentEntry(getString(R.string.agent_market_name), getString(R.string.agent_prototype),
                getString(R.string.agent_market_detail), true),
            AgentEntry(getString(R.string.agent_strategy_name), getString(R.string.agent_prototype),
                getString(R.string.agent_strategy_detail), true),
            AgentEntry(getString(R.string.agent_firmware_name), getString(R.string.agent_planned),
                getString(R.string.agent_firmware_detail), false),
            AgentEntry(getString(R.string.agent_freqtrade_name), getString(R.string.agent_planned),
                getString(R.string.agent_freqtrade_detail), false),
        )
        ui.agentList.removeAllViews()
        entries.forEach { entry ->
            val card = MaterialCardView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = ctx.dp(10) }
                radius = ctx.dp(16).toFloat()
                strokeWidth = ctx.dp(1)
                strokeColor = ContextCompat.getColor(ctx, R.color.stroke)
                setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.surface))
                isClickable = true
                isFocusable = true
            }
            val content = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(ctx.dp(16), ctx.dp(14), ctx.dp(16), ctx.dp(14))
            }
            val name = TextView(ctx).apply {
                text = entry.name
                setTextColor(ContextCompat.getColor(ctx, R.color.text))
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            val status = TextView(ctx).apply {
                text = entry.status
                setTextColor(ContextCompat.getColor(ctx, if (entry.prototype) R.color.warn else R.color.text_dim))
                textSize = 12f
                setPadding(0, ctx.dp(4), 0, ctx.dp(6))
            }
            val detail = TextView(ctx).apply {
                text = entry.detail
                setTextColor(ContextCompat.getColor(ctx, R.color.text_dim))
                textSize = 13f
            }
            content.addView(name)
            content.addView(status)
            content.addView(detail)
            card.addView(content)
            card.setOnClickListener {
                val note = getString(if (entry.prototype) R.string.agent_prototype_note else R.string.agent_planned_note)
                MaterialAlertDialogBuilder(ctx)
                    .setTitle(entry.name)
                    .setMessage("${entry.status}\n\n${entry.detail}\n\n$note")
                    .setPositiveButton(R.string.close, null)
                    .show()
            }
            ui.agentList.addView(card)
        }
    }

    private fun Context.dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
