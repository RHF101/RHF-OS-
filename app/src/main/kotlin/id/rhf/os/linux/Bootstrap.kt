package id.rhf.os.linux

import android.content.Context
import android.system.ErrnoException
import android.system.Os
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.security.MessageDigest

class Bootstrap(
    context: Context,
    private val config: LinuxConfig,
    private val log: (String) -> Unit,
) {
    private val ctx = context.applicationContext
    private val paths = LinuxPaths(ctx)

    fun state(): LinuxState {
        if (paths.marker.isFile && paths.rootfs.isDirectory && paths.prootBin.isFile) return LinuxState.Ready
        val missing = ArrayList(config.missingForInstall())
        if (!hasBundledProot()) {
            missing += "linux/assets/proot/proot + loader (jalankan scripts/fetch-proot-from-termux.sh)"
        }
        return if (missing.isEmpty()) LinuxState.NeedsInstall else LinuxState.Gated(missing)
    }

    private fun hasBundledProot(): Boolean {
        val names = ctx.assets.list("proot")?.toSet().orEmpty()
        return "proot" in names && "loader" in names
    }

    /** Dipanggil dari thread latar belakang. */
    fun install() {
        val st = state()
        if (st is LinuxState.Gated) throw IllegalStateException("terkunci: ${st.missing.joinToString("; ")}")
        val url = checkNotNull(config.rootfsUrl)
        val sha = checkNotNull(config.rootfsSha256)
        paths.base.mkdirs()
        paths.tmpDir.mkdirs()

        log("[1/5] memasang proot dari assets")
        installProot()

        log("[2/5] mengunduh rootfs")
        download(url, sha, paths.download)

        log("[3/5] mengekstrak rootfs (bisa beberapa menit)")
        SafeDelete.recursive(paths.rootfsTmp)
        try {
            extract(paths.download, paths.rootfsTmp)
        } catch (t: Throwable) {
            SafeDelete.recursive(paths.rootfsTmp)
            throw t
        }
        SafeDelete.recursive(paths.rootfs)
        if (!paths.rootfsTmp.renameTo(paths.rootfs)) throw IOException("gagal memindahkan rootfs ke lokasi akhir")

        log("[4/5] konfigurasi dasar")
        configureGuest()
        paths.download.delete()
        paths.marker.writeText(
            JSONObject()
                .put("installed_at_ms", System.currentTimeMillis())
                .put("rootfs_url", url)
                .put("rootfs_sha256", sha)
                .toString(),
        )
        log("[5/5] selesai")
    }

    private fun installProot() {
        paths.prootDir.deleteRecursively()
        paths.prootDir.mkdirs()
        for (name in ctx.assets.list("proot").orEmpty()) {
            val dest = File(paths.prootDir, name)
            ctx.assets.open("proot/$name").use { i -> dest.outputStream().use { o -> i.copyTo(o) } }
            Os.chmod(dest.path, MODE_755)
        }
    }

    private fun download(url: String, expectedSha: String, dest: File) {
        val md = MessageDigest.getInstance("SHA-256")
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.instanceFollowRedirects = true
        try {
            val code = conn.responseCode
            if (code != 200) throw IOException("HTTP $code dari $url")
            val total = conn.contentLengthLong
            var done = 0L
            var nextLog = 0L
            conn.inputStream.use { ins ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        md.update(buf, 0, n)
                        done += n
                        if (done >= nextLog) {
                            log("    unduh ${done / 1_048_576} MB" + if (total > 0) " / ${total / 1_048_576} MB" else "")
                            nextLog = done + 8L * 1_048_576
                        }
                    }
                }
            }
            if (total >= 0 && done != total) throw IOException("unduhan terpotong: $done dari $total byte")
        } finally {
            conn.disconnect()
        }
        val actual = md.digest().joinToString("") { "%02x".format(it) }
        if (actual != expectedSha) {
            dest.delete()
            throw IOException("sha256 tidak cocok. diharapkan=$expectedSha aktual=$actual")
        }
        log("    sha256 cocok")
    }

    private fun extract(archive: File, dest: File) {
        dest.mkdirs()
        val symlinks = HashSet<String>()
        var decided = false
        var strip: String? = null
        var count = 0
        var skipped = 0

        TarArchiveInputStream(
            XZCompressorInputStream(BufferedInputStream(archive.inputStream(), 1 shl 16)),
        ).use { tar ->
            while (true) {
                val e = (tar.nextEntry as TarArchiveEntry?) ?: break
                val raw = TarPaths.safeRelative(e.name) ?: throw IOException("entri tar tidak aman: ${e.name}")
                if (raw.isEmpty()) continue
                if (!decided) {
                    decided = true
                    val first = raw.substringBefore('/')
                    strip = if (first in KNOWN_TOP) null else first
                    log("    prefix teratas di arsip: " + (strip ?: "(tidak ada, tidak dipotong)"))
                }
                val rel = stripPrefix(raw, strip, e.name) ?: continue
                if (TarPaths.isUnderSymlink(rel, symlinks)) {
                    skipped++
                    continue
                }
                val target = File(dest, rel)
                val mode = e.mode and 0xFFF
                when {
                    e.isDirectory -> {
                        target.mkdirs()
                        Os.chmod(target.path, mode or 448)
                    }
                    e.isSymbolicLink -> {
                        target.parentFile?.mkdirs()
                        Files.deleteIfExists(target.toPath())
                        Os.symlink(e.linkName, target.path)
                        symlinks += rel
                    }
                    e.isLink -> {
                        val linkRaw = TarPaths.safeRelative(e.linkName)
                            ?: throw IOException("hardlink tidak aman: ${e.linkName}")
                        val linkRel = stripPrefix(linkRaw, strip, e.linkName)
                            ?: throw IOException("hardlink di luar prefix: ${e.linkName}")
                        val src = File(dest, linkRel)
                        target.parentFile?.mkdirs()
                        Files.deleteIfExists(target.toPath())
                        try {
                            Os.link(src.path, target.path)
                        } catch (ex: ErrnoException) {
                            src.copyTo(target, overwrite = true)
                        }
                    }
                    e.isFile -> {
                        target.parentFile?.mkdirs()
                        Files.deleteIfExists(target.toPath())
                        target.outputStream().use { tar.copyTo(it) }
                        Os.chmod(target.path, mode or 384)
                    }
                    else -> skipped++ // node perangkat/FIFO: tidak dibuat, /dev di-bind oleh proot
                }
                count++
                if (count % 5000 == 0) log("    $count entri")
            }
        }
        log("    selesai: $count entri, $skipped dilewati")
    }

    private fun stripPrefix(rel: String, strip: String?, original: String): String? {
        if (strip == null) return rel
        if (rel == strip) return null
        if (!rel.startsWith("$strip/")) throw IOException("entri di luar prefix $strip: $original")
        return rel.substring(strip.length + 1)
    }

    private fun configureGuest() {
        val etc = File(paths.rootfs, "etc").also { it.mkdirs() }
        val resolv = File(etc, "resolv.conf")
        Files.deleteIfExists(resolv.toPath())
        resolv.writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        val hosts = File(etc, "hosts")
        if (!hosts.exists()) hosts.writeText("127.0.0.1 localhost\n")

        val root = File(paths.rootfs, "root").also { it.mkdirs() }
        File(paths.rootfs, "tmp").also { it.mkdirs() }.let { Os.chmod(it.path, MODE_1777) }

        for (name in ctx.assets.list("guest").orEmpty()) {
            val dest = File(root, name)
            ctx.assets.open("guest/$name").use { i -> dest.outputStream().use { o -> i.copyTo(o) } }
            Os.chmod(dest.path, MODE_755)
        }
    }

    private companion object {
        const val MODE_755 = 493 // 0755
        const val MODE_1777 = 1023 // 01777
        val KNOWN_TOP = setOf(
            "bin", "boot", "dev", "etc", "home", "lib", "lib64", "media", "mnt", "opt",
            "proc", "root", "run", "sbin", "srv", "sys", "tmp", "usr", "var",
        )
    }
}
