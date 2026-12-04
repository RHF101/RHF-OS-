package id.rhf.os.linux

import android.content.Context
import android.os.StatFs
import android.system.ErrnoException
import android.system.Os
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ProbeResult(
    val usable: Boolean,
    val freeBytes: Long?,
    val lines: List<String>,
    val variant: String? = null,
)

object StorageProbe {
    private const val EXEC_TIMEOUT_S = 8L
    private const val MAX_OUTPUT = 400

    private class RunOutcome(val started: Boolean, val message: String)

    private class ExecOutcome(val variant: String?, val lines: List<String>)

    fun run(ctx: Context, root: File): ProbeResult {
        val dir = File(root, "linux-probe")
        val lines = ArrayList<String>()
        var usable = false
        var free: Long? = null
        var variant: String? = null
        try {
            SafeDelete.recursive(dir)
            if (!dir.mkdirs() && !dir.isDirectory) return ProbeResult(false, null, listOf("✘ folder tidak bisa dibuat"))
            free = try {
                StatFs(dir.path).availableBytes
            } catch (e: Exception) {
                null
            }
            val a = File(dir, "a")
            a.writeText("x")
            val s = File(dir, "s")
            Os.symlink("a", s.path)
            if (Os.readlink(s.path) != "a") throw IOException("readlink tidak cocok")
            lines += "✔ tulis dan symlink"
            lines += try {
                Os.link(a.path, File(dir, "h").path)
                "✔ hardlink"
            } catch (e: ErrnoException) {
                "• hardlink tidak ada (saat ekstrak disalin)"
            }
            if (root.path == ctx.applicationContext.filesDir.path) {
                val exec = execProbe(ctx, dir)
                lines += exec.lines
                variant = exec.variant
                usable = variant != null
            } else {
                lines += "• proot dijalankan dari tempat app, bukan dari sini"
                usable = true
            }
        } catch (e: Exception) {
            lines += "✘ ${e.message ?: e.javaClass.simpleName}"
            usable = false
        } finally {
            try {
                SafeDelete.recursive(dir)
            } catch (e: Exception) {
            }
        }
        return ProbeResult(usable, free, lines, variant)
    }

    private fun execProbe(ctx: Context, dir: File): ExecOutcome {
        val names = ctx.assets.list("proot")?.toList().orEmpty()
        if ("proot" !in names) return ExecOutcome(ProotVariants.ALL.first().id, listOf("• uji proot dilewati (assets/proot kosong)"))
        val lines = ArrayList<String>()
        var chosen: String? = null
        for (v in ProotVariants.available(ctx)) {
            val pd = File(dir, "proot-${v.id}")
            SafeDelete.recursive(pd)
            ProotVariants.install(ctx, pd, v)
            val r = runProot(pd, dir, v.label)
            lines += r.message
            if (chosen == null && r.started) chosen = v.id
        }
        return ExecOutcome(chosen, lines)
    }

    private fun runProot(pd: File, dir: File, label: String): RunOutcome {
        val pb = ProcessBuilder(File(pd, "proot").path, "--version").redirectErrorStream(true).directory(dir)
        pb.environment()["LD_LIBRARY_PATH"] = pd.path
        val p = try {
            pb.start()
        } catch (e: IOException) {
            return RunOutcome(false, "✘ $label: tidak bisa dijalankan (${ProbeText.short(e.message.orEmpty())})")
        }
        if (!p.waitFor(EXEC_TIMEOUT_S, TimeUnit.SECONDS)) {
            p.destroy()
            return RunOutcome(true, "• $label: tidak selesai dalam ${EXEC_TIMEOUT_S}s")
        }
        val out = p.inputStream.bufferedReader().use { it.readText() }.trim().take(MAX_OUTPUT)
        val code = p.exitValue()
        return when {
            ProbeText.linkFailed(out) -> RunOutcome(false, "✘ $label: ${ProbeText.short(out)}")
            code == 0 -> RunOutcome(true, "✔ $label: ${ProbeText.short(out)}")
            else -> RunOutcome(true, "• $label: kode $code, ${ProbeText.short(out)}")
        }
    }
}
