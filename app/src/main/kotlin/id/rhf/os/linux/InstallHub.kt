package id.rhf.os.linux

import java.util.concurrent.atomic.AtomicBoolean

/** Status instalasi di level proses: dipakai RhfService (penulis) dan MainActivity (pembaca). */
object InstallHub {
    val running = AtomicBoolean(false)

    @Volatile
    var cancelled = false

    @Volatile
    var progress: InstallProgress? = null

    @Volatile
    var error: String? = null

    @Volatile
    var onUpdate: (() -> Unit)? = null

    private val lines = ArrayList<String>()

    @Synchronized
    fun begin() {
        lines.clear()
        error = null
        progress = null
        cancelled = false
    }

    @Synchronized
    fun log(line: String) {
        lines.add(line)
        if (lines.size > 200) lines.removeAt(0)
        onUpdate?.invoke()
    }

    fun setProgress(p: InstallProgress) {
        progress = p
        onUpdate?.invoke()
    }

    fun fail(message: String) {
        error = message
        log("BERHENTI: $message")
    }

    fun requestCancel() {
        cancelled = true
    }

    fun finish() {
        running.set(false)
        onUpdate?.invoke()
    }

    @Synchronized
    fun linesText(): String = lines.joinToString("\n")

    @Synchronized
    fun hasHistory(): Boolean = lines.isNotEmpty()

    @Synchronized
    fun clear() {
        lines.clear()
        error = null
        progress = null
    }
}
