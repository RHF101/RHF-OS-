package id.rhf.os

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import id.rhf.os.linux.Bootstrap
import id.rhf.os.linux.InstallHub
import id.rhf.os.linux.LinuxConfig
import id.rhf.os.linux.LinuxState
import id.rhf.os.linux.RootfsDiagPrompt
import id.rhf.os.linux.StoragePrompt
import id.rhf.os.linux.SupportPrompt
import id.rhf.os.services.RhfService
import id.rhf.os.terminal.SessionHub
import id.rhf.os.terminal.TerminalSession

class MainActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var output: TextView
    private lateinit var scroll: ScrollView
    private lateinit var status: TextView
    private lateinit var input: EditText
    private lateinit var tabs: LinearLayout
    private lateinit var installButton: Button
    private lateinit var storageButton: Button
    private lateinit var supportButton: Button
    private lateinit var diagButton: Button
    private lateinit var bar: ProgressBar

    private var config: LinuxConfig? = null
    private var bootstrap: Bootstrap? = null
    private var currentId = -1
    private var renderPending = false
    private var installRenderPending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        try {
            val text = assets.open("rootfs-config.json").bufferedReader().use { it.readText() }
            val cfg = LinuxConfig.parse(text)
            config = cfg
            bootstrap = Bootstrap(applicationContext, cfg, log = {})
        } catch (e: Exception) {
            setStatus("rootfs-config.json tidak bisa dibaca: ${e.message}")
        }
    }

    override fun onResume() {
        super.onResume()
        SessionHub.onUpdate = { scheduleRender() }
        InstallHub.onUpdate = { scheduleInstallUpdate() }
        refreshState()
    }

    override fun onPause() {
        SessionHub.onUpdate = null
        InstallHub.onUpdate = null
        super.onPause()
    }

    private fun refreshState() {
        val b = bootstrap ?: return
        val cfg = config ?: return
        if (InstallHub.running.get()) {
            renderInstall()
            return
        }
        when (val st = b.state()) {
            is LinuxState.Gated -> {
                bar.visibility = View.GONE
                installButton.visibility = View.GONE
                storageButton.visibility = View.GONE
                supportButton.visibility = View.GONE
                diagButton.visibility = View.GONE
                input.isEnabled = false
                setStatus("Terkunci. Belum tersedia:\n" + st.missing.joinToString("\n") { "  - $it" })
            }
            LinuxState.NeedsInstall -> {
                bar.visibility = View.GONE
                installButton.visibility = View.VISIBLE
                installButton.isEnabled = true
                storageButton.visibility = View.VISIBLE
                supportButton.visibility = View.VISIBLE
                diagButton.visibility = View.GONE
                installButton.text = if (b.resumable()) "Lanjutkan pasang Kali Linux" else "Pasang Kali Linux"
                input.isEnabled = false
                if (InstallHub.hasHistory()) {
                    renderInstall()
                } else {
                    setStatus("Konfigurasi lengkap. Tekan tombol untuk memasang rootfs.")
                }
            }
            LinuxState.Ready -> {
                bar.visibility = View.GONE
                installButton.visibility = View.GONE
                storageButton.visibility = View.GONE
                supportButton.visibility = View.GONE
                diagButton.visibility = View.VISIBLE
                input.isEnabled = true
                InstallHub.clear()
                setStatus("")
                if (SessionHub.sessions.isEmpty()) SessionHub.create(applicationContext, cfg)
                ContextCompat.startForegroundService(this, Intent(this, RhfService::class.java))
            }
        }
        scheduleRender()
    }

    private fun startInstall() {
        if (bootstrap == null || InstallHub.running.get()) return
        installButton.isEnabled = false
        setStatus("Menyiapkan...")
        ContextCompat.startForegroundService(
            this,
            Intent(this, RhfService::class.java).setAction(RhfService.ACTION_INSTALL),
        )
    }

    private fun scheduleInstallUpdate() {
        ui.post {
            if (installRenderPending) return@post
            installRenderPending = true
            ui.postDelayed({
                installRenderPending = false
                if (InstallHub.running.get()) renderInstall() else refreshState()
            }, 100)
        }
    }

    private fun renderInstall() {
        val running = InstallHub.running.get()
        val p = InstallHub.progress
        val text = buildString {
            append(InstallHub.linesText())
            if (running && p != null && p.percent != null) {
                if (isNotEmpty()) append('\n')
                append("    ").append(p.notifText())
            }
        }
        setStatus(if (text.isEmpty()) "Menyiapkan..." else text)
        bar.visibility = if (running) View.VISIBLE else View.GONE
        val pct = p?.percent
        bar.isIndeterminate = pct == null
        if (pct != null) bar.progress = pct
        if (running) installButton.visibility = View.VISIBLE
        if (running) storageButton.visibility = View.GONE
        if (running) supportButton.visibility = View.GONE
        installButton.isEnabled = !running
    }

    private fun current(): TerminalSession? = SessionHub.sessions.firstOrNull { it.id == currentId }

    private fun newSession() {
        val cfg = config ?: return
        if (bootstrap?.state() != LinuxState.Ready) return
        currentId = SessionHub.create(applicationContext, cfg).id
    }

    private fun sendInput() {
        val s = current() ?: return
        val t = input.text.toString()
        input.text.clear()
        s.send(t + "\n")
    }

    private fun scheduleRender() {
        ui.post {
            if (renderPending) return@post
            renderPending = true
            ui.postDelayed({
                renderPending = false
                render()
            }, 60)
        }
    }

    private fun render() {
        val list = SessionHub.sessions
        if (list.none { it.id == currentId }) currentId = list.lastOrNull()?.id ?: -1
        tabs.removeAllViews()
        for (s in list) {
            val label = if (s.id == currentId) "[S${s.id}]" else "S${s.id}"
            tabs.addView(button(label) {
                currentId = s.id
                render()
            })
        }
        tabs.addView(button("+") { newSession() })
        tabs.addView(button("^C") { current()?.interrupt() })
        tabs.addView(button("Tutup") { current()?.let { SessionHub.remove(it) } })
        val s = current()
        output.text = s?.buffer?.snapshot() ?: ""
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun setStatus(text: String) {
        status.text = text
        status.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            fitsSystemWindows = true
        }
        status = TextView(this).apply {
            setTextColor(Color.rgb(255, 200, 120))
            typeface = Typeface.MONOSPACE
            textSize = 12f
            setPadding(dp(8), dp(8), dp(8), dp(8))
            visibility = View.GONE
        }
        installButton = button("Pasang Kali Linux") { StoragePrompt.show(this) { startInstall() } }.apply { visibility = View.GONE }
        storageButton = button("Atur penyimpanan") { StoragePrompt.show(this) { refreshState() } }.apply { visibility = View.GONE }
        supportButton = button("Cek dukungan") { SupportPrompt.show(this) { refreshState() } }.apply { visibility = View.GONE }
        diagButton = button("Diagnosa rootfs") { RootfsDiagPrompt.show(this) }.apply { visibility = View.GONE }
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val tabScroll = HorizontalScrollView(this).apply { addView(tabs) }
        output = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 12f
            setTextColor(FG)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setTextIsSelectable(true)
        }
        scroll = ScrollView(this).apply { addView(output) }
        input = EditText(this).apply {
            typeface = Typeface.MONOSPACE
            setTextColor(FG)
            setHintTextColor(Color.GRAY)
            hint = "perintah"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEND
            setSingleLine(true)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    sendInput()
                    true
                } else {
                    false
                }
            }
        }
        val sendButton = button("Kirim") { sendInput() }
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(input, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(sendButton, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }
        root.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(storageButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(supportButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(diagButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(installButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(tabScroll, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        root.addView(inputRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        setContentView(root)
    }

    private companion object {
        val BG = Color.rgb(11, 11, 15)
        val FG = Color.rgb(230, 230, 230)
    }
}
