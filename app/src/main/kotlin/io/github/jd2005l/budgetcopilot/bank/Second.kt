package io.github.jd2005l.budgetcopilot.bank

import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Nameless
import io.github.jd2005l.budgetcopilot.money.Regular
import io.github.jd2005l.budgetcopilot.money.Rhythm
import io.github.jd2005l.budgetcopilot.money.candidates
import io.github.jd2005l.budgetcopilot.money.keyOf
import io.github.jd2005l.budgetcopilot.money.nameless
import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS
import kotlin.math.abs
import kotlinx.serialization.Serializable

/** The only things a double-check can point at. */
@Serializable
enum class Sight { /** One bill under two names. */ SAME, /** Comes back, but isn't counted that way. */ BILL, /** Counted, but it isn't a bill. */ HABIT, /** Charged two times. */ TWICE }

@Serializable
data class Finding(val what: Sight, val keys: List<String>, val every: Rhythm? = null, val days: List<Long> = emptyList(), val cents: Long = 0)

/** What came out of double-checking. It is on only for as long as someone wants it, which is in the settings. */
@Serializable
data class Second(
    /** The day of the last one. */
    val last: Long? = null,
    /** What there was to look at then. */
    val read: Int = 0,
    val open: List<Finding> = emptyList(),
    /** Someone looked and said no. */
    val no: Set<Finding> = emptySet(),
)

/** Changes when transactions come in, or when something is said about them. From the text, because an enum has another hash each time the app starts. */
fun MoneyData.toRead(): Int = (accounts.map { a -> a.id to a.entries }.toString() + plan.said).hashCode()

fun MoneyData.nameless(today: LocalDate): Nameless = nameless(pots(), counted(figures(today).found), today)

private fun MoneyData.all(key: String): List<Entry> = candidates(pots()).flatMap { it.second[key].orEmpty() }.sortedBy { it.date }

/** Says yes to one. Only what could have been said by hand changes, and the sums stay the app's own. */
fun MoneyData.agreed(f: Finding): MoneyData = when (f.what) {
    Sight.BILL -> say(f.keys[0]) { it.copy(off = false, rhythm = f.every) }
    Sight.HABIT -> say(f.keys[0]) { it.copy(off = true) }
    Sight.SAME -> {
        val (old, new) = f.keys
        val moved = copy(accounts = accounts.map { a -> a.copy(entries = a.entries.map { if (keyOf(it.open()) == old) it.copy(from = new) else it }) })
        val was = plan.said[old]
        if (was == null || plan.said[new] != null) moved else moved.say(new) { was }
    }
    Sight.TWICE -> this
}.let { it.copy(second = it.second.copy(open = it.second.open - f, no = if (f.what == Sight.TWICE) it.second.no + f else it.second.no)) }

fun MoneyData.refused(f: Finding) = copy(second = second.copy(open = second.open - f, no = second.no + f))

/** An AI can be wrong, so each one has to hold in the app's own figures before anyone sees it, and it goes once it no longer does. */
fun MoneyData.holds(f: Finding, today: LocalDate): Boolean {
    if (f in second.no) return false
    val found = figures(today).found
    val key = f.keys.firstOrNull() ?: return false
    val said = plan.said[key]
    fun after(k: String): Regular? = agreed(f).figures(today).found.find { it.key == k }
    return when (f.what) {
        Sight.BILL -> f.every != null && said?.rhythm == null && said?.out != true && found.find { it.key == key }?.rhythm != f.every &&
            all(key).map { it.date }.distinct().let { d -> d.size > 1 && d.zipWithNext { a, b -> DAYS.between(a, b) }.sorted().let { g -> abs(g[g.size / 2] - GAP.getValue(f.every)) <= GAP.getValue(f.every) / 4 + 1 } } && after(key) != null
        Sight.HABIT -> said?.rhythm == null && said?.name == null && counted(found).any { it.key == key && !it.income }
        Sight.SAME -> f.keys.size == 2 && f.keys[0] != f.keys[1] && f.keys.all { it.startsWith("-") } && plan.said[f.keys[1]]?.out != true && run {
            val (a, b) = f.keys.map(::all)
            a.isNotEmpty() && b.isNotEmpty() && a.none { x -> b.any { abs(DAYS.between(x.date, it.date)) <= 5 } } && after(f.keys[1])?.seen?.let { s -> s.any { it.date == a.last().date } } == true
        }
        Sight.TWICE -> f.days.size == 2 && abs(f.days[1] - f.days[0]) <= 3 && f.days.min() > today.toEpochDay() - 60 && f.cents < -5_00 &&
            all(key).filter { it.amount.value == f.cents }.map { it.date.toEpochDay() }.let { d -> f.days.groupingBy { it }.eachCount().all { (day, n) -> d.count { it == day } >= n } }
    }
}

private val GAP = mapOf(Rhythm.WEEKLY to 7L, Rhythm.TWO_WEEKS to 14L, Rhythm.TWICE_A_MONTH to 15L, Rhythm.MONTHLY to 30L)

/** The ones to show. */
fun MoneyData.sights(today: LocalDate): List<Finding> = second.open.filter { holds(it, today) }

/** The daily amount now and with a yes to [f], when that makes a difference. */
fun MoneyData.change(f: Finding, today: LocalDate): Pair<Cents, Cents>? {
    val now = figures(today).outlook?.perDay ?: return null
    val then = agreed(f).figures(today).outlook?.perDay ?: return null
    return (now to then).takeIf { abs(now.value - then.value) >= 100 }
}
