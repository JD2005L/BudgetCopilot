package io.github.jd2005l.budgetcopilot.bank

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.jd2005l.budgetcopilot.Sealed
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Entry
import io.github.jd2005l.budgetcopilot.money.Kind
import io.github.jd2005l.budgetcopilot.money.Statement
import io.github.jd2005l.budgetcopilot.money.merge
import java.time.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SavedEntry(val day: Long, val cents: Long, val name: String, val id: String? = null, val pending: Boolean = false)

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
)

@Serializable
data class Alert(val at: Long, val title: String, val text: String)

/** What happened on the way through the bank's site. Files are described with everything personal already hidden. */
@Serializable
data class Check(val steps: Map<String, String> = emptyMap(), val files: List<String> = emptyList(), val answers: Map<String, String> = emptyMap())

@Serializable
data class MoneyData(
    /** How versions before 0.4.0 kept them: one of each kind. Only ever read, see [upToDate]. */
    @SerialName("accounts") val before: Map<Kind, Account> = emptyMap(),
    @SerialName("all_accounts") val accounts: List<Account> = emptyList(),
    val alerts: List<Alert> = emptyList(),
    val check: Check = Check(),
) {
    val isEmpty get() = this == MoneyData()
    val hasEntries get() = accounts.any { it.entries.isNotEmpty() }

    fun account(id: String?) = accounts.find { it.id == id }

    fun upToDate(): MoneyData = if (before.isEmpty()) this else {
        val moved = before.entries.fold(copy(before = emptyMap())) { d, (kind, _) -> d.withSpace(kind) }
        moved.copy(accounts = moved.accounts.map { a -> before[a.kind]?.let { a.copy(entries = it.entries, balance = it.balance, balanceDay = it.balanceDay) } ?: a })
    }
}

/** An empty place for one more account of a kind: "Chequing", then "Chequing 2". */
fun MoneyData.withSpace(kind: Kind): MoneyData {
    val number = (1..99).first { n -> accounts.none { it.id == "$kind-$n" } }
    val space = Account(id = "$kind-$number", kind = kind, name = if (number == 1) kind.label else "${kind.label} $number")
    return copy(accounts = (accounts + space).sortedBy { it.kind })
}

fun SavedEntry.open() = Entry(LocalDate.ofEpochDay(day), Cents(cents), name, id, pending)
private fun Entry.saved() = SavedEntry(date.toEpochDay(), amount.value, name, id, pending)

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

/** [data] with a statement added to an account, and how many of its entries were new. */
fun add(data: MoneyData, id: String, s: Statement): Pair<MoneyData, Int> {
    val old = data.account(id) ?: return data to 0
    val have = old.entries.map(SavedEntry::open)
    val all = merge(have, s.entries)
    val on = (s.balanceOn ?: s.entries.maxOfOrNull { it.date })?.toEpochDay()
    val newer = s.balance != null && (old.balanceDay == null || on == null || on >= old.balanceDay)
    // A file without a balance still moves the one that is known, by what has come in since.
    fun since(list: List<Entry>) = old.balanceDay?.let { d -> list.filter { it.date.toEpochDay() >= d }.sumOf { it.amount.value } } ?: 0
    val moved = if (old.kind.owed && (old.balance ?: 0) > 0) since(have) - since(all) else since(all) - since(have)
    val account = old.copy(
        entries = all.map { it.saved() },
        balance = if (newer) s.balance?.value else old.balance?.plus(moved),
        balanceDay = if (newer) on else old.balanceDay,
        ending = old.ending ?: s.ending,
    )
    return data.copy(accounts = data.accounts.map { if (it.id == id) account else it }) to maxOf(0, all.size - have.size)
}

/** Everything about money, in one encrypted file. If it can't be opened, the bank still has all of it. */
class Money(ctx: Context) {
    private val file = Sealed(ctx, "money", MoneyData.serializer())

    var data by mutableStateOf(file.read()?.upToDate() ?: MoneyData())
        private set

    @Synchronized
    fun change(how: (MoneyData) -> MoneyData) {
        val next = how(data)
        file.write(next)
        data = next
    }

    @Synchronized
    fun forget() {
        file.delete()
        data = MoneyData()
    }
}
