package com.jarvis.assistant.ui

import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.jarvis.assistant.PcConnectionStore
import com.jarvis.assistant.PcWorkerClient
import com.jarvis.assistant.R
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.util.concurrent.Executors

class ComputerActivity : AppCompatActivity() {

    private val worker = Executors.newSingleThreadExecutor()
    private val client by lazy { PcWorkerClient(this) }
    private lateinit var status: TextView
    private lateinit var computerName: TextView
    private lateinit var disconnectButton: MaterialButton

    private val scanner = registerForActivityResult(ScanContract()) { result ->
        val qrText = result.contents ?: return@registerForActivityResult
        status.text = getString(R.string.computer_status_connecting)
        disconnectButton.isEnabled = false
        worker.execute {
            try {
                val name = client.pair(qrText) {
                    runOnUiThread { status.text = getString(R.string.computer_status_waiting) }
                }
                runOnUiThread {
                    computerName.text = name
                    status.text = getString(R.string.computer_status_connected, name)
                    disconnectButton.isEnabled = true
                }
            } catch (error: Exception) {
                runOnUiThread {
                    status.text = getString(R.string.computer_pair_error, error.message ?: "Неизвестная ошибка")
                    disconnectButton.isEnabled = true
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(createContent())
        refreshConnection()
    }

    private fun createContent(): ScrollView {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(28))
            background = ColorDrawable(ContextCompat.getColor(this@ComputerActivity, R.color.bg))
        }
        val back = TextView(this).apply {
            text = "←  " + getString(R.string.nav_agents)
            textSize = 14f
            setTextColor(ContextCompat.getColor(this@ComputerActivity, R.color.accent))
            setPadding(0, 0, 0, dp(18))
            setOnClickListener { finish() }
        }
        root.addView(back)
        root.addView(TextView(this).apply {
            text = getString(R.string.computer_title)
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(this@ComputerActivity, R.color.text))
        })
        root.addView(TextView(this).apply {
            text = getString(R.string.computer_intro)
            textSize = 14f
            setTextColor(ContextCompat.getColor(this@ComputerActivity, R.color.text_dim))
            setPadding(0, dp(10), 0, dp(20))
        })
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = ContextCompat.getDrawable(this@ComputerActivity, R.drawable.bg_agent_policy)
        }
        panel.addView(TextView(this).apply {
            text = getString(R.string.computer_connection_status)
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@ComputerActivity, R.color.text_dim))
        })
        status = TextView(this).apply {
            text = getString(R.string.computer_status_checking)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(this@ComputerActivity, R.color.text))
            setPadding(0, dp(6), 0, dp(6))
        }
        panel.addView(status)
        computerName = TextView(this).apply {
            textSize = 13f
            setTextColor(ContextCompat.getColor(this@ComputerActivity, R.color.text_dim))
        }
        panel.addView(computerName)
        root.addView(panel, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(18) })

        root.addView(TextView(this).apply {
            text = getString(R.string.computer_pair_instructions)
            textSize = 14f
            setTextColor(ContextCompat.getColor(this@ComputerActivity, R.color.text_dim))
            setPadding(0, 0, 0, dp(16))
        })

        val scanButton = MaterialButton(this).apply {
            text = getString(R.string.computer_scan_qr)
            setOnClickListener {
                scanner.launch(
                    ScanOptions().apply {
                        setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                        setPrompt(getString(R.string.computer_scanner_prompt))
                        setBeepEnabled(false)
                        setOrientationLocked(false)
                    }
                )
            }
        }
        root.addView(scanButton, buttonParams())

        disconnectButton = MaterialButton(this).apply {
            text = getString(R.string.computer_disconnect)
            isEnabled = false
            setOnClickListener { confirmDisconnect() }
        }
        root.addView(disconnectButton, buttonParams().apply { topMargin = dp(10) })

        root.addView(TextView(this).apply {
            text = getString(R.string.computer_security_note)
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@ComputerActivity, R.color.text_dim))
            setPadding(0, dp(20), 0, 0)
        })
        return ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
    }

    private fun buttonParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun refreshConnection() {
        worker.execute {
            try {
                val name = client.checkConnection()
                runOnUiThread {
                    if (name == null) {
                        status.text = getString(R.string.computer_status_disconnected)
                        computerName.text = ""
                        disconnectButton.isEnabled = false
                    } else {
                        computerName.text = name
                        status.text = getString(R.string.computer_status_connected, name)
                        disconnectButton.isEnabled = true
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    status.text = getString(R.string.computer_status_unavailable)
                    disconnectButton.isEnabled = true
                }
            }
        }
    }

    private fun confirmDisconnect() {
        AlertDialog.Builder(this)
            .setTitle(R.string.computer_disconnect_title)
            .setMessage(R.string.computer_disconnect_confirm)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.computer_disconnect) { _, _ ->
                status.text = getString(R.string.computer_status_disconnecting)
                disconnectButton.isEnabled = false
                worker.execute {
                    val remoteRevoked = client.disconnect()
                    runOnUiThread {
                        computerName.text = ""
                        status.text = getString(
                            if (remoteRevoked) R.string.computer_disconnect_done
                            else R.string.computer_disconnect_local_only
                        )
                        disconnectButton.isEnabled = false
                    }
                }
            }
            .show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
