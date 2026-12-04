package id.rhf.os.terminal

import android.content.Context
import id.rhf.os.linux.LinuxConfig
import id.rhf.os.linux.LinuxPaths
import id.rhf.os.linux.ProotCommand
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/** Pemegang sesi di level proses, supaya sesi bertahan saat Activity dibuat ulang. */
object SessionHub {
    private val list = CopyOnWriteArrayList<TerminalSession>()
    private var nextId = 1

    @Volatile
    var onUpdate: (() -> Unit)? = null

    val sessions: List<TerminalSession> get() = list

    @Synchronized
    fun create(context: Context, config: LinuxConfig): TerminalSession {
        val paths = LinuxPaths(context.applicationContext)
        paths.tmpDir.mkdirs()
        val hasScript = File(paths.rootfs, "usr/bin/script").exists()
        val launch = ProotCommand.session(paths, config, hasScript)
        val s = TerminalSession(nextId++, launch, localEcho = !hasScript) { onUpdate?.invoke() }
        list.add(s)
        onUpdate?.invoke()
        return s
    }

    fun remove(s: TerminalSession) {
        list.remove(s)
        s.close()
        onUpdate?.invoke()
    }

    fun closeAll() {
        list.forEach { it.close() }
        list.clear()
        onUpdate?.invoke()
    }
}
