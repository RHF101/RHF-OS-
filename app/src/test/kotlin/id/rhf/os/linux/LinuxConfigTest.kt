package id.rhf.os.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LinuxConfigTest {
    private val sha = "a".repeat(64)

    @Test
    fun nullMeansMissing() {
        val c = LinuxConfig.parse("""{"rootfs_url":null,"rootfs_sha256":null}""")
        assertEquals(2, c.missingForInstall().size)
    }

    @Test
    fun completeConfigHasNothingMissing() {
        val c = LinuxConfig.parse("""{"rootfs_url":"https://example.org/r.tar.xz","rootfs_sha256":"$sha"}""")
        assertTrue(c.missingForInstall().isEmpty())
    }

    @Test
    fun rejectsPlainHttp() {
        assertThrows(IllegalArgumentException::class.java) {
            LinuxConfig.parse("""{"rootfs_url":"http://example.org/r.tar.xz","rootfs_sha256":null}""")
        }
    }

    @Test
    fun rejectsBadSha() {
        assertThrows(IllegalArgumentException::class.java) {
            LinuxConfig.parse("""{"rootfs_url":null,"rootfs_sha256":"zzz"}""")
        }
    }
}
