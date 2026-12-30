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
import kotlinx.serialization.Serializable

@Serializable
data class SavedEntry(val day: Long, val cents: Long, val name: String, val id: String? = null, val pending: Boolean = false)

@Serializable
data class Account(val entries: List<SavedEntry> = emptyList(), val balance: Long? = null, val balanceDay: Long? = null)

@Serializable
data class Alert(val at: Long, val title: String, val text: String)

/** What happened on the way through the bank's site. Files are described with everything personal already hidden. */
@Serializable
data class Check(val steps: Map<String, String> = emptyMap(), val files: List<String> = emptyList(), val answers: Map<String, String> = emptyMap())

@Serializable
data class MoneyData(val accounts: Map<Kind, Account> = emptyMap(), val alerts: List<Alert> = emptyList(), val check: Check = Check()) {
    val isEmpty get() = this == MoneyData()
}

fun SavedEntry.open() = Entry(LocalDate.ofEpochDay(day), Cents(cents), name, id, pending)
private fun Entry.saved() = SavedEntry(date.toEpochDay(), amount.value, name, id, pending)

/** [data] with a statement added to an account, and how many of its entries were new. */
fun add(data: MoneyData, kind: Kind, s: Statement): Pair<MoneyData, Int> {
    val old = data.accounts[kind] ?: Account()
    val have = old.entries.map(SavedEntry::open)
    val all = merge(have, s.entries)
    val on = s.balanceOn?.toEpochDay()
    val newer = s.balance != null && (old.balanceDay == null || on == null || on >= old.balanceDay)
    val account = Account(all.map { it.saved() }, if (newer) s.balance?.value else old.balance, if (newer) on else old.balanceDay)
    return data.copy(accounts = data.accounts + (kind to account)) to maxOf(0, all.size - have.size)
}

/** Everything about money, in one encrypted file. If it can't be opened, the bank still has all of it. */
class Money(ctx: Context) {
    private val file = Sealed(ctx, "money", MoneyData.serializer())

    var data by mutableStateOf(file.read() ?: MoneyData())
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
