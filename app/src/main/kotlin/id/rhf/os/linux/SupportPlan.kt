package id.rhf.os.linux

object SupportPlan {
    fun pickIndex(usable: List<Boolean>, currentIndex: Int): Int? {
        if (currentIndex in usable.indices && usable[currentIndex]) return currentIndex
        val first = usable.indexOfFirst { it }
        return if (first >= 0) first else null
    }
}
