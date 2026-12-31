package io.github.jd2005l.budgetcopilot.money

/**
 * The yearly limits this version was built with, and any that were announced since. Those come from `limits/tfsa.txt` in the
 * public repository, which is copied from the CRA's own table (see `tools/tfsa-limits.py`).
 */
object TfsaLimits {
    @Volatile
    var known: Map<Int, Long> = TFSA_LIMITS
        private set

    operator fun get(year: Int): Long? = known[year]

    /** Takes in what [text] adds, and gives back all of it in the same form, to keep. */
    fun learn(text: String): String {
        known = known + newLimits(text)
        return known.filterKeys { it !in TFSA_LIMITS }.toSortedMap().map { (y, a) -> "$y=$a" }.joinToString("\n")
    }

    /** Only the ones this version was built with. */
    fun forget() {
        known = TFSA_LIMITS
    }
}

private val ROW = Regex("^(\\d{4})=(\\d{1,6})$")

/**
 * The years [text] adds after the ones that are built in, one after the other without a gap. A file that says something else
 * about a year that is built in is not to be trusted, and one with an amount that can't be a limit isn't either: then it adds nothing.
 */
fun newLimits(text: String, built: Map<Int, Long> = TFSA_LIMITS): Map<Int, Long> {
    val rows = text.lines().mapNotNull { ROW.matchEntire(it.trim()) }.associate { it.groupValues[1].toInt() to it.groupValues[2].toLong() }
    if (rows.any { (y, a) -> built[y]?.let { it != a } == true }) return emptyMap()
    val last = built.keys.max()
    val new = generateSequence(last + 1) { it + 1 }.takeWhile { it in rows }.associateWith { rows.getValue(it) }
    // The limit follows prices and is rounded to $500.
    return if (new.values.all { it % 500 == 0L && it in 5_000..15_000 }) new else emptyMap()
}
