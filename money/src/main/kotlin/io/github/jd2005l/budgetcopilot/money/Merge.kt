package io.github.jd2005l.budgetcopilot.money

/**
 * Adds a file to what is already there without counting anything twice, however much the two overlap.
 * The bank's own number settles it where both have one. Otherwise the same day and amount is the same
 * entry, as many times as the file has it: two equal coffees in one file stay two.
 */
fun merge(have: List<Entry>, file: List<Entry>): List<Entry> {
    // A pending entry the new file doesn't repeat has since been posted, or never happened.
    val start = file.minOfOrNull { it.date }
    val kept = have.filterNot { it.pending && start != null && it.date >= start }.toMutableList()
    val free = kept.indices.toMutableSet()
    val fresh = mutableListOf<Entry>()
    for (e in file) {
        val same = free.firstOrNull { e.id != null && kept[it].id == e.id }
            ?: free.firstOrNull { kept[it].date == e.date && kept[it].amount == e.amount && (e.id == null || kept[it].id == null) }
        if (same == null) fresh += e
        else {
            free -= same
            if (kept[same].id == null) kept[same] = kept[same].copy(id = e.id, pending = e.pending)
        }
    }
    return (kept + fresh).sortedByDescending { it.date }
}
