package id.rhf.os.terminal

import id.rhf.os.linux.Launch
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Satu proses shell di dalam proot. Masukan lewat pipa; PTY disediakan oleh `script` di dalam
 * rootfs jika ada (Ctrl+C bergantung padanya). Tanpa `script`, ^C tidak jadi SIGINT.
 */
class TerminalSession(
    val id: Int,
    launch: Launch,
    private val localEcho: Boolean,
    private val onChange: () -> Unit,
) {
    val buffer = TerminalBuffer()

    @Volatile
    var exitCode: Int? = null
        private set

    @Volatile
    private var closed = false
    private var process: Process? = null
    private var stdin: OutputStream? = null
    private val writer = Executors.newSingleThreadExecutor()
    private val filter = AnsiFilter()

    init {
        try {
            val pb = ProcessBuilder(launch.argv).redirectErrorStream(true).directory(launch.workDir)
            pb.environment().putAll(launch.env)
            val p = pb.start()
            process = p
            stdin = p.outputStream
            thread(name = "rhf-session-$id", isDaemon = true) { pump(p) }
        } catch (e: IOException) {
            buffer.append("[gagal memulai sesi: ${e.message}]\n")
            exitCode = -1
            onChange()
        }
    }

    private fun pump(p: Process) {
        try {
            val reader = InputStreamReader(p.inputStream, Charsets.UTF_8)
            val chunk = CharArray(4096)
            while (true) {
                val n = reader.read(chunk)
                if (n < 0) break
                buffer.append(filter.feed(String(chunk, 0, n)))
                onChange()
            }
        } catch (e: IOException) {
            // aliran ditutup saat sesi dihentikan
        }
        val code = try {
            p.waitFor()
        } catch (e: InterruptedException) {
            -1
        }
        exitCode = code
        buffer.append("\n[sesi berakhir, kode $code]\n")
        onChange()
    }

    fun send(text: String) {
        if (closed || exitCode != null) return
        if (localEcho) {
            buffer.append(text)
            onChange()
        }
        writeAsync(text.toByteArray(Charsets.UTF_8))
    }

    fun interrupt() {
        if (closed || exitCode != null) return
        writeAsync(byteArrayOf(3))
    }

    private fun writeAsync(bytes: ByteArray) {
        try {
            writer.execute {
                try {
                    stdin?.write(bytes)
                    stdin?.flush()
                } catch (e: IOException) {
                    // proses sudah selesai
                }
            }
        } catch (e: java.util.concurrent.RejectedExecutionException) {
            // sesi ditutup
        }
    }

    fun close() {
        closed = true
        writer.shutdownNow()
        val p = process ?: return
        p.destroy()
        thread(isDaemon = true) {
            try {
                if (!p.waitFor(2, TimeUnit.SECONDS)) p.destroyForcibly()
            } catch (e: InterruptedException) {
                p.destroyForcibly()
            }
        }
    }
}
