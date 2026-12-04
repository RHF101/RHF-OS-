package id.rhf.os.linux

import java.io.File

data class Launch(val argv: List<String>, val env: Map<String, String>, val workDir: File)

object ProotCommand {
    private const val GUEST_PATH = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"

    /**
     * Flag proot di bawah mengikuti praktik umum di Termux; belum diverifikasi di perangkat ini.
     * TERM=dumb karena tampilan terminal saat ini bukan emulator penuh (ANSI dibuang).
     */
    fun session(paths: LinuxPaths, config: LinuxConfig, hasScript: Boolean): Launch {
        val shell = if (hasScript) {
            listOf("/usr/bin/script", "-qfc", "/bin/bash -l", "/dev/null")
        } else {
            listOf("/bin/bash", "-i")
        }
        val inner = listOf(
            "/usr/bin/env", "-i",
            "HOME=/root", "USER=root", "LANG=C.UTF-8", "TERM=dumb", "PATH=$GUEST_PATH",
        ) + shell

        val argv = listOf(
            paths.prootBin.path,
            "-0", "--link2symlink", "--kill-on-exit", "--sysvipc", "-L",
            "-r", paths.rootfs.path,
            "-b", "/dev", "-b", "/proc", "-b", "/sys",
            "-w", "/root",
        ) + inner

        val env = buildMap {
            put("PROOT_TMP_DIR", paths.tmpDir.path)
            if (paths.prootLoader.isFile) put("PROOT_LOADER", paths.prootLoader.path)
            // Hanya folder proot. LD_LIBRARY_PATH bawaan proses app tidak diwariskan: di perangkat ini
            // proot dari Termux gagal link (libandroidicu.so) dengan lingkungan itu; di Termux dengan env -i jalan.
            put("LD_LIBRARY_PATH", paths.prootDir.path)
            put("TMPDIR", paths.tmpDir.path)
            if (config.prootNoSeccomp) put("PROOT_NO_SECCOMP", "1")
        }
        return Launch(argv, env, paths.base)
    }
}
