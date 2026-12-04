package id.rhf.os.linux

object ProbeText {
    private val MISSING = Regex("library \"([^\"]+)\" not found")
    private const val MAX_LINE = 80

    fun linkFailed(output: String): Boolean = output.contains("CANNOT LINK EXECUTABLE")

    fun short(output: String): String {
        val missing = MISSING.find(output)
        if (missing != null) return "library ${missing.groupValues[1]} tidak ada"
        val first = output.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        return if (first.length > MAX_LINE) first.take(MAX_LINE) + "..." else first
    }
}
