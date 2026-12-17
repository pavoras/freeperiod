package org.freeperiod.app.summary

/**
 * The length of the longest start of [text] whose [height] is at most [maxHeight], cut after a space or line break, so a
 * note taller than a PDF page continues on the next one. With [splitWords] (the piece starts a fresh page) a cut inside a
 * word is allowed when not even one word fits, and at least one character is taken; otherwise 0 means nothing fits here.
 */
fun fittingLength(text: String, maxHeight: Double, splitWords: Boolean, height: (String) -> Double): Int {
    if (text.isEmpty() || height(text) <= maxHeight) return text.length
    fun longest(ends: List<Int>): Int {
        var low = 0
        var high = ends.lastIndex
        var best = 0
        while (low <= high) {
            val middle = (low + high) / 2
            if (height(text.substring(0, ends[middle])) <= maxHeight) { best = ends[middle]; low = middle + 1 } else high = middle - 1
        }
        return best
    }
    val words = longest(text.indices.filter { text[it].isWhitespace() })
    if (words > 0 || !splitWords) return words
    return maxOf(1, longest((1 until text.length).toList()))
}
