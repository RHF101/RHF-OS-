package id.rhf.os.terminal

/**
 * Pembuang urutan escape ANSI (CSI, OSC, pilihan charset) secara bertahap, tahan terhadap
 * urutan yang terpotong di antara dua panggilan feed(). Bukan emulator terminal: kursor,
 * warna, dan layar penuh (nano/vim) tidak dirender.
 */
class AnsiFilter {
    private enum class State { TEXT, ESC, CSI, OSC, OSC_ESC, CHARSET }

    private var state = State.TEXT

    fun feed(input: CharSequence): String {
        val out = StringBuilder(input.length)
        for (c in input) {
            when (state) {
                State.TEXT -> when (c) {
                    '\u001B' -> state = State.ESC
                    '\r', '\u0007' -> Unit
                    else -> out.append(c)
                }
                State.ESC -> state = when (c) {
                    '[' -> State.CSI
                    ']' -> State.OSC
                    '(', ')', '*', '+' -> State.CHARSET
                    else -> State.TEXT
                }
                State.CSI -> if (c in '@'..'~') state = State.TEXT
                State.OSC -> when (c) {
                    '\u0007' -> state = State.TEXT
                    '\u001B' -> state = State.OSC_ESC
                    else -> Unit
                }
                State.OSC_ESC -> state = State.TEXT
                State.CHARSET -> state = State.TEXT
            }
        }
        return out.toString()
    }
}
