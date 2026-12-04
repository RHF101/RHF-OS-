package id.rhf.os.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SupportPlanTest {
    @Test
    fun keepsCurrentWhenUsable() {
        assertEquals(1, SupportPlan.pickIndex(listOf(true, true), 1))
    }

    @Test
    fun fallsBackToFirstUsable() {
        assertEquals(1, SupportPlan.pickIndex(listOf(false, true, true), 0))
    }

    @Test
    fun noneUsableGivesNull() {
        assertNull(SupportPlan.pickIndex(listOf(false, false), 0))
    }

    @Test
    fun currentOutOfRangeFallsBack() {
        assertEquals(0, SupportPlan.pickIndex(listOf(true), 5))
    }
}
