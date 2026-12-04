package id.rhf.os.linux

import android.content.Context
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

object RootfsDiag {
    private val STAT_PATHS = listOf("", "usr", "usr/bin", "usr/bin/env", "bin", "bin/sh", "bin/bash", "lib")

    private class Case(val label: String, val args: List<String>, val extraEnv: Map<String, String> = emptyMap())

    fun run(ctx: Context): String {
        val paths = LinuxPaths(ctx)
        paths.tmpDir.mkdirs()
        val out = StringBuilder()
        out.append("rootfs: ").append(paths.rootfs.path).append('\n')
        for (rel in STAT_PATHS) out.append(stat(paths.rootfs, rel)).append('\n')
        out.append("access X_OK env: ").append(accessX(File(paths.rootfs, "usr/bin/env"))).append('\n')
        for (case in cases(paths)) out.append(runCase(paths, case)).append('\n')
        return out.toString().trim()
    }

    private fun stat(root: File, rel: String): String {
        val f = if (rel.isEmpty()) root else File(root, rel)
        val label = if (rel.isEmpty()) "/" else "/$rel"
        return try {
            val st = Os.lstat(f.path)
            val type = when (st.st_mode and OsConstants.S_IFMT) {
                OsConstants.S_IFDIR -> "d"
                OsConstants.S_IFLNK -> "l"
                OsConstants.S_IFREG -> "-"
                else -> "?"
            }
            val perm = Integer.toOctalString(st.st_mode and 4095)
            val link = if (type == "l") " -> " + Os.readlink(f.path) else ""
            "$label $type$perm uid${st.st_uid} ${st.st_size}B$link"
        } catch (e: Exception) {
            "$label ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun accessX(f: File): String = try {
        if (Os.access(f.path, OsConstants.X_OK)) "ya" else "tidak"
    } catch (e: Exception) {
        e.message ?: e.javaClass.simpleName
    }

    private fun cases(p: LinuxPaths): List<Case> {
        val r = p.rootfs.path
        val full = listOf("-0", "--link2symlink", "--kill-on-exit", "--sysvipc", "-L", "-r", r, "-w", "/root")
        return listOf(
            Case("penuh + env true", full + listOf("/usr/bin/env", "true")),
            Case("penuh + /bin/true", full + listOf("/bin/true")),
            Case("penuh + sh -c", full + listOf("/bin/sh", "-c", "echo ok")),
            Case("minimal + env true", listOf("-r", r, "/usr/bin/env", "true")),
            Case("minimal + /bin/true", listOf("-r", r, "/bin/true")),
            Case("penuh + env true + NO_SECCOMP", full + listOf("/usr/bin/env", "true"), mapOf("PROOT_NO_SECCOMP" to "1")),
        )
    }

    private fun runCase(p: LinuxPaths, c: Case): String = try {
        val pb = ProcessBuilder(listOf(p.prootBin.path) + c.args).redirectErrorStream(true).directory(p.base)
        val env = pb.environment()
        env["PROOT_TMP_DIR"] = p.tmpDir.path
        if (p.prootLoader.isFile) env["PROOT_LOADER"] = p.prootLoader.path
        env["LD_LIBRARY_PATH"] = p.prootDir.path
        env["TMPDIR"] = p.tmpDir.path
        env.putAll(c.extraEnv)
        val proc = pb.start()
        val buf = StringBuilder()
        val reader = thread(name = "rhf-diag-read") {
            proc.inputStream.bufferedReader().use { buf.append(it.readText()) }
        }
        val done = proc.waitFor(10, TimeUnit.SECONDS)
        if (!done) proc.destroyForcibly()
        reader.join(2000)
        val code = if (done) proc.exitValue().toString() else "timeout"
        "${c.label}: kode $code | ${ProbeText.short(buf.toString())}"
    } catch (e: Exception) {
        "${c.label}: ${e.message ?: e.javaClass.simpleName}"
    }
}
