package io.github.jd2005l.budgetcopilot.money

import java.time.LocalDate
import java.time.YearMonth

/** One account, as it is told to someone's AI. */
class AccountFacts(val name: String, val balance: Cents?, val balanceOn: LocalDate?, val entries: List<Entry>)

private const val DAYS = 120L
private const val MOST = 500

/** A run of four or more digits could be part of an account, card or reference number. */
fun withoutNumbers(text: String): String = text.replace(Regex("\\d[\\d -]{2,}\\d"), "#").replace(Regex("\\s+"), " ").trim()

/**
 * What a question about money is answered from. The sums are done here, so the AI has only to read
 * them. Transfers between accounts and card payments show up in both, and it is told so.
 */
fun facts(accounts: List<AccountFacts>, today: LocalDate): String = buildString {
    appendLine("Today is $today. Amounts are in Canadian dollars. A minus sign is money going out.")
    if (accounts.all { it.entries.isEmpty() }) {
        appendLine("There are no transactions in the app yet.")
        return@buildString
    }
    appendLine("A payment to a card, or a move between accounts, is not spending: it shows up in both accounts.")
    val since = today.minusDays(DAYS)
    for (a in accounts) {
        val recent = a.entries.filter { it.date >= since }.sortedByDescending { it.date }
        appendLine()
        appendLine("## ${withoutNumbers(a.name)}")
        a.balance?.let { appendLine("Balance: ${it.asExact()}" + (a.balanceOn?.let { d -> " on $d" } ?: "")) }
        if (recent.isEmpty()) {
            appendLine("No transactions in the last $DAYS days.")
            continue
        }
        appendLine("Transactions from ${recent.last().date} to ${recent.first().date}. Anything outside those dates isn't known.")
        appendLine("By month:")
        recent.groupBy { YearMonth.from(it.date) }.forEach { (month, list) ->
            val (into, out) = list.partition { it.amount > Cents.ZERO }
            appendLine("$month: in ${into.map { it.amount }.total().asExact()}, out ${out.map { it.amount }.total().asExact()}")
        }
        appendLine("Most money out, by name:")
        recent.filter { it.amount < Cents.ZERO }.groupBy { withoutNumbers(it.name).lowercase() }.values
            .map { list -> withoutNumbers(list.first().name) to list }
            .sortedBy { (_, list) -> list.map { it.amount }.total() }.take(25)
            .forEach { (name, list) -> appendLine("$name: ${list.map { it.amount }.total().asExact()} in ${list.size}") }
        appendLine("Each one, newest first:")
        recent.take(MOST).forEach { appendLine("${it.date} ${it.amount.asExact()} ${withoutNumbers(it.name)}" + if (it.pending) " (pending)" else "") }
        if (recent.size > MOST) appendLine("${recent.size - MOST} older ones are left out of this list, but are in the sums.")
    }
}

/** The daily amount and the estimates under it, the way the screens show them. */
fun numberFacts(o: Outlook, regulars: List<Regular>, floor: Floor? = null, usual: Cents? = null, week: Week? = null, ahead: Cents = Cents.ZERO): String = buildString {
    appendLine("Safe to spend: ${o.perDay.asExact()} a day" + (o.payday?.let { " until pay expected ${it.day}" } ?: " for a month") + ", ${o.total.asExact()} in total. Worked out by the app from chequing, less what counts on cards, bills to come and a safety floor.")
    if (floor != null && floor.now > Cents.ZERO) appendLine("The safety floor is ${floor.now.asExact()} now: money in chequing that is treated as zero." + if (floor.step > Cents.ZERO) " About ${floor.step.asExact()} is added each payday until it is ${floor.most.asExact()}." else "")
    if (o.taps.isNotEmpty()) appendLine("Bank alerts since the last download, not confirmed yet and already off that: ${o.taps.map { it.amount }.total().asExact()}, of which ${o.spentToday.asExact()} today.")
    if (usual != null) appendLine("Usual spending besides bills, from the last weeks and every account: about ${usual.asExact()} a day." + if (usual > o.perDay) " That is more than the daily amount." else "")
    if (week != null) appendLine("Spent besides bills in the seven days to ${week.to}: ${week.spent.asExact()}" + (week.before?.let { ", and ${it.asExact()} in the seven before." } ?: "."))
    if (o.isShort) appendLine("Short by about ${o.short.asExact()} by ${o.shortBy}.")
    if (o.saved > Cents.ZERO) appendLine("${o.saved.asExact()} in chequing is set aside for goals and already left out of that.")
    if (ahead > Cents.ZERO) appendLine("${ahead.asExact()} in chequing is set aside for bills more than a few weeks away and already left out of that.")
    if (o.heldFor != null) appendLine("${o.held.asExact()} is held back for ${withoutNumbers(o.heldFor.regular.name)} on ${o.heldFor.day}.")
    if (regulars.isNotEmpty()) appendLine("Regular pay and bills, with an estimate of the next one. The real amount replaces the estimate when it comes in:")
    regulars.forEach { r ->
        appendLine("${if (r.income) "Pay" else "Bill"}: ${withoutNumbers(r.name)}, ${if (r.once) "one time only" else r.rhythm.label.lowercase()}, about ${r.estimate.asExact()}, next ${r.next()}")
    }
}
