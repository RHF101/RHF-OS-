package id.rhf.os.linux

import org.json.JSONObject

/** Nilai null berarti "belum diisi" (berbeda dari string kosong atau 0). */
data class LinuxConfig(
    val rootfsUrl: String?,
    val rootfsSha256: String?,
    val prootNoSeccomp: Boolean,
) {
    fun missingForInstall(): List<String> {
        val out = ArrayList<String>()
        if (rootfsUrl == null) out += "rootfs_url (linux/assets/rootfs-config.json)"
        if (rootfsSha256 == null) out += "rootfs_sha256 (linux/assets/rootfs-config.json)"
        return out
    }

    companion object {
        private val SHA256 = Regex("^[0-9a-fA-F]{64}$")

        fun parse(text: String): LinuxConfig {
            val o = JSONObject(text)
            val url = o.stringOrNull("rootfs_url")
            require(url == null || url.startsWith("https://")) { "rootfs_url harus diawali https://" }
            val sha = o.stringOrNull("rootfs_sha256")
            require(sha == null || SHA256.matches(sha)) { "rootfs_sha256 harus 64 digit hex" }
            return LinuxConfig(url, sha?.lowercase(), o.optBoolean("proot_no_seccomp", true))
        }

        private fun JSONObject.stringOrNull(key: String): String? {
            if (!has(key) || isNull(key)) return null
            val v = getString(key).trim()
            return if (v.isEmpty()) null else v
        }
    }
}
