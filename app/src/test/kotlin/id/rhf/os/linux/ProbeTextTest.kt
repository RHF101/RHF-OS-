package id.rhf.os.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbeTextTest {
    private val linkError = "CANNOT LINK EXECUTABLE \"/mnt/expand/x/user/0/id.rhf.os/files/linux-probe/proot-stub/proot\": " +
        "library \"libandroidicu.so\" not found: needed by /system/lib64/libharfbuzz_ng.so in namespace (default)"

    @Test
    fun linkErrorIsDetected() {
        assertTrue(ProbeText.linkFailed(linkError))
    }

    @Test
    fun bannerIsNotLinkError() {
        assertFalse(ProbeText.linkFailed("proot 5.1.0"))
    }

    @Test
    fun shortNamesMissingLibrary() {
        assertEquals("library libandroidicu.so tidak ada", ProbeText.short(linkError))
    }

    @Test
    fun shortCutsLongFirstLine() {
        assertEquals(83, ProbeText.short("a".repeat(200)).length)
    }

    @Test
    fun shortOfEmptyIsEmpty() {
        assertEquals("", ProbeText.short(""))
    }
}
