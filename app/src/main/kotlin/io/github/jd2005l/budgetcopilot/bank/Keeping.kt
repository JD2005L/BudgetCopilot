package io.github.jd2005l.budgetcopilot.bank

import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Regular
import io.github.jd2005l.budgetcopilot.money.TfsaMove
import io.github.jd2005l.budgetcopilot.money.eachPayday
import io.github.jd2005l.budgetcopilot.money.Fund
import io.github.jd2005l.budgetcopilot.money.paydays
import io.github.jd2005l.budgetcopilot.money.tfsaMoves
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** For [Goal.into]: it isn't moved anywhere. */
const val STAYS = ""

/** What someone said about a transfer out of chequing: the account it went to, or [STAYS] for none of them. */
@Serializable
data class Sent(val key: String, val like: String, val to: String)

/** Accounts money can be put away in. */
fun MoneyData.savingPlaces(): List<Account> = accounts.filter { it.kind == Kind.SAVINGS && it.fund != Fund.RESP }

/** Goals nobody has said an account for, or whose account is gone. */
fun MoneyData.homeless(): List<Goal> = goals.filter { it.tfsa == null && (it.into == null || (it.into != STAYS && account(it.into) == null)) }

fun MoneyData.goalsIn(id: String): List<Goal> = goals.filter { it.tfsa == null && it.into == id }

/** What is in it, with what someone says they moved and the bank hasn't shown yet. */
val Account.now: Long? get() = balance?.plus(coming)

/** What is in it for no goal. Null while its balance isn't known. */
fun MoneyData.free(a: Account): Long? = a.now?.let { maxOf(0, it - goalsIn(a.id).sumOf(Goal::moved)) }

/** What has a day comes first, the soonest at the front. */
private val soonest = compareBy<Goal> { it.by ?: Long.MAX_VALUE }

/** Someone moved [cents] of what waits in chequing to [id], or the app saw it go. Goals with a day get it first. */
fun MoneyData.movedTo(id: String, cents: Long, today: LocalDate, only: String? = null): MoneyData {
    var left = cents
    var next = this
    for (g in goalsIn(id).filter { only == null || it.id == only }.sortedWith(soonest)) {
        val part = minOf(left, g.kept)
        left -= part
        if (part > 0) next = next.goal(g.id) { it.copy(kept = it.kept - part, moved = it.moved + part) }
    }
    return next.copy(accounts = next.accounts.map { if (it.id == id) it.copy(coming = it.coming + cents, comingDay = today.toEpochDay(), tapped = it.tapped + if (only != null) cents else 0) else it })
}

/**
 * Keeps goals and the accounts they are in together. More in an account than the last time is what was waiting in chequing for its
 * goals. Less than its goals say means some was taken out, so it comes off again, from what isn't needed soon first.
 */
internal fun MoneyData.withPlaces(today: LocalDate): MoneyData {
    var next = withSent(today)
    for (was in next.accounts.filter { next.goalsIn(it.id).isNotEmpty() && it.balance != null }) {
        val balance = was.balance!!
        val more = maxOf(0, balance - (was.goalsSeen ?: balance))
        // What was said to have been moved shows up now, or it is taken not to have been.
        val late = was.coming > 0 && (was.balanceDay ?: 0) > was.comingDay + WAIT
        // The first balance anyone gives has it in it already.
        val first = was.goalsSeen == null && (was.balanceDay ?: 0) >= was.comingDay
        val coming = if (late || first) 0 else maxOf(0, was.coming - more)
        next = next.movedTo(was.id, maxOf(0, more - was.coming), today)
        next = next.copy(accounts = next.accounts.map { if (it.id == was.id) it.copy(goalsSeen = balance, coming = coming, comingDay = was.comingDay, tapped = minOf(it.tapped, coming)) else it })
        var never = if (late) maxOf(0, was.coming - more) else 0
        var missing = next.goalsIn(was.id).sumOf(Goal::moved) - balance - coming
        for (g in next.goalsIn(was.id).sortedWith(soonest.reversed())) {
            val part = minOf(missing, g.moved)
            if (part <= 0) continue
            missing -= part
            // Said to have been moved, but it never arrived: then it is still in chequing.
            val stayed = minOf(part, never)
            never -= stayed
            next = next.goal(g.id) {
                it.copy(kept = it.kept + stayed, moved = it.moved - part, lost = if (part > stayed) part - stayed else it.lost, lostDay = if (part > stayed) today.toEpochDay() else it.lostDay)
            }
        }
    }
    return next
}

/** A goal with a day adds what it takes to get there: more after something was missed, and what someone chose at least. */
internal fun MoneyData.withEach(pay: Regular?, today: LocalDate): MoneyData = copy(goals = goals.map { g ->
    if (g.by == null || g.tfsa != null || g.each == 0L || rests(g) || g.by <= today.toEpochDay() || g.left(today) == 0L) return@map g
    // No payday left before it: changing the amount would change nothing.
    if (paydays(pay, today, LocalDate.ofEpochDay(g.by)).isEmpty()) return@map g
    val need = eachPayday(Cents(g.left(today)), pay, today, LocalDate.ofEpochDay(g.by)).value
    // Before 0.16.0 nobody asked: more than it takes was a choice.
    val chosen = g.chosen ?: if (g.each > need) g.each else 0
    val each = maxOf(chosen, need)
    if (each == g.each) g.copy(chosen = chosen) else g.copy(chosen = chosen, each = each, was = g.each, wasDay = today.toEpochDay())
})

/** Accounts with goals that have no list of their own, so that only the other end can show what goes in. */
private fun MoneyData.unseen() = accounts.filter { goalsIn(it.id).isNotEmpty() && it.entries.isEmpty() }

private fun MoneyData.out(today: LocalDate): List<TfsaMove> {
    val since = goals.filter { it.tfsa == null }.mapNotNull { it.intoDay }.minOrNull() ?: return emptyList()
    val taken = goals.flatMap { it.tfsa?.puts.orEmpty() }.flatMap { it.from }.toSet() + sent.map { it.key }
    // Every account's own list is in here, so that money between two of them isn't asked about.
    val lists = accounts.filter { !it.kind.owed }.map { a -> a.entries.map { it.open() } }
    return tfsaMoves(emptyList(), lists).maybe.filter { it.amount > Cents.ZERO && it.day.toEpochDay() > since && it.day <= today && it.key !in taken }
}

/** Transfers that nobody has said anything about, and the accounts they could have gone to. */
fun MoneyData.whereTo(today: LocalDate): Pair<List<TfsaMove>, List<Account>>? {
    val to = unseen()
    return if (to.isEmpty()) null else out(today).takeIf { it.isNotEmpty() }?.let { it to to }
}

fun MoneyData.wentTo(m: TfsaMove, id: String, today: LocalDate): MoneyData {
    // It looked like spending until now.
    val over = slip?.takeIf { id != STAYS && m.day.toEpochDay() in it.from..it.to }?.let { it.copy(over = it.over - m.amount.value) }
    val next = copy(sent = sent + Sent(m.key, m.like, id), slip = if (over == null) slip else over.takeIf { it.over > 0 })
    val a = account(id) ?: return next
    val day = m.day.toEpochDay()
    // A balance from after that day has it in it, and so has what someone already said they moved.
    if (day <= (a.balanceDay ?: 0)) return next
    if (a.tapped >= m.amount.value) return next.copy(accounts = next.accounts.map { if (it.id == id) it.copy(tapped = it.tapped - m.amount.value) else it })
    return next.movedTo(id, m.amount.value, m.day)
}

/** The same words twice for the same account, and never for another: then it is known. */
private fun MoneyData.withSent(today: LocalDate): MoneyData {
    if (sent.isEmpty()) return this
    val to = unseen().map { it.id }.toSet()
    val sure = sent.groupBy { it.like }.filterValues { l -> l.size > 1 && l.map { it.to }.distinct().size == 1 && (l[0].to == STAYS || l[0].to in to) }
    return if (to.isEmpty()) this else out(today).fold(this) { d, m -> sure[m.like]?.let { d.wentTo(m, it[0].to, today) } ?: d }
}

private const val WAIT = 7
