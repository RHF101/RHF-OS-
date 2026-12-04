package id.rhf.os.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalBufferTest {
    @Test
    fun backspaceRemovesPreviousChar() {
        val b = TerminalBuffer()
        b.append("abc\b\bd")
        assertEquals("ad", b.snapshot())
    }

    @Test
    fun backspaceDoesNotCrossNewline() {
        val b = TerminalBuffer()
        b.append("a\n\b")
        assertEquals("a\n", b.snapshot())
    }

    @Test
    fun capsSize() {
        val b = TerminalBuffer(5)
        b.append("123456789")
        assertEquals("56789", b.snapshot())
    }
}
