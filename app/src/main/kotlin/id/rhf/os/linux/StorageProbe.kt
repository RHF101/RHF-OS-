package id.rhf.os.linux

import android.content.Context
import android.os.StatFs
import android.system.ErrnoException
import android.system.Os
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * usable = rootfs bisa ditaruh di sini: tulis, symlink, dan proot bisa DIMULAI dari sini.
 * Kode keluar proot hanya informasi (belum diketahui apakah `--version` keluar 0 di perangkat ini).
 */
data class ProbeResult(val usable: Boolean, val freeBytes: Long?, val lines: List<String>)

object StorageProbe {
    private const val EXEC_TIMEOUT_S = 8L
    private const val MODE_755 = 493

    fun run(ctx: Context, root: File): ProbeResult {
        val dir = File(root, "linux-probe")
        val lines = ArrayList<String>()
        var usable = false
        var free: Long? = null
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
            val (started, line) = execProbe(ctx, dir)
            lines += line
            usable = started
        } catch (e: Exception) {
            lines += "✘ ${e.message ?: e.javaClass.simpleName}"
            usable = false
        } finally {
            try {
                SafeDelete.recursive(dir)
            } catch (e: Exception) {
                // sisa folder uji tidak mengubah hasil
            }
        }
        return ProbeResult(usable, free, lines)
    }

    /** Pair(bisa dimulai, keterangan). Lingkungan sama dengan sesi: diwarisi dari app, LD_LIBRARY_PATH ditimpa. */
    private fun execProbe(ctx: Context, dir: File): Pair<Boolean, String> {
        val names = ctx.assets.list("proot")?.toList().orEmpty()
        if ("proot" !in names) return true to "• uji proot dilewati (assets/proot kosong)"
        val pd = File(dir, "proot")
        pd.mkdirs()
        for (n in names) {
            val d = File(pd, n)
            ctx.assets.open("proot/$n").use { i -> d.outputStream().use { o -> i.copyTo(o) } }
            Os.chmod(d.path, MODE_755)
        }
        val pb = ProcessBuilder(File(pd, "proot").path, "--version").redirectErrorStream(true).directory(dir)
        pb.environment()["LD_LIBRARY_PATH"] = pd.path
        val p = try {
            pb.start()
        } catch (e: IOException) {
            return false to "✘ proot tidak bisa dijalankan dari sini: ${e.message}"
        }
        if (!p.waitFor(EXEC_TIMEOUT_S, TimeUnit.SECONDS)) {
            p.destroy()
            return true to "• proot --version tidak selesai dalam ${EXEC_TIMEOUT_S}s"
        }
        val out = p.inputStream.bufferedReader().use { it.readText() }.trim().take(300)
        val code = p.exitValue()
        val msg = if (code == 0) "✔ proot jalan: ${out.lineSequence().firstOrNull().orEmpty()}" else "✘ proot keluar kode $code: $out"
        return true to msg
    }
}
