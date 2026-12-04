package id.rhf.os.linux

/** Fungsi murni untuk menormalkan nama entri tar. Mengembalikan null jika tidak aman. */
object TarPaths {
    fun safeRelative(name: String): String? {
        val parts = name.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.any { it == ".." }) return null
        return parts.joinToString("/")
    }

    /** True jika salah satu direktori induk dari [rel] adalah symlink yang sudah dibuat. */
    fun isUnderSymlink(rel: String, symlinks: Set<String>): Boolean {
        var idx = rel.indexOf('/')
        while (idx >= 0) {
            if (rel.substring(0, idx) in symlinks) return true
            idx = rel.indexOf('/', idx + 1)
        }
        return false
    }
}
