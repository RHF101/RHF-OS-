package id.rhf.os.linux

const val TOTAL_STAGES = 5

/** Kemajuan instalasi. total <= 0 berarti persen tidak diketahui (bar tak-tentu). */
data class InstallProgress(
    val stage: Int,
    val label: String,
    val done: Long = 0L,
    val total: Long = 0L,
) {
    val percent: Int? get() = ProgressMath.percent(done, total)

    fun notifText(): String {
        val p = percent ?: return "[$stage/$TOTAL_STAGES] $label"
        return "[$stage/$TOTAL_STAGES] $label $p% (${ProgressMath.mb(done)} / ${ProgressMath.mb(total)} MB)"
    }
}

object ProgressMath {
    private val CONTENT_RANGE = Regex("""^bytes\s+(\d+)-(\d+)/(\d+|\*)$""")

    fun percent(done: Long, total: Long): Int? {
        if (total <= 0L || done < 0L) return null
        return (done.coerceAtMost(total) * 100L / total).toInt()
    }

    fun mb(bytes: Long): Long = bytes / 1_048_576L

    fun contentRangeStart(header: String?): Long? =
        header?.trim()?.let { CONTENT_RANGE.matchEntire(it) }?.groupValues?.get(1)?.toLongOrNull()

    fun contentRangeTotal(header: String?): Long? =
        header?.trim()?.let { CONTENT_RANGE.matchEntire(it) }?.groupValues?.get(3)?.toLongOrNull()
}
