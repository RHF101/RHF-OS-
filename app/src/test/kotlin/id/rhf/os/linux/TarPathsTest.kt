package id.rhf.os.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TarPathsTest {
    @Test
    fun normalizesDotAndSlashes() {
        assertEquals("usr/bin", TarPaths.safeRelative("./usr/bin"))
        assertEquals("a/b/c", TarPaths.safeRelative("a//b/./c"))
        assertEquals("", TarPaths.safeRelative("./"))
    }

    @Test
    fun rejectsParentTraversal() {
        assertNull(TarPaths.safeRelative("../x"))
        assertNull(TarPaths.safeRelative("a/../b"))
    }

    @Test
    fun absoluteBecomesRelative() {
        assertEquals("etc/passwd", TarPaths.safeRelative("/etc/passwd"))
    }

    @Test
    fun detectsEntriesUnderSymlink() {
        val links = setOf("bin", "usr/lib")
        assertTrue(TarPaths.isUnderSymlink("bin/ls", links))
        assertTrue(TarPaths.isUnderSymlink("usr/lib/x/y", links))
        assertFalse(TarPaths.isUnderSymlink("bin", links))
        assertFalse(TarPaths.isUnderSymlink("usr/bin/ls", links))
    }
}
