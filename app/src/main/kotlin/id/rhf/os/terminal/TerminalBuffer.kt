package id.rhf.os.terminal

/** Riwayat teks sesi dengan batas ukuran. Backspace menghapus karakter sebelumnya di baris yang sama. */
class TerminalBuffer(private val maxChars: Int = 200_000) {
    private val sb = StringBuilder()

    @Synchronized
    fun append(text: String) {
        for (c in text) {
            if (c == '\b') {
                if (sb.isNotEmpty() && sb[sb.length - 1] != '\n') sb.setLength(sb.length - 1)
            } else {
                sb.append(c)
            }
        }
        if (sb.length > maxChars) sb.delete(0, sb.length - maxChars)
    }

    @Synchronized
    fun snapshot(): String = sb.toString()
}
