package id.rhf.os.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class AnsiFilterTest {
    @Test
    fun stripsColorAndCarriageReturn() {
        assertEquals("halo\n", AnsiFilter().feed("\u001B[31mhalo\u001B[0m\r\n"))
    }

    @Test
    fun handlesSequenceSplitAcrossChunks() {
        val f = AnsiFilter()
        assertEquals("", f.feed("\u001B[3"))
        assertEquals("x", f.feed("1mx"))
    }

    @Test
    fun stripsOscTitle() {
        assertEquals("a", AnsiFilter().feed("\u001B]0;judul\u0007a"))
    }

    @Test
    fun stripsCharsetSelection() {
        assertEquals("q", AnsiFilter().feed("\u001B(Bq"))
    }
}
