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
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.security.MessageDigest

class Bootstrap(
    context: Context,
    private val config: LinuxConfig,
    private val log: (String) -> Unit,
    private val onProgress: (InstallProgress) -> Unit = {},
    private val isCancelled: () -> Boolean = { false },
) {
    private val ctx = context.applicationContext
    private val paths = LinuxPaths(ctx)

    fun state(): LinuxState {
        if (paths.marker.isFile && paths.rootfs.isDirectory && paths.prootBin.isFile) return LinuxState.Ready
        val missing = ArrayList(config.missingForInstall())
        if (!hasBundledProot()) {
            missing += "linux/assets/proot/proot (jalankan scripts/fetch-proot-from-termux.sh)"
        }
        return if (missing.isEmpty()) LinuxState.NeedsInstall else LinuxState.Gated(missing)
    }

    /** True bila ada unduhan sebagian yang bisa dilanjutkan. */
    fun resumable(): Boolean = paths.download.isFile && paths.download.length() > 0L && paths.downloadMeta.isFile

    private fun hasBundledProot(): Boolean {
        val names = ctx.assets.list("proot")?.toSet().orEmpty()
        return "proot" in names
    }

    private fun stage(n: Int, label: String) {
        log("[$n/$TOTAL_STAGES] $label")
        onProgress(InstallProgress(n, label))
    }

    private fun checkCancelled() {
        if (isCancelled()) throw IOException("dibatalkan")
    }

    /** Dipanggil dari thread latar belakang. */
    fun install() {
        val st = state()
        if (st is LinuxState.Gated) throw IllegalStateException("terkunci: ${st.missing.joinToString("; ")}")
        if (st is LinuxState.Ready) {
            log("sudah terpasang, tidak ada yang dikerjakan")
            return
        }
        val url = checkNotNull(config.rootfsUrl)
        val sha = checkNotNull(config.rootfsSha256)
        paths.base.mkdirs()
        paths.dataBase.mkdirs()
        paths.tmpDir.mkdirs()

        stage(1, "memasang proot dari assets")
        installProot()

        checkCancelled()
        stage(2, if (resumable()) "melanjutkan unduhan rootfs" else "mengunduh rootfs")
        download(url, sha, paths.download)

        checkCancelled()
        stage(3, "mengekstrak rootfs")
        SafeDelete.recursive(paths.rootfsTmp)
        try {
            extract(paths.download, paths.rootfsTmp)
        } catch (t: Throwable) {
            SafeDelete.recursive(paths.rootfsTmp)
            throw t
        }
        SafeDelete.recursive(paths.rootfs)
        if (!paths.rootfsTmp.renameTo(paths.rootfs)) throw IOException("gagal memindahkan rootfs ke lokasi akhir")

        stage(4, "konfigurasi dasar")
        configureGuest()
        paths.download.delete()
        paths.downloadMeta.delete()
        paths.marker.writeText(
            JSONObject()
                .put("installed_at_ms", System.currentTimeMillis())
                .put("rootfs_url", url)
                .put("rootfs_sha256", sha)
                .toString(),
        )
        stage(5, "selesai")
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

    // ---- unduh yang bisa dilanjutkan ----

    private fun download(url: String, expectedSha: String, dest: File) {
        var attempt = 0
        while (true) {
            try {
                downloadOnce(url, dest)
                break
            } catch (e: IOException) {
                if (isCancelled()) throw e
                attempt++
                if (attempt > MAX_RETRY) throw e
                log("    putus (${e.message}); lanjut otomatis $attempt/$MAX_RETRY dalam 3 detik")
                repeat(30) {
                    checkCancelled()
                    Thread.sleep(100)
                }
            }
        }
        verifySha(dest, expectedSha)
    }

    private fun readMeta(): JSONObject? = try {
        if (paths.downloadMeta.isFile) JSONObject(paths.downloadMeta.readText()) else null
    } catch (e: Exception) {
        null
    }

    private fun saveMeta(url: String, etag: String?, lastModified: String?, total: Long) {
        paths.downloadMeta.writeText(
            JSONObject()
                .put("url", url)
                .put("etag", etag ?: "")
                .put("last_modified", lastModified ?: "")
                .put("total", total)
                .toString(),
        )
    }

    private fun resetDownload(dest: File) {
        dest.delete()
        paths.downloadMeta.delete()
    }

    private fun downloadOnce(url: String, dest: File) {
        var meta = readMeta()
        if (meta == null || meta.optString("url") != url) {
            resetDownload(dest)
            meta = null
        }
        var have = if (dest.isFile) dest.length() else 0L
        val knownTotal = meta?.optLong("total", -1L) ?: -1L
        if (have > 0L && knownTotal > 0L) {
            if (have == knownTotal) {
                onProgress(InstallProgress(2, "unduhan sudah lengkap", have, knownTotal))
                return
            }
            if (have > knownTotal) {
                resetDownload(dest)
                meta = null
                have = 0L
            }
        }
        val validator = meta?.optString("etag").orEmpty().ifEmpty { meta?.optString("last_modified").orEmpty() }
        if (have > 0L && validator.isEmpty()) {
            // Tanpa validator versi, melanjutkan bisa mencampur dua berkas berbeda.
            resetDownload(dest)
            have = 0L
        }

        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("Accept-Encoding", "identity")
        if (have > 0L) {
            conn.setRequestProperty("Range", "bytes=$have-")
            conn.setRequestProperty("If-Range", validator)
        }
        try {
            val code = conn.responseCode
            var append = false
            var total = knownTotal
            when (code) {
                206 -> {
                    val cr = conn.getHeaderField("Content-Range")
                    val start = ProgressMath.contentRangeStart(cr)
                    if (have == 0L || start != have) throw IOException("Content-Range tidak cocok: $cr")
                    append = true
                    ProgressMath.contentRangeTotal(cr)?.let { total = it }
                    log("    melanjutkan dari ${ProgressMath.mb(have)} MB")
                }
                200 -> {
                    if (have > 0L) log("    server mengirim ulang dari awal (berkas berubah atau Range diabaikan)")
                    have = 0L
                    total = conn.contentLengthLong
                    saveMeta(url, conn.getHeaderField("ETag"), conn.getHeaderField("Last-Modified"), total)
                }
                416 -> {
                    resetDownload(dest)
                    throw IOException("server menolak rentang; unduhan diulang dari awal")
                }
                else -> throw IOException("HTTP $code dari $url")
            }
            var done = have
            var lastEmit = -EMIT_STEP
            val buf = ByteArray(64 * 1024)
            conn.inputStream.use { ins ->
                FileOutputStream(dest, append).use { out ->
                    while (true) {
                        checkCancelled()
                        val n = ins.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done - lastEmit >= EMIT_STEP) {
                            onProgress(InstallProgress(2, "mengunduh rootfs", done, total))
                            lastEmit = done
                        }
                    }
                }
            }
            onProgress(InstallProgress(2, "mengunduh rootfs", done, total))
            if (total > 0L && done != total) throw IOException("unduhan terpotong: $done dari $total byte")
        } finally {
            conn.disconnect()
        }
    }

    private fun verifySha(file: File, expected: String) {
        val md = MessageDigest.getInstance("SHA-256")
        val total = file.length()
        var done = 0L
        var last = 0L
        val buf = ByteArray(64 * 1024)
        file.inputStream().use { ins ->
            while (true) {
                checkCancelled()
                val n = ins.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
                done += n
                if (done - last >= 2L * 1_048_576L) {
                    onProgress(InstallProgress(2, "memeriksa sha256", done, total))
                    last = done
                }
            }
        }
        val actual = md.digest().joinToString("") { "%02x".format(it) }
        if (actual != expected) {
            resetDownload(file)
            throw IOException("sha256 tidak cocok. diharapkan=$expected aktual=$actual")
        }
        log("    sha256 cocok")
    }

    // ---- ekstrak ----

    private class ProgressInputStream(
        ins: InputStream,
        private val onBytes: (Long) -> Unit,
    ) : FilterInputStream(ins) {
        private var count = 0L

        override fun read(): Int {
            val b = super.read()
            if (b >= 0) bump(1)
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) bump(n.toLong())
            return n
        }

        private fun bump(n: Long) {
            count += n
            onBytes(count)
        }
    }

    private fun extract(archive: File, dest: File) {
        dest.mkdirs()
        val symlinks = HashSet<String>()
        var decided = false
        var strip: String? = null
        var count = 0
        var skipped = 0
        val archiveSize = archive.length()
        var lastEmit = -EMIT_STEP

        val counting = ProgressInputStream(archive.inputStream()) { read ->
            checkCancelled()
            if (read - lastEmit >= EMIT_STEP) {
                onProgress(InstallProgress(3, "mengekstrak rootfs", read, archiveSize))
                lastEmit = read
            }
        }

        TarArchiveInputStream(
            XZCompressorInputStream(BufferedInputStream(counting, 1 shl 16)),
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
        const val MAX_RETRY = 8
        const val EMIT_STEP = 256L * 1024L
        val KNOWN_TOP = setOf(
            "bin", "boot", "dev", "etc", "home", "lib", "lib64", "media", "mnt", "opt",
            "proc", "root", "run", "sbin", "srv", "sys", "tmp", "usr", "var",
        )
    }
}
