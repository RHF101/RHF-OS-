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
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import id.rhf.os.linux.Bootstrap
import id.rhf.os.linux.LinuxConfig
import id.rhf.os.linux.LinuxState
import id.rhf.os.services.RhfService
import id.rhf.os.terminal.SessionHub
import id.rhf.os.terminal.TerminalSession
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var output: TextView
    private lateinit var scroll: ScrollView
    private lateinit var status: TextView
    private lateinit var input: EditText
    private lateinit var tabs: LinearLayout
    private lateinit var installButton: Button

    private var config: LinuxConfig? = null
    private var bootstrap: Bootstrap? = null
    private var currentId = -1
    private var renderPending = false
    private var lastError: String? = null

    @Volatile
    private var installing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        try {
            val text = assets.open("rootfs-config.json").bufferedReader().use { it.readText() }
            val cfg = LinuxConfig.parse(text)
            config = cfg
            bootstrap = Bootstrap(applicationContext, cfg) { msg -> ui.post { appendStatus(msg) } }
        } catch (e: Exception) {
            setStatus("rootfs-config.json tidak bisa dibaca: ${e.message}")
        }
    }

    override fun onResume() {
        super.onResume()
        SessionHub.onUpdate = { scheduleRender() }
        refreshState()
    }

    override fun onPause() {
        SessionHub.onUpdate = null
        super.onPause()
    }

    private fun refreshState() {
        val b = bootstrap ?: return
        val cfg = config ?: return
        if (installing) return
        when (val st = b.state()) {
            is LinuxState.Gated -> {
                installButton.visibility = View.GONE
                input.isEnabled = false
                setStatus("Terkunci. Belum tersedia:\n" + st.missing.joinToString("\n") { "  - $it" })
            }
            LinuxState.NeedsInstall -> {
                installButton.visibility = View.VISIBLE
                input.isEnabled = false
                if (lastError == null) setStatus("Konfigurasi lengkap. Tekan tombol untuk memasang rootfs.")
            }
            LinuxState.Ready -> {
                installButton.visibility = View.GONE
                input.isEnabled = true
                setStatus("")
                if (SessionHub.sessions.isEmpty()) SessionHub.create(applicationContext, cfg)
                ContextCompat.startForegroundService(this, Intent(this, RhfService::class.java))
            }
        }
        scheduleRender()
    }

    private fun startInstall() {
        val b = bootstrap ?: return
        if (installing) return
        installing = true
        lastError = null
        installButton.isEnabled = false
        setStatus("Memasang...")
        thread(name = "rhf-bootstrap") {
            try {
                b.install()
            } catch (t: Throwable) {
                ui.post {
                    lastError = t.message ?: t.javaClass.simpleName
                    appendStatus("GAGAL: $lastError")
                }
            } finally {
                installing = false
                ui.post {
                    installButton.isEnabled = true
                    refreshState()
                }
            }
        }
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

    private fun appendStatus(line: String) {
        setStatus(if (status.text.isEmpty()) line else status.text.toString() + "\n" + line)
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
        installButton = button("Pasang Kali Linux") { startInstall() }.apply { visibility = View.GONE }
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
