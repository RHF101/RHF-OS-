package id.rhf.os.linux

object ProbeText {
    private val MISSING = Regex("library \"([^\"]+)\" not found")
    private val SYMBOL = Regex("cannot locate symbol \"([^\"]+)\"")
    private val REASON = Regex("CANNOT LINK EXECUTABLE \"[^\"]*\": (.+)")
    private const val MAX_LINE = 80

    fun linkFailed(output: String): Boolean = output.contains("CANNOT LINK EXECUTABLE")

    fun short(output: String): String {
        MISSING.find(output)?.let { return "library ${it.groupValues[1]} tidak ada" }
        SYMBOL.find(output)?.let { return "symbol ${it.groupValues[1]} tidak ditemukan" }
        val line = REASON.find(output)?.groupValues?.get(1)
            ?: output.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        val first = line.trim()
        return if (first.length > MAX_LINE) first.take(MAX_LINE) + "..." else first
    }
}
