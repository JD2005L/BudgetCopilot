package io.github.jd2005l.budgetcopilot.money

import java.time.temporal.ChronoUnit.DAYS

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
    fun put(all: List<Entry>, find: (Entry) -> Int?): List<Entry> = all.filter { e ->
        val same = find(e)
        if (same != null) {
            free -= same
            if (kept[same].id == null) kept[same] = kept[same].copy(id = e.id, pending = e.pending)
        }
        same == null
    }
    val left = put(file) { e ->
        free.firstOrNull { e.id != null && kept[it].id == e.id }
            ?: free.firstOrNull { kept[it].date == e.date && kept[it].amount == e.amount && (e.id == null || kept[it].id == null) }
    }
    // The same one from the bank's other kind of file, which can be dated a day apart. Only one of the two kinds has numbers.
    fresh += put(left) { e ->
        free.firstOrNull { (kept[it].id == null) != (e.id == null) && kept[it].amount == e.amount && Math.abs(DAYS.between(kept[it].date, e.date)) == 1L && alike(kept[it].name, e.name) }
    }
    return (kept + fresh).sortedByDescending { it.date }
}
