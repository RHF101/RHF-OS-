package id.rhf.os.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressMathTest {
    @Test
    fun percentUnknownWhenTotalMissing() {
        assertNull(ProgressMath.percent(10, 0))
        assertNull(ProgressMath.percent(10, -1))
        assertNull(ProgressMath.percent(-1, 100))
    }

    @Test
    fun percentIsClamped() {
        assertEquals(25, ProgressMath.percent(50, 200))
        assertEquals(100, ProgressMath.percent(300, 200))
        assertEquals(0, ProgressMath.percent(0, 200))
    }

    @Test
    fun contentRangeParsing() {
        assertEquals(0L, ProgressMath.contentRangeStart("bytes 0-99/125846088"))
        assertEquals(125846088L, ProgressMath.contentRangeTotal("bytes 0-99/125846088"))
        assertEquals(1000L, ProgressMath.contentRangeStart("bytes 1000-1999/5000"))
        assertNull(ProgressMath.contentRangeTotal("bytes 0-99/*"))
        assertNull(ProgressMath.contentRangeStart("garbage"))
        assertNull(ProgressMath.contentRangeStart(null))
    }

    @Test
    fun notificationTextShowsStageAndPercent() {
        val p = InstallProgress(2, "mengunduh rootfs", 52_428_800L, 104_857_600L)
        assertEquals("[2/5] mengunduh rootfs 50% (50 / 100 MB)", p.notifText())
        assertEquals("[3/5] mengekstrak rootfs", InstallProgress(3, "mengekstrak rootfs").notifText())
    }
}
