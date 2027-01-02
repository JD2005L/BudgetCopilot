package io.github.jd2005l.budgetcopilot.bank

import io.github.jd2005l.budgetcopilot.Notes
import io.github.jd2005l.budgetcopilot.money.candidates
import io.github.jd2005l.budgetcopilot.money.next
import java.time.temporal.ChronoUnit
import io.github.jd2005l.budgetcopilot.money.aside
import io.github.jd2005l.budgetcopilot.money.together
import io.github.jd2005l.budgetcopilot.money.regular
import io.github.jd2005l.budgetcopilot.money.Planned
import io.github.jd2005l.budgetcopilot.money.AHEAD
import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.jd2005l.budgetcopilot.money.overdue
import io.github.jd2005l.budgetcopilot.Sealed
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Answered
import io.github.jd2005l.budgetcopilot.money.Choice
import io.github.jd2005l.budgetcopilot.money.Due
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Outlook
import io.github.jd2005l.budgetcopilot.money.Pay
import io.github.jd2005l.budgetcopilot.money.Payer
import io.github.jd2005l.budgetcopilot.money.Pot
import io.github.jd2005l.budgetcopilot.money.Regular
import io.github.jd2005l.budgetcopilot.money.Remembered
import io.github.jd2005l.budgetcopilot.money.Rhythm
import io.github.jd2005l.budgetcopilot.money.Room
import io.github.jd2005l.budgetcopilot.money.Saving
import io.github.jd2005l.budgetcopilot.money.tfsaRoom
import io.github.jd2005l.budgetcopilot.money.Statement
import io.github.jd2005l.budgetcopilot.money.bankKeyOf
import io.github.jd2005l.budgetcopilot.money.keyOf
import io.github.jd2005l.budgetcopilot.money.olderKeyOf
import io.github.jd2005l.budgetcopilot.money.withoutReferences
import io.github.jd2005l.budgetcopilot.money.cardDue
import io.github.jd2005l.budgetcopilot.money.eachPayday
import io.github.jd2005l.budgetcopilot.money.mainPay
import io.github.jd2005l.budgetcopilot.money.merge
import io.github.jd2005l.budgetcopilot.money.missed
import io.github.jd2005l.budgetcopilot.money.moves
import io.github.jd2005l.budgetcopilot.money.newPayers
import io.github.jd2005l.budgetcopilot.money.outlook
import io.github.jd2005l.budgetcopilot.money.Tap
import io.github.jd2005l.budgetcopilot.money.notBills
import io.github.jd2005l.budgetcopilot.money.paymentsOnTheWay
import io.github.jd2005l.budgetcopilot.money.readAlert
import io.github.jd2005l.budgetcopilot.money.unconfirmed
import io.github.jd2005l.budgetcopilot.money.wentOut
import java.time.Instant
import java.time.ZoneId
import io.github.jd2005l.budgetcopilot.money.paydays
import io.github.jd2005l.budgetcopilot.money.regulars
import io.github.jd2005l.budgetcopilot.money.Fund
import io.github.jd2005l.budgetcopilot.money.Grant
import io.github.jd2005l.budgetcopilot.money.respGrant
import io.github.jd2005l.budgetcopilot.money.respLeft
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SavedEntry(val day: Long, val cents: Long, val name: String, val id: String? = null, val pending: Boolean = false, /** Who someone said it came from, see [Entry.from]. */ val from: String? = null)

/** One account's place in the app. [id] is only its kind and a number, so it can be shown to anyone. */
@Serializable
data class Account(
    val entries: List<SavedEntry> = emptyList(),
    val balance: Long? = null,
    val balanceDay: Long? = null,
    val id: String = "",
    val kind: Kind = Kind.CHEQUING,
    val name: String = "",
    /** The last four digits of its number, once a file has said so. */
    val ending: String? = null,
    /** The day a file for it was last brought in: everything before that is known. */
    val checked: Long? = null,
    /** For a card that isn't paid off each month: what was owed when that was said, or less since. */
    val carried: Long? = null,
    /** For a card: the day of the month it has to be paid by. */
    val dueDay: Int? = null,
    /** For a card with something [carried]: what each payday sets aside to clear it. 0 while there is no plan. */
    val each: Long = 0,
    /** Set aside for that and still in chequing. */
    val aside: Long = 0,
    /** Paydays through this day have been counted. */
    val counted: Long = 0,
    /** The bank has nothing to download for it. It is linked all the same, by typing its balance. */
    val noFile: Boolean = false,
    /** Left out of the visits to the bank, because someone turned it off there. */
    val skip: Boolean = false,
    /** What someone calls it themselves. [name] is what to look for at the bank. */
    val nick: String? = null,
    /** Its balance when the goals in it were last looked at. */
    val goalsSeen: Long? = null,
    /** Moved here from chequing, as someone said on [comingDay], and not in [balance] yet. */
    val coming: Long = 0,
    val comingDay: Long = 0,
    /** The part of it that was typed, and hasn't been seen leaving chequing. */
    val tapped: Long = 0,
    /** For a card: [balance] is what the bank owes, not what is owed to it. */
    val credit: Boolean = false,
    /** Its balance was typed, and has moved since by what a download showed. Whether those were in it already, only the bank's page can say. */
    val ask: Boolean = false,
    /** Between these days a download may be missing: the balances before and after don't add up, or nobody knows. */
    val gapFrom: Long? = null,
    val gapTo: Long? = null,
) {
    /** What is owed on a card, whichever sign the balance has: a bank writes it with a minus, people without. */
    val owing get() = if (credit) 0 else Math.abs(balance ?: 0)
    val called get() = nick ?: name


    /** False for a place that was only just made, with nothing known about it. */
    val linked get() = entries.isNotEmpty() || noFile || balance != null
}

/** What someone has said about pay or a bill, by its key (see [keyOf][io.github.jd2005l.budgetcopilot.money.keyOf]). */
@Serializable
data class Said(val off: Boolean = false, val rhythm: Rhythm? = null, val name: String? = null, /** To be cancelled. */ val unused: Boolean = false,
    /** What this pay is, once someone has said so. */
    val pay: Pay? = null,
    /** The day that was said. */
    val asked: Long? = null,
    /** Only pay from this day on counts: that's when it started, or started again. */
    val since: Long? = null,
    /** The last day of a job, or of anything else that paid. */
    val ended: Long? = null,
    /** The day someone looked at what was found and said it is right. */
    val sure: Long? = null,
    /** A bill due up to this day that never showed up won't come any more: paid another way, or skipped. */
    val skipped: Long? = null,
) {
    /** Left out of the number. */
    val out get() = off || ended != null
}

/** A bill or a cost someone typed in. Null for [rhythm] means one time only. */
@Serializable
data class PlannedBill(val id: String, val name: String, val cents: Long, val first: Long, val rhythm: Rhythm? = null, val skipped: Long? = null)

/** The choices behind the daily amount. */
@Serializable
data class Plan(
    val ready: Boolean = false,
    /** Kept out of the number right now: the safety floor, as far as it has been built. */
    val cushion: Long = 100_00,
    val said: Map<String, Said> = emptyMap(),
    /** How far the floor should grow. Null: nobody has said, see [floorTo]. */
    val floor: Long? = null,
    /** It never gives way further than this. */
    val floorBase: Long = 0,
    /** What each payday adds to it. Worked out again with every change. */
    val floorStep: Long = 0,
    /** How far it had been built before some of it was needed. */
    val floorBuilt: Long = 0,
    /** Paydays through this day have been counted. 0 until the floor has started. */
    val floorCounted: Long = 0,
)

/** The kinds of goals. They differ in the questions asked, and in what happens once the day is there. */
@Serializable
enum class Sort { THING, DAY, EVENT, LONG, TFSA, RESP }

/** Put into the account, or taken out with a minus. */
@Serializable
data class Put(
    val day: Long,
    val amount: Long,
    /** The transactions it was found in, see [TfsaMove.key][io.github.jd2005l.budgetcopilot.money.TfsaMove.key]. None when it was typed. */
    val from: List<String> = emptyList(),
    /** What the account was said to be worth had this in it already. */
    val within: Boolean = false,
    /** How much of it had been set aside in chequing. */
    val held: Long = 0,
)

/** What is known about someone's tax-free savings account. They say how it starts; what goes in and out after [since] is found in the transactions. */
@Serializable
data class Tfsa(
    /** On January 1 of [year]. Null when they don't know. */
    val room: Long? = null,
    val year: Int = 0,
    val puts: List<Put> = emptyList(),
    /** When someone last looked at what it is worth. */
    val seen: Long? = null,
    /** What it has made by itself, as far as that can be told. */
    val grown: Long = 0,
    /** Up to and with this day, they said themselves what went in. */
    val since: Long? = null,
    /** When they first said what it is worth. */
    val first: Long? = null,
    /** Names of transfers that are always for it. */
    val always: Set<String> = emptySet(),
    /** Transactions that weren't for it. */
    val no: Set<String> = emptySet(),
    /** Set when it is an education plan instead, which counts the same way but has other rules. */
    val resp: Resp? = null,
) {
    val fund get() = if (resp == null) Fund.TFSA else Fund.RESP
}

/** An education plan for one child. Amounts are from before January 1 of [Tfsa.year], and null when they aren't known. */
@Serializable
data class Resp(val born: Int = 0, /** Put in by the family. */ val put: Long? = null, /** Grants that came. */ val grant: Long? = null)

/** Something being saved for. What is [kept] is still in chequing; what is [moved] isn't. For a TFSA, [moved] is what it is worth. */
@Serializable
data class Goal(
    val id: String = "",
    val name: String = "",
    val target: Long = 0,
    /** Null when there is no rush. */
    val by: Long? = null,
    val each: Long = 0,
    val kept: Long = 0,
    val moved: Long = 0,
    /** Paydays through this day have been counted. */
    val counted: Long = 0,
    val paused: Boolean = false,
    val sort: Sort = Sort.THING,
    val tfsa: Tfsa? = null,
    /** Adds nothing while a card is being cleared, and goes on by itself after that. */
    val waits: Boolean = false,
    /** The account it is put away in, or [STAYS]. Null: nobody has been asked. */
    val into: String? = null,
    /** The day that was said. */
    val intoDay: Long? = null,
    /** What someone wants each payday to add at least. Null: not known, from before 0.16.0. */
    val chosen: Long? = null,
    /** What [each] was before the app last changed it, and when. */
    val was: Long = 0,
    val wasDay: Long = 0,
    /** Taken off again on [lostDay], because the account had less in it. */
    val lost: Long = 0,
    val lostDay: Long = 0,
) {
    val saved get() = kept + moved

    val isTfsa get() = tfsa != null && tfsa.resp == null
    val resp get() = tfsa?.resp
    private val inOut get() = tfsa?.puts.orEmpty().filter { resp == null || LocalDate.ofEpochDay(it.day).year >= tfsa!!.year }.map { LocalDate.ofEpochDay(it.day) to Cents(it.amount) }

    fun room(today: LocalDate): Room? =
        if (resp != null) resp?.put?.let { Room(respLeft(Cents(it), inOut, today), Cents.ZERO, januaryKnown = true, upToDate = true) }
        else tfsa?.room?.let { r -> tfsaRoom(Cents(r), tfsa.year, inOut, today) }

    fun grant(today: LocalDate): Grant? = resp?.let { respGrant(it.born, it.grant?.let(::Cents), tfsa!!.year, inOut, today) }

    /** What can still be set aside. For a TFSA that is never more than its room. */
    fun left(today: LocalDate): Long {
        val toGo = if (tfsa != null && target == 0L) NO_END else maxOf(0, target - saved)
        return minOf(toGo, room(today)?.let { maxOf(0, it.left.value - kept) } ?: NO_END)
    }
}

/** For a TFSA with nothing to reach: more than anyone's. */
private const val NO_END = 1_000_000_00L

/** Something went in or came out. What waits in chequing for it goes first. */
fun Goal.put(cents: Long, today: LocalDate): Goal {
    val held = if (cents > 0) minOf(kept, cents) else 0
    return copy(kept = kept - held, moved = maxOf(0, moved + cents), tfsa = tfsa?.copy(puts = tfsa.puts + Put(today.toEpochDay(), cents, held = held)))
}

/** What it is worth now. The difference is what it made by itself, once there was something to compare with. */
fun Goal.worth(cents: Long, today: LocalDate) =
    copy(moved = cents, tfsa = tfsa?.copy(seen = today.toEpochDay(), first = tfsa.first ?: tfsa.seen ?: today.toEpochDay(), grown = if (tfsa.seen == null) 0 else tfsa.grown + cents - moved))

/** Days that are the same for everyone, so nobody has to look them up. */
fun knownDay(name: String, today: LocalDate): LocalDate? {
    val find: (Int) -> LocalDate = when (name) {
        "Christmas" -> { y -> LocalDate.of(y, 12, 25) }
        "Mother's Day" -> { y -> LocalDate.of(y, 5, 1).with(TemporalAdjusters.dayOfWeekInMonth(2, DayOfWeek.SUNDAY)) }
        "Father's Day" -> { y -> LocalDate.of(y, 6, 1).with(TemporalAdjusters.dayOfWeekInMonth(3, DayOfWeek.SUNDAY)) }
        else -> return null
    }
    return find(today.year).takeIf { it > today } ?: find(today.year + 1)
}

/** The day has come and the money is spent. A day that comes back starts over for the next one. */
fun Goal.spent(today: LocalDate, pay: Regular?): Goal {
    val was = by?.let(LocalDate::ofEpochDay)
    if (sort != Sort.DAY || was == null) return copy(kept = 0, moved = 0)
    val next = knownDay(name, maxOf(was, today)) ?: generateSequence(was.plusYears(1)) { it.plusYears(1) }.first { it > today }
    return copy(kept = 0, moved = 0, by = next.toEpochDay(), each = eachPayday(Cents(target), pay, today, next).value)
}

@Serializable
data class Alert(val at: Long, val title: String, val text: String, /** What someone said about it: it counts, or it doesn't. Null: the wording decides. */ val counts: Boolean? = null)

/** What it said went out, if that is what it's about. */
fun Alert.tap(): Tap? {
    val all = "$title. $text"
    val amount = readAlert(all).amount?.takeIf { it > Cents.ZERO } ?: return null
    return if (counts ?: wentOut(all)) Tap(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate(), amount, readAlert(text.ifBlank { title }).where, at) else null
}

/** What happened on the way through the bank's site. Files are described with everything personal already hidden. */
@Serializable
data class Check(val steps: Map<String, String> = emptyMap(), val files: List<String> = emptyList(), val answers: Map<String, String> = emptyMap(),
    /** What happened while the app repeated someone's taps, in words that can be shared. */
    val repeated: List<String> = emptyList(),
)

@Serializable
data class MoneyData(
    /** How versions before 0.4.0 kept them: one of each kind. Only ever read, see [upToDate]. */
    @SerialName("accounts") val before: Map<Kind, Account> = emptyMap(),
    @SerialName("all_accounts") val accounts: List<Account> = emptyList(),
    val alerts: List<Alert> = emptyList(),
    val check: Check = Check(),
    val plan: Plan = Plan(),
    val goals: List<Goal> = emptyList(),
    /** A goal that is still being set up. */
    val draft: Goal? = null,
    /** What there has been a reminder for, and when. */
    val told: Map<String, Long> = emptyMap(),
    /** When the weekly look was last done. It starts counting once there is a number. */
    val weekDone: Long? = null,
    /** The number that was being followed, and through which day spending has been held against it. */
    val pace: Pace? = null,
    /** Spent more than that, and nobody has said yet how to make it up. */
    val slip: Slip? = null,
    val catchUp: CatchUp? = null,
    /** What was said about transfers out of chequing. */
    val sent: List<Sent> = emptyList(),
    val second: Second = Second(),
    /** When something was last suggested, so that it doesn't keep coming back. */
    val offered: Map<String, Long> = emptyMap(),
    /** Bills and costs someone typed in. */
    val planned: List<PlannedBill> = emptyList(),
    /** Since when money is put aside for a bill that comes seldom, by its key. */
    val asides: Map<String, Long> = emptyMap(),
    val latest: Change? = null,
    /** The bank's Quicken file was held against its CSV and says the same, so one file for each account is enough. */
    val quicken: Boolean = false,
    /** How someone got each account's file at the bank, for doing it again (see [Route]). */
    val routes: List<Route> = emptyList(),
) {
    val isEmpty get() = this == MoneyData()
    val hasEntries get() = accounts.any { it.entries.isNotEmpty() || it.noFile }

    fun account(id: String?) = accounts.find { it.id == id }

    fun upToDate(): MoneyData = if (before.isEmpty()) this else {
        val moved = before.entries.fold(copy(before = emptyMap())) { d, (kind, _) -> d.withSpace(kind) }
        moved.copy(accounts = moved.accounts.map { a -> before[a.kind]?.let { a.copy(entries = it.entries, balance = it.balance, balanceDay = it.balanceDay) } ?: a })
    }.withPayees()

    /** A payee with a reference in its name was another one each time. What was said about any of them now goes for all its lines. */
    private fun withPayees(): MoneyData {
        val now = accounts.flatMap { it.entries }.map { it.open() }.associate { olderKeyOf(it) to bankKeyOf(it) }.filter { (old, new) -> old != new }
        if (now.isEmpty()) return this
        fun key(k: String) = now[k] ?: k
        val said = plan.said.entries.groupBy { key(it.key) }.mapValues { (k, l) -> (l.find { it.key == k } ?: l.maxBy { it.value.asked ?: 0 }).value }
        return copy(
            accounts = accounts.map { a -> a.copy(entries = a.entries.map { e -> if (e.from == null) e else e.copy(from = key(e.from)) }) },
            plan = plan.copy(said = said),
            goals = goals.map { g -> g.tfsa?.let { t -> g.copy(tfsa = t.copy(always = t.always.map(::key).toSet())) } ?: g },
            second = second.copy(open = second.open.map { f -> f.copy(keys = f.keys.map(::key)) }, no = second.no.map { f -> f.copy(keys = f.keys.map(::key)) }.toSet()),
        )
    }
}

/** An empty place for one more account of a kind: "Chequing", then "Chequing 2". */
fun MoneyData.withSpace(kind: Kind, name: String? = null): MoneyData {
    val number = (1..99).first { n -> accounts.none { it.id == "$kind-$n" } }
    val space = Account(id = "$kind-$number", kind = kind, name = name ?: if (number == 1) kind.label else "${kind.label} $number")
    return copy(accounts = (accounts + space).sortedBy { it.kind })
}

/** The same ones each time, for as long as the list is the same. */
fun Account.opened(): List<Entry> = OPENED.of(entries) { entries.map { it.open() } }
private val OPENED = Remembered<List<Entry>>(24)

fun SavedEntry.open() = Entry(LocalDate.ofEpochDay(day), Cents(cents), name, id, pending, from)
internal fun Entry.saved() = SavedEntry(date.toEpochDay(), amount.value, name, id, pending, from)

/**
 * Which account a statement belongs to. The number in the file settles it, then the account it was
 * downloaded for, unless the file says it is another kind. Null means there is no place for it yet.
 */
fun place(data: MoneyData, asked: String?, s: Statement): String? {
    val possible = data.accounts.filter { s.kind == null || it.kind == s.kind || it.kind == Kind.OTHER }
    if (s.ending != null) possible.find { it.ending == s.ending }?.let { return it.id }
    val free = possible.filter { s.ending == null || it.ending == null }
    return (free.find { it.id == asked } ?: free.firstOrNull().takeIf { s.kind != null })?.id
}

/** The same list downloaded again for a second account, by going to the wrong page: the account it really is. */
fun alreadyIn(data: MoneyData, asked: String?, s: Statement): Account? {
    if (s.ending != null || s.entries.size < 3) return null
    fun shared(a: Account): Int {
        val have = a.entries.map { Triple(it.day, it.cents, it.name) }.toSet()
        return s.entries.count { Triple(it.date.toEpochDay(), it.amount.value, it.name) in have }
    }
    if (data.account(asked)?.let(::shared).let { it != null && it > 0 }) return null
    return data.accounts.filter { it.id != asked }.find { shared(it) * 2 > s.entries.size }
}

/** [data] with a statement added to an account, and how many of its entries were new. [today] when it was only just downloaded. */
fun add(data: MoneyData, id: String, s: Statement, today: LocalDate? = null): Pair<MoneyData, Int> {
    val old = data.account(id) ?: return data to 0
    val have = old.entries.map(SavedEntry::open)
    val all = follow(merge(have, s.entries), have)
    val on = (s.balanceOn ?: s.entries.maxOfOrNull { it.date })?.toEpochDay()
    val newer = s.balance != null && (old.balanceDay == null || on == null || on >= old.balanceDay)
    // A file without a balance still moves the one that is known, by what has come in since.
    fun since(list: List<Entry>) = old.balanceDay?.let { d -> list.filter { it.date.toEpochDay() >= d }.sumOf { it.amount.value } } ?: 0
    val moved = if (old.kind.owed && (old.balance ?: 0) > 0 && !old.credit || old.credit && (old.balance ?: 0) < 0) since(have) - since(all) else since(all) - since(have)
    val reckoned = old.balance?.plus(moved)
    val balance = if (newer) s.balance?.value else reckoned
    val adds = reckoned != null && balance != null && Math.abs(Math.abs(reckoned) - Math.abs(balance)) <= 1_00
    // Paid more than was owed: the balance went through zero. It only counts as that when the sums agree, because a file says it with either sign.
    val credit = old.kind.owed && adds && reckoned != 0L && if (old.balance == 0L) moved > 0 else if ((reckoned > 0) == (old.balance > 0)) old.credit else !old.credit
    val from = s.entries.minOfOrNull { it.date.toEpochDay() }
    val gap = have.isNotEmpty() && from != null && from > old.known + 9 && !(newer && adds)
    val filled = old.gapTo != null && from != null && from < old.gapTo
    val account = old.copy(
        entries = all.map { it.saved() },
        balance = balance,
        balanceDay = if (newer) on else old.balanceDay,
        ending = old.ending ?: s.ending,
        checked = today?.toEpochDay() ?: old.checked,
        noFile = all.isEmpty(),
        credit = credit,
        ask = !newer && balance != null && (old.ask || moved != 0L),
        gapFrom = if (gap) old.known else old.gapFrom.takeIf { !filled },
        gapTo = if (gap) from else old.gapTo.takeIf { !filled },
    ).carrying(old.carried?.let { c -> minOf(c, lowest(if (credit) 0 else Math.abs(balance ?: c), old, if (all.size > have.size) all else emptyList())) })
    return data.copy(accounts = data.accounts.map { if (it.id == id) account else it }) to maxOf(0, all.size - have.size)
}

/** Someone looked, and the bank has nothing to download for it, or nothing new. */
fun MoneyData.nothingIn(id: String, today: LocalDate) =
    copy(accounts = accounts.map { if (it.id == id) it.copy(noFile = it.entries.isEmpty(), checked = today.toEpochDay()) else it })

/** One added later says nothing yet, so the number stays as it is until it is linked. */
private fun MoneyData.counts(a: Account) = a.linked || !plan.ready

/** The accounts the daily amount is made of. One whose balance nobody knows is in there too, because it would change it. */
fun MoneyData.pots(): List<Pot> = accounts.filter { counts(it) }.map { a ->
    Pot(
        a.opened(),
        a.balance?.let { Cents(if (a.credit) 0 else it) },
        LocalDate.ofEpochDay(if (a.skip) maxOf(a.known, accounts.filter { !it.skip }.maxOfOrNull { it.known } ?: 0) else a.known),
        a.kind,
        a.carried?.let(::Cents),
        planned = a.each > 0,
    )
}

/** Everything up to this day is known. For one that is left out of the visits, nothing is taken to have changed since. */
private val Account.known get() = maxOf(balanceDay ?: 0, entries.maxOfOrNull { it.day } ?: 0, checked ?: 0)

/** When this card has to be paid, once someone has said which day. */
fun MoneyData.due(a: Account, today: LocalDate): Due? = a.dueDay?.let {
    // The very same entries, because that is how moves are told apart.
    val pots = pots()
    cardDue(it, accounts.filter { counts(it) }.indexOf(a).let { i -> if (i < 0) emptyList() else pots[i].entries }, moves(pots), today)
}

/** A card that has to be paid in the next days, with no payment seen. */
data class CardDue(val id: String, val name: String, val on: LocalDate, /** All that is there for it. Null when some stays on it and there is no plan. */ val pay: Cents? = null)

fun MoneyData.cardsDue(today: LocalDate): List<CardDue> = paidSince(today).let { paid -> accounts.mapNotNull { a ->
    // Nothing owed, nothing to pay. What is owed can have either sign: banks write it with a minus, people without.
    if (a.balance == 0L || a.credit || a.id in paid) null
    else due(a, today)?.takeIf { it.paid == null && it.on <= today.plusDays(4) }?.let { CardDue(a.id, a.called, it.on, a.toPay()?.takeIf { p -> p > Cents.ZERO }) }
} }

/** Cards with a payment on its way, as chequing shows. Only one from the last weeks is for the payment that is due now. */
private fun MoneyData.paidSince(today: LocalDate): Set<String> {
    val counted = accounts.filter { counts(it) }
    return paymentsOnTheWay(pots()).filterValues { l -> l.any { it.date > today.minusDays(24) } }.keys.map { counted[it].id }.toSet()
}

/** Accounts that have to have a balance before there can be a number. */
fun MoneyData.unknown(): List<Account> = accounts.filter { (it.kind == Kind.CHEQUING || it.kind == Kind.CARD) && it.balance == null && counts(it) }

/** What the screens show: everything regular that was found, what is left after someone's corrections, and the number. */
class Figures(val found: List<Regular>, val outlook: Outlook?)

/** What went out by bank alerts and no download has shown yet. */
fun MoneyData.unconfirmed(today: LocalDate): List<Tap> = alerts.mapNotNull { it.tap() }.let { if (it.isEmpty()) it else unconfirmed(it, pots(), today) }

/** What became of an alert. */
enum class Told { /** It isn't about money that went out. */ NOT, /** Off the number, and no download has shown it yet. */ COUNTS, /** Money for it was set aside before. */ BILL, /** A download has shown it, or should have by now. */ SETTLED }

fun MoneyData.told(today: LocalDate): Map<Long, Told> {
    val open = unconfirmed(today).map { it.at }.toSet()
    val off = notBills(unconfirmed(today), counted(figures(today).found), today).map { it.at }.toSet()
    return alerts.associate { it.at to if (it.tap() == null) Told.NOT else if (it.at in off) Told.COUNTS else if (it.at in open) Told.BILL else Told.SETTLED }
}

/** Payments to a card that left chequing, while the card's own list is older: what is owed on it is less by now. */
fun MoneyData.withPayments(): MoneyData {
    val counted = accounts.filter { counts(it) }
    val paid = paymentsOnTheWay(pots()).entries.associate { (i, l) -> counted[i].id to l.sumOf { -it.amount.value } }
    return if (paid.isEmpty()) this else copy(accounts = accounts.map { a ->
        val p = paid[a.id] ?: return@map a
        if (a.credit) return@map a
        val owed = maxOf(0, a.owing - p)
        a.copy(balance = if (a.balance!! < 0) -owed else owed).carrying(a.carried?.let { minOf(it, owed) })
    })
}

/** [alerts] off: only what downloads have shown, without guesses for the days since, for what is kept and compared over time. */
fun MoneyData.figures(today: LocalDate, spend: Cents = Cents.ZERO, on: LocalDate = today, alerts: Boolean = true): Figures {
    val data = withPayments()
    val pots = data.pots()
    val found = regulars(pots, plan.said.mapValues { Choice(rhythm = it.value.rhythm, since = it.value.since?.let(LocalDate::ofEpochDay), skipped = it.value.skipped?.let(LocalDate::ofEpochDay), sure = it.value.sure != null || it.value.name != null) })
        .map { r -> r.copy(name = plan.said[r.key]?.name ?: plainName(r.name)) }
        .let { together(it, data.typedBills(pots)) }
    // The floor grows with each payday, so that is no money to spend either.
    val floor = Saving(Cents.ZERO, Cents(plan.floorStep), Cents(maxOf(0, plan.floorTo - plan.cushion)), goal = false)
    val counted = counted(found)
    val taps = if (alerts) notBills(unconfirmed(today), counted, today) else emptyList()
    return Figures(found, outlook(pots, counted, Cents(plan.cushion), today, data.savings(today) + floor + data.forBills(counted, today).map { it.second }, spend, on, pull(today), taps, if (alerts) usual(found) ?: Cents.ZERO else Cents.ZERO))
}

internal fun MoneyData.typedBills(pots: List<Pot>): List<Regular> {
    val used = mutableSetOf<Entry>()
    return planned.mapNotNull { p -> Planned(p.id, p.name, Cents(p.cents), LocalDate.ofEpochDay(p.first), p.rhythm, p.skipped?.let(LocalDate::ofEpochDay)).regular(pots, used) }
}

/** Bills too far ahead for the number to see, and what is put aside for each. Once one is near, the number counts it whole. */
fun MoneyData.forBills(counted: List<Regular>, today: LocalDate): List<Pair<Regular, Saving>> {
    val pay = mainPay(counted)
    return counted.filter { !it.income && it.farOff(today) }.map { it to aside(it.estimate, asides[it.key]?.let(LocalDate::ofEpochDay) ?: today, it.next(), pay, today) }
}

private fun Regular.farOff(today: LocalDate) = (rhythm.seldom || once) && overdue() == null && next() > today.plusDays(AHEAD)

/** Putting aside starts when a bill is first known, and again each time it was paid. */
private fun MoneyData.withAsides(today: LocalDate): MoneyData {
    if (!plan.ready) return this
    val far = counted(figures(today).found).filter { !it.income && (it.rhythm.seldom || it.once) }
    if (far.isEmpty() && asides.isEmpty()) return this
    return copy(asides = far.associate { r ->
        val paid = r.seen.last().date.takeIf { it <= today && it < r.next() }?.toEpochDay()
        val was = asides[r.key]
        // One that was found in the past starts now: there is no money put aside for it yet.
        r.key to if (was == null) today.toEpochDay() else maxOf(was, paid ?: 0)
    })
}

/** What goals and cards that are being cleared keep out of the number. */
internal fun MoneyData.savings(today: LocalDate): List<Saving> =
    goals.map { Saving(Cents(it.kept), Cents(if (rests(it)) 0 else it.each), Cents(it.left(today))) } + accounts.filter { it.plans }.map(Account::saving)

/** Without the ones someone has said no to, and without a regular transfer to the TFSA that a goal is already setting money aside for. */
fun MoneyData.counted(found: List<Regular>): List<Regular> {
    val saving = goals.filter { it.tfsa != null && it.each > 0 && !rests(it) }.mapNotNull { it.tfsa }
    val left = found.filter { plan.said[it.key]?.out != true && (it.income || saving.none { t -> t.fund.says(it.key) || it.key in t.always }) }
    val late = left.filter { it.income && it.missed() }
    if (late.isEmpty()) return left
    // Someone else pays now, and the old pay is overdue. Until someone says how it is, it's safer not to wait for it.
    val new = payers(left)
    return left.filterNot { r -> r in late && new.any { it.key != r.key && it.run.first().date > r.seen.last().date } }
}

private fun MoneyData.payers(counted: List<Regular>) =
    newPayers(pots(), counted, plan.said.mapValues { (_, s) -> Answered(s.off, s.asked?.let(LocalDate::ofEpochDay), s.ended?.let(LocalDate::ofEpochDay), s.name != null) })
        .map { p -> Payer(p.key, plan.said[p.key]?.name ?: plainName(p.name), p.run, p.rhythm, p.pay, p.back) }

/** Pay from someone new, or someone who is back, that nobody has said anything about. Everything already in the app is looked at. */
fun MoneyData.payers(today: LocalDate): List<Payer> = figures(today).found.let { found -> payers(found.filter { plan.said[it.key]?.out != true }) }

/** Found in the transactions, and nobody has looked at them yet: bills, and pay that was there from the start. New pay has its own questions. */
fun MoneyData.unseen(today: LocalDate): List<Regular> {
    val new = payers(today).map { it.key }
    return counted(figures(today).found).filter { r -> r.key !in new && r.key[0] != '=' && plan.said[r.key].let { s -> s == null || s.sure == null && s.name == null && s.rhythm == null && s.asked == null } }
}

fun MoneyData.seen(keys: List<String>, today: LocalDate): MoneyData = keys.fold(this) { d, k -> d.say(k) { it.copy(sure = today.toEpochDay()) } }

/** What this new pay could take the place of: everything that paid before it started. Ones just marked as ended stay on the list. */
fun MoneyData.before(p: Payer, today: LocalDate): List<Regular> =
    figures(today).found.filter { it.income && it.key != p.key && plan.said[it.key]?.off != true && it.seen.first().date < p.run.first().date }

/** A bill that should have shown up in a download by now, and still has its money set aside. */
fun MoneyData.lateBills(today: LocalDate): List<Regular> = counted(figures(today).found).filter { it.overdue() != null }

/** Large, the same each time, about a month apart, and from a payee that also has other lines, such as an e-transfer. It could be rent. Only someone can say. */
fun MoneyData.maybeBill(today: LocalDate): Entry? {
    val found = figures(today).found
    val known = found.flatMap { it.seen }.toSet()
    val keys = found.map { it.key }.toSet()
    val pots = pots()
    val moved = moves(pots, all = true)
    val not = notSpending()
    return candidates(pots).flatMap { it.second.entries }.filter { (k, _) -> k[0] == '-' && k !in keys && k !in not && plan.said[k]?.out != true }.flatMap { it.value }
        .filter { it !in known && it !in moved && it.amount <= Cents.dollars(-250) }.groupBy { it.amount }.values.mapNotNull { same ->
            val days = same.sortedBy { it.date }
            days.last().takeIf { l -> days.size > 1 && ChronoUnit.DAYS.between(days[days.size - 2].date, l.date) in 25..36 && l.date > today.minusDays(45) }
        }.minByOrNull { it.amount }
}

/** Pay that should have been here by now. */
fun MoneyData.latePay(today: LocalDate): Regular? = counted(figures(today).found).find { it.income && it.missed() }

/** The key of someone who pays or is paid, by the name someone gave them. */
fun payerKey(name: String, income: Boolean = true) = (if (income) "+@" else "-@") + name.trim().lowercase()

/**
 * Says who a deposit came from, or what a payment was for. With [after], so did the ones that came later with the same words from the bank,
 * which is what happens when a new job is paid through the same service.
 */
fun MoneyData.cameFrom(e: SavedEntry, name: String, after: Boolean): MoneyData {
    // Someone who pays already keeps their own key, so that it all ends up together.
    val key = figures(LocalDate.now()).found.find { it.income == e.cents > 0 && it.name.equals(name.trim(), ignoreCase = true) }?.key ?: payerKey(name, e.cents > 0)
    val bank = bankKeyOf(e.open())
    val was = e.from
    fun theirs(o: SavedEntry) = o == e || after && o.day >= e.day && o.from == was && (o.cents > 0) == (e.cents > 0) && bankKeyOf(o.open()) == bank
    return copy(accounts = accounts.map { a -> if (e !in a.entries) a else a.copy(entries = a.entries.map { if (theirs(it)) it.copy(from = key) else it }) })
        .say(key) { it.copy(name = name.trim()) }
}

/** What someone calls a payee, which then goes for every line it has, and for the ones to come. It counts from then on. */
fun MoneyData.named(key: String, name: String, today: LocalDate): MoneyData {
    val called = name.trim()
    called(key, called, today)?.let { return joined(key, it) }
    val next = say(key) { it.copy(name = called.ifEmpty { it.name }, off = false, ended = null) }
    // New pay gets its own questions. Anything else needs to come back some time to be counted.
    return if (next.figures(today).found.any { it.key == key } || next.payers(today).any { it.key == key }) next
    else next.say(key) { it.copy(rhythm = it.rhythm ?: if (key.startsWith("+")) Rhythm.TWO_WEEKS else Rhythm.MONTHLY) }
}

/** The other one that has this name already, as its key. */
fun MoneyData.called(key: String, name: String, today: LocalDate): String? = if (name.isBlank()) null else
    (figures(today).found.map { it.key to it.name } + plan.said.mapNotNull { (k, s) -> s.name?.let { k to it } })
        .firstOrNull { (k, n) -> k != key && k[0] == key[0] && n.trim().equals(name.trim(), ignoreCase = true) && apart(key, k) }?.first

/** Both have been there, and never around the same day. Two that come together are two bills, whatever they are called. */
private fun MoneyData.apart(a: String, b: String): Boolean {
    val (x, y) = listOf(a, b).map { k -> accounts.flatMap { it.entries }.filter { keyOf(it.open()) == k }.map { it.day } }
    return x.isNotEmpty() && y.isNotEmpty() && x.none { d -> y.any { Math.abs(it - d) <= 5 } }
}

/** Two payees that are one employer or bill: every line of [old] goes to [new]. */
fun MoneyData.joined(old: String, new: String): MoneyData {
    val moved = copy(accounts = accounts.map { a -> a.copy(entries = a.entries.map { if (keyOf(it.open()) == old) it.copy(from = new) else it }) })
    val was = plan.said[old]
    return if (was == null || plan.said[new] != null) moved else moved.say(new) { was }
}

/** What just came in goes to the payer or bill someone named for the same words, the one whose last amount is nearest. */
private fun follow(all: List<Entry>, have: List<Entry>): List<Entry> {
    if (have.none { it.from != null }) return all
    val known = have.groupBy(::bankKeyOf).filterValues { l -> l.any { it.from != null } }
    val old = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Entry, Boolean>()).apply { addAll(have) }
    return all.map { e ->
        val same = if (e in old || e.from != null) null else known[bankKeyOf(e)]
        val who = same?.groupBy { it.from }?.map { (_, l) -> l.maxBy { it.date } }
            ?.let { l -> if (l.size == 1) l else l.filter { it.date >= e.date.minusDays(75) } }?.minByOrNull { Math.abs(it.amount.value - e.amount.value) }
        if (who?.from == null) e else e.copy(from = who.from)
    }
}

/** The pay that goals grow with. */
fun MoneyData.goalPay(today: LocalDate): Regular? = mainPay(counted(figures(today).found))

/** Everything that happens by itself: paydays add to goals, to clearing cards and to the safety floor, and spending is held against the number. */
fun MoneyData.settled(today: LocalDate): MoneyData = withAsides(today).withGoals(today).withCards(today).withFloor(today).withPace(today)

private fun MoneyData.withGoals(today: LocalDate): MoneyData {
    if (goals.isEmpty()) return this
    val start = tfsaCounted(today)
    val pay = goalPay(today)
    val now = today.toEpochDay()
    val next = start.goals.map { was ->
        // The day after, what was put away for it has been spent, and saving for the next one starts.
        val g = if (was.sort == Sort.DAY && was.by != null && was.by < now) was.spent(today, pay) else was
        val since = if (pay != null) pay.seen.map { it.date.toEpochDay() }.filter { it > g.counted }
        else paydays(null, LocalDate.ofEpochDay(g.counted), today).map { it.toEpochDay() }
        if (since.isEmpty()) g
        else g.copy(kept = g.kept + if (rests(g)) 0 else minOf(g.left(today), g.each * since.size), counted = minOf(now, since.max()))
    }
    return (if (next == goals) this else copy(goals = next)).withPlaces(today).withEach(pay, today)
}

fun MoneyData.goal(id: String, how: (Goal) -> Goal) = copy(goals = goals.map { if (it.id == id) how(it) else it })

/** The goal being set up joins the others, or takes the place of the one it was made from. */
fun MoneyData.withDraft(today: LocalDate): MoneyData {
    val d = draft ?: return this
    if (goals.any { it.id == d.id }) return goal(d.id) { d }.copy(draft = null)
    val id = "goal-${(1..99).first { n -> goals.none { it.id == "goal-$n" } }}"
    val day = today.toEpochDay()
    return copy(goals = goals + d.copy(id = id, tfsa = d.tfsa?.let { it.copy(since = it.since ?: day) }, counted = (goalPay(today)?.seen?.last()?.date ?: today).toEpochDay()), draft = null)
}

/** A name without the reference numbers a bank puts in it, and without its capitals. */
fun tidy(name: String): String {
    val words = name.replace(Regex("\\S*\\d{3,}\\S*"), " ").trim().ifEmpty { name }.split(Regex("\\s+"))
    return if (name.any { it.isLowerCase() }) words.joinToString(" ")
    else words.joinToString(" ") { it.lowercase().replaceFirstChar(Char::uppercase) }
}

private val AROUND = Regex("payroll|pay|paye|paie|salary|wages?|direct|deposit|dep|bill|payments?|pymt|pmt|paiement|pre-?auth\\w*|authori[sz]ed|pad|pos|purchase|debit|recurring|misc|autopay|inc|ltd|llc|corp|ltee|canada inc", RegexOption.IGNORE_CASE)

/** A first guess at what someone would call it: the payee, without the words a bank puts around it. */
fun plainName(name: String): String {
    val words = tidy(withoutReferences(name)).split(" ")
    fun around(w: String) = w.none(Char::isLetterOrDigit) || w.trim('.', ',', '-', '*', '/', ':').matches(AROUND)
    val left = words.dropWhile(::around).dropLastWhile(::around)
    return if (left.isEmpty()) tidy(name) else left.joinToString(" ").trim(',', '-', '*', '/', ':', ' ')
}

fun MoneyData.say(key: String, how: (Said) -> Said) = copy(plan = plan.copy(said = plan.said + (key to how(plan.said[key] ?: Said()))))

/** A balance someone read off the bank's page. [credit]: on a card, the bank owes it to them. */
fun MoneyData.balanceIs(id: String, cents: Long, today: LocalDate, credit: Boolean = false) =
    copy(accounts = accounts.map { a -> if (a.id == id) a.copy(balance = cents, balanceDay = today.toEpochDay(), credit = credit, ask = false).carrying(a.carried?.let { minOf(it, if (credit) 0 else Math.abs(cents)) }) else a })

/**
 * Everything about money, in one encrypted file. A file that is there and doesn't open is never written over: nothing is saved
 * until someone has said how to go on, and an update that can open it finds it as it was.
 */
class Money private constructor(private val file: Sealed<MoneyData>?, start: MoneyData?, private val onChange: () -> Unit = {}) {
    /** [onChange] is told after every change, on whatever thread made it. */
    constructor(ctx: Context, onChange: () -> Unit) : this(Sealed(ctx, "money", MoneyData.serializer()), onChange)
    private constructor(file: Sealed<MoneyData>, onChange: () -> Unit) : this(file, file.opened(), onChange)

    /** Made-up money: it behaves the same, and is gone when the app closes. */
    constructor(practice: MoneyData) : this(null, practice)

    var data by mutableStateOf(start ?: MoneyData())
        private set

    /** The saved file didn't open. What [data] says is not what there was. */
    var stuck by mutableStateOf(start == null)
        private set

    /** The day everything was removed, while it can still be brought back. */
    var removed by mutableStateOf(file?.removedOn())
        private set

    init {
        if (removed?.let { it < LocalDate.now().minusDays(UNDO_DAYS) } == true) forgetRemoved()
    }

    @Synchronized
    fun change(how: (MoneyData) -> MoneyData) {
        if (stuck) return
        val today = LocalDate.now()
        val next = how(data).settled(today).let { if (it.plan.ready && it.weekDone == null) it.copy(weekDone = today.toEpochDay()) else it }
        if (next == data) return
        file?.writeKeeping(next, today)
        data = next
        onChange()
    }

    /** [all] in the place of everything here, such as from a backup. A file that didn't open is kept next to it. */
    @Synchronized
    fun replace(all: MoneyData) {
        if (stuck) {
            file?.setAside(UNREADABLE)
            stuck = false
        }
        change { all.upToDate() }
    }

    /** The newest copy on this phone that opens, and its day. */
    fun copy(): Pair<LocalDate, MoneyData>? = file?.days()?.firstNotNullOfOrNull { day -> file.readCopy(day).ready()?.let { day to it } }

    /** Off the app at once. For [UNDO_DAYS] days it can be brought back, unless someone says [forgetRemoved]. */
    @Synchronized
    fun forget() {
        file?.run {
            if (there) setAside(REMOVED)
            aside(REMOVED)?.setLastModified(System.currentTimeMillis())
            aside(UNREADABLE)?.delete()
            deleteCopies()
        }
        stuck = false
        data = MoneyData()
        removed = file?.removedOn()
        onChange()
    }

    /** False when it doesn't open any more. */
    @Synchronized
    fun bringBack(): Boolean {
        val was = file?.readAside(REMOVED).ready() ?: return false
        change { was }
        file?.aside(REMOVED)?.delete()
        removed = null
        return true
    }

    @Synchronized
    fun forgetRemoved() {
        file?.aside(REMOVED)?.delete()
        removed = null
        if (file?.there == false) file.delete()
    }

    companion object {
        const val UNDO_DAYS = 30L
        private const val REMOVED = ".removed"
        private const val UNREADABLE = ".unreadable"

        private fun Sealed<MoneyData>.removedOn(): LocalDate? = aside(REMOVED)?.let { Instant.ofEpochMilli(it.lastModified()).atZone(ZoneId.systemDefault()).toLocalDate() }

        /** What was saved, nothing yet, or null when it is there and doesn't open. The phone's keys can be slow to answer after a restart. */
        private fun Sealed<MoneyData>.opened(): MoneyData? {
            if (!there) return MoneyData()
            repeat(3) { i ->
                read().ready()?.let { return it }
                Thread.sleep(100L * (i + 1))
            }
            return null
        }

        private fun MoneyData?.ready(): MoneyData? = try {
            this?.upToDate()
        } catch (e: RuntimeException) {
            Log.w("Money", "couldn't bring it up to date: ${e.javaClass.simpleName}")
            Notes.add("couldn't bring saved data up to date", e)
            null
        }
    }
}
