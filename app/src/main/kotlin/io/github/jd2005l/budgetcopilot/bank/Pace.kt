package io.github.jd2005l.budgetcopilot.bank

import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Outlook
import io.github.jd2005l.budgetcopilot.money.Pull
import io.github.jd2005l.budgetcopilot.money.aYear
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.between
import io.github.jd2005l.budgetcopilot.money.spare
import io.github.jd2005l.budgetcopilot.money.spending
import io.github.jd2005l.budgetcopilot.money.spendingKnownTo
import io.github.jd2005l.budgetcopilot.money.total
import io.github.jd2005l.budgetcopilot.money.usualDay
import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS
import kotlinx.serialization.Serializable

@Serializable
data class Pace(val day: Long, val perDay: Long, /** The newest day any account knew about then. */ val newest: Long = day)

/** From [from] through [to], [over] more was spent than the number said. It was [usual] a day. */
@Serializable
data class Slip(val from: Long, val to: Long, val over: Long, val usual: Long)

/** [low] a day from [from] until [until], to be back at [usual]. */
@Serializable
data class CatchUp(val usual: Long, val low: Long, val from: Long, val until: Long)

/** Longer than this between downloads, and the number of back then says nothing about it. */
private const val TOO_LONG = 35L
private const val WORTH_SAYING = 15_00L

/** For the sums: how far along catching up is. Days since the last download are taken as kept to. */
internal fun MoneyData.pull(today: LocalDate): Pull? = catchUp?.let { c ->
    val from = LocalDate.ofEpochDay(c.from)
    val until = LocalDate.ofEpochDay(c.until)
    val known = pots().filter { it.kind == Kind.CHEQUING }.minOfOrNull { it.knownTo } ?: return null
    Pull(Cents(c.usual), Cents(c.low), maxOf(0, DAYS.between(today, until)), maxOf(0, DAYS.between(maxOf(from, minOf(today, known.plusDays(1))), minOf(today, until))))
}

internal fun MoneyData.notSpending() = goals.flatMap { it.tfsa?.always.orEmpty() }.toSet() +
    // Put away, as someone said.
    (sent.filter { it.to != STAYS }.map { it.like } - sent.filter { it.to == STAYS }.map { it.like }.toSet())

/** Each time newer transactions come in, what was spent is held against the number of the time before. */
internal fun MoneyData.withPace(today: LocalDate): MoneyData {
    if (!plan.ready) return this
    val pots = pots()
    val to = spendingKnownTo(pots) ?: return this
    val f = figures(today, alerts = false)
    val o = f.outlook ?: return this
    val p = pace
    val day = to.toEpochDay()
    val newest = pots.filter { it.kind == Kind.CHEQUING || it.kind == Kind.CARD }.maxOf { it.knownTo }.toEpochDay()
    // One account is newer than the others: the import isn't done, and the number of before is still the one to hold spending against.
    if (p != null && p.day == day) return if (p.perDay == o.perDay.value || newest > p.newest) this else copy(pace = p.copy(perDay = o.perDay.value))
    val behind = if (p == null || p.day > day || day - p.day > TOO_LONG) null else {
        val said = p.perDay * (day - p.day)
        val over = spending(pots, counted(f.found), notSpending()).between(LocalDate.ofEpochDay(p.day), to).value - said
        // While catching up the number was low on purpose. The one to get back to is still the one from before.
        val usual = catchUp?.takeIf { it.until > p.day }?.usual ?: p.perDay
        Slip(p.day + 1, day, over, usual).takeIf { over >= maxOf(WORTH_SAYING, said / 10) && o.most.value < usual - maxOf(2_00, usual / 20) }
    }
    val over = catchUp?.let { behind != null || day + 1 >= it.until || o.most.value >= it.usual } == true
    val next = copy(slip = behind, catchUp = if (over) null else catchUp)
    return next.copy(pace = Pace(day, (if (over) next.figures(today, alerts = false).outlook ?: o else o).perDay.value, newest))
}

/** Still true: the number hasn't come back by itself, and money isn't short, which is another matter. */
fun MoneyData.behind(o: Outlook): Slip? = slip?.takeIf { !o.isShort && o.most.value < it.usual }

/** A goal that could make up for it: the one that has the most set aside and no day coming. */
fun MoneyData.canGive(cents: Long): Goal? = goals.filter { it.kept >= cents && it.sort != Sort.DAY && it.sort != Sort.EVENT }.maxByOrNull { it.kept }

const val JUST_IN_CASE = "Just in case"

/** Somewhere for money that is left over. */
data class Place(val card: String? = null, val goal: String? = null, val name: String, val why: String, val most: Long)

/** A month of bills, in hundreds: enough to fall back on for a start. */
fun MoneyData.monthOfBills(today: LocalDate): Long =
    counted(figures(today).found).filter { !it.income }.map { it.aYear() }.total().value.let { maxOf(500_00L, (it / 12 + 99_99) / 100_00 * 100_00) }

/** What could be put away now, after every bill and goal, with a quarter more than usual left to spend each day. */
fun MoneyData.toSpare(today: LocalDate): Cents {
    if (places(today).isEmpty()) return Cents.ZERO
    val f = figures(today)
    val o = f.outlook?.takeIf { plan.ready && !it.isShort && it.pull == null && slip == null } ?: return Cents.ZERO
    val usual = usualDay(pots(), counted(f.found), notSpending()) ?: return Cents.ZERO
    return o.spare(maxOf(Cents.dollars(10), Cents(usual.value * 5 / 4)), today)
}

/** The best place first: a card costs the most, then what has a day, then something to fall back on. */
fun MoneyData.places(today: LocalDate): List<Place> {
    val cards = accounts.filter { it.kind == Kind.CARD && (it.carried ?: 0) > it.aside }.sortedBy { it.carried }
        .map { Place(card = it.id, name = it.called, why = "What stays on a card costs interest, so this comes first.", most = it.carried!! - it.aside) }
    val fund = goals.find { it.name == JUST_IN_CASE }
    val month = monthOfBills(today)
    fun of(g: Goal, why: String) = Place(goal = g.id, name = g.name, why = why, most = g.left(today))
    val open = goals.filter { it.left(today) > 0 && it.id != fund?.id }
    val dated = open.filter { (it.sort == Sort.DAY || it.sort == Sort.EVENT) && it.by != null && it.by >= today.toEpochDay() }.sortedBy { it.by }.map { of(it, "Its day is coming, and there's still some to go.") }
    val back = when {
        fund == null -> Place(name = JUST_IN_CASE, why = "For a surprise. About a month of bills is a good start.", most = month)
        fund.left(today) > 0 -> of(fund, "For a surprise, so it doesn't end up on a card.")
        else -> null
    }
    // Money the government adds to is worth more than a tax saved.
    val resp = open.mapNotNull { g -> g.grant(today)?.takeIf { it.more >= Cents.dollars(1) && !it.depends }?.let { of(g, "The government adds a fifth, up to about ${it.more.asDollars()} more this year.").let { p -> p.copy(most = minOf(p.most, g.grant(today)!!.put.value)) } } }
    val tfsa = open.filter { it.isTfsa }.map { g -> of(g, g.room(today)?.let { "What it earns there is tax-free. You can put in ${it.left.asDollars()} this year." } ?: "What it earns there is tax-free. Check your room first.") }
    val rest = open.filter { it.tfsa == null && it.sort != Sort.DAY && it.sort != Sort.EVENT }.map { of(it, "Gets you there sooner.") }
    return cards + dated + listOfNotNull(back) + resp + tfsa + rest
}

/** [cents] of what is left over goes to [p]. It stays in chequing, out of the number, until it is moved or paid. */
fun MoneyData.give(p: Place, cents: Long, today: LocalDate): MoneyData {
    val c = minOf(cents, p.most)
    return when {
        p.card != null -> card(p.card) { a -> if (a.plans) a.copy(aside = a.aside + c) else a }.let { if (it.account(p.card)?.plans == true) it else it.clear(p.card, 5_00, today).card(p.card) { a -> a.copy(aside = a.aside + c) } }
        p.goal != null -> goal(p.goal) { it.copy(kept = it.kept + c) }
        else -> copy(draft = Goal(name = JUST_IN_CASE, target = p.most, kept = c, sort = Sort.LONG)).withDraft(today)
    }
}

/** Money sitting in savings that could do more somewhere else, in one title and one line. */
fun MoneyData.savingsIdea(today: LocalDate): Pair<String, String>? {
    val put = accounts.filter { it.kind == Kind.SAVINGS && it.fund == null }.sumOf { maxOf(0, it.balance ?: 0) }
    val debt = accounts.filter { it.kind == Kind.CARD && (it.carried ?: 0) > 0 }.minByOrNull { it.carried!! }
    fun d(c: Long) = Cents(c).asDollars()
    if (debt != null) return if (put < 100_00) null else {
        val all = put >= debt.carried!!
        "Your savings could ${if (all) "clear" else "bring down"} ${debt.called}" to
            "There's ${d(put)} in savings and ${d(debt.carried)} left on the card. What stays on a card usually costs more than savings earn. Keep a little for a surprise."
    }
    val room = goals.find { it.isTfsa }?.let { it.room(today)?.left?.value } ?: return null
    val over = minOf(room, put - monthOfBills(today)) / 100_00 * 100_00
    return if (over < 500_00) null else "Some savings could go in your TFSA" to "About ${d(over)} in savings is more than a month of bills. In your TFSA, what it earns is tax-free, and you have the room."
}
