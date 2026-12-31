package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate

/**
 * What each year adds to everyone's room in a tax-free savings account, in dollars, from the CRA's table:
 * https://www.canada.ca/en/revenue-agency/services/tax/registered-plans-administrators/pspa/mp-rrsp-dpsp-tfsa-limits-ympe.html
 * The CRA announces the next year's near the end of November. Later ones come from [TfsaLimits]. A year that isn't known counts
 * as nothing, which is on the safe side.
 */
val TFSA_LIMITS: Map<Int, Long> = mapOf(
    2009 to 5000, 2010 to 5000, 2011 to 5000, 2012 to 5000, 2013 to 5500, 2014 to 5500, 2015 to 10000, 2016 to 5500, 2017 to 5500, 2018 to 5500,
    2019 to 6000, 2020 to 6000, 2021 to 6000, 2022 to 6000, 2023 to 6500, 2024 to 7000, 2025 to 7000, 2026 to 7000, 2027 to 7500,
)

/** Room that has built up for someone who has never put anything in. [from] is the first year they were 18 or older and lived in Canada. */
fun roomSince(from: Int, year: Int): Cents = Cents.dollars(TfsaLimits.known.filterKeys { it in from..year }.values.sum())

class Room(
    /** What can still go in this year. Below zero means too much went in. */
    val left: Cents,
    /** What January 1 adds: this year's withdrawals, and the new year's limit once that is known. */
    val january: Cents,
    /** False when [january] is still without the new limit. */
    val januaryKnown: Boolean,
    /** False when this year's own limit isn't known yet, so [left] is too low. */
    val upToDate: Boolean,
)

/**
 * [start] is the room on January 1 of [year], with that year's limit already in it. [moves] are what went in since, and what came
 * out with a minus. Putting in uses room right away; taking out gives it back only on the next January 1, except that taking out
 * what was too much ends that right away and gives nothing back later. Growth and losses change nothing.
 */
fun tfsaRoom(start: Cents, year: Int, moves: List<Pair<LocalDate, Cents>>, today: LocalDate): Room {
    val since = moves.filter { it.first.year >= year && it.first <= today }.sortedBy { it.first }.groupBy { it.first.year }
    var left = start.value
    var back = 0L
    for (y in year..today.year) {
        if (y > year) {
            left += back + (TfsaLimits[y] ?: 0) * 100
            back = 0
        }
        for ((_, amount) in since[y].orEmpty()) {
            if (amount > Cents.ZERO) left -= amount.value else {
                val tooMuch = minOf(-amount.value, maxOf(0, -left))
                left += tooMuch
                back += -amount.value - tooMuch
            }
        }
    }
    val next = TfsaLimits[today.year + 1]
    return Room(Cents(left), Cents(back) + Cents.dollars(next ?: 0), next != null, (year + 1..today.year).all { TfsaLimits[it] != null })
}
