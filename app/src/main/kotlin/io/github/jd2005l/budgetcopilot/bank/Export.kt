package io.github.jd2005l.budgetcopilot.bank

import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.asExact
import io.github.jd2005l.budgetcopilot.money.keyOf
import io.github.jd2005l.budgetcopilot.money.next
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val day = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)
private fun Long.date() = LocalDate.ofEpochDay(this)

/** What someone called it, or the name the app shows. Null when that says no more than the bank's own words. */
fun MoneyData.nameFor(e: SavedEntry): String? = (e.from ?: plan.said[keyOf(e.open())]?.name)?.takeIf { it.isNotBlank() && !it.equals(e.name, ignoreCase = true) }

/** Everything about someone's money as one page for a browser: to read, print or keep. */
fun page(data: MoneyData, today: LocalDate): String = buildString {
    fun cell(s: String) = "<td>${escape(s)}</td>"
    fun table(title: String, head: List<String>, rows: List<List<String>>) {
        if (rows.isEmpty()) return
        append("<h2>${escape(title)}</h2>\n<table><tr>${head.joinToString("") { "<th>${escape(it)}</th>" }}</tr>\n")
        rows.forEach { r -> append("<tr>${r.joinToString("", transform = ::cell)}</tr>\n") }
        append("</table>\n")
    }
    append("<!doctype html>\n<html lang=\"en\"><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width\"><title>My money, ${today.format(day)}</title>\n")
    append("<style>body{font:16px/1.5 sans-serif;margin:24px;max-width:60em}table{border-collapse:collapse;width:100%}th,td{text-align:left;padding:6px 12px 6px 0;border-bottom:1px solid #ccc}td:last-child,th:last-child{text-align:right}</style>\n")
    append("<h1>My money</h1><p>Saved from BudgetCopilot on ${today.format(day)}. This file isn't encrypted: anyone who has it can read it.</p>\n")
    table("Accounts", listOf("Account", "As of", "Balance"), data.accounts.filter { it.balance != null }.map { a ->
        listOf(a.called, a.balanceDay?.date()?.format(day).orEmpty(), (if (a.kind.owed) Cents(Math.abs(a.balance!!)) else Cents(a.balance!!)).asExact() + if (a.credit) " in your favour" else if (a.kind.owed) " owed" else "")
    })
    val (pay, bills) = data.counted(data.figures(today).found).partition { it.income }
    fun rows(l: List<io.github.jd2005l.budgetcopilot.money.Regular>) = l.map { listOf(it.name, if (it.once) "One time" else it.rhythm.label, it.next().format(day), (if (it.varies) "about " else "") + it.estimate.asDollars()) }
    table("Pay", listOf("From", "How often", "Next", "Amount"), rows(pay))
    table("Bills", listOf("Bill", "How often", "Next", "Amount"), rows(bills))
    table("Goals", listOf("Goal", "By", "Saved", "Out of"), data.goals.map { g ->
        listOf(g.name, g.by?.date()?.format(day).orEmpty(), Cents(g.saved).asExact(), if (g.target > 0) Cents(g.target).asExact() else "")
    })
    data.accounts.filter { it.entries.isNotEmpty() }.forEach { a ->
        table("Transactions: ${a.called}", listOf("Date", "Bank's words", "Your name for it", "Amount"), a.entries.sortedByDescending { it.day }.map { e ->
            listOf(e.day.date().toString(), e.name, data.nameFor(e).orEmpty(), Cents(e.cents).asExact())
        })
    }
}

/** Every transaction as a list for a spreadsheet. */
fun sheet(data: MoneyData): String = buildString {
    // Without it, Excel reads accents wrong.
    append('\uFEFF').append("Date,Account,Bank's words,Your name for it,Amount\r\n")
    data.accounts.flatMap { a -> a.entries.map { a to it } }.sortedByDescending { it.second.day }.forEach { (a, e) ->
        append(listOf(e.day.date().toString(), quoted(a.called), quoted(e.name), quoted(data.nameFor(e).orEmpty()), "%s%d.%02d".format(Locale.ROOT, if (e.cents < 0) "-" else "", Math.abs(e.cents) / 100, Math.abs(e.cents) % 100)).joinToString(",")).append("\r\n")
    }
}

/** A name that starts like a formula would be run as one. */
private fun quoted(s: String) = "\"" + (if (s.firstOrNull() in setOf('=', '+', '-', '@', '\t', '\r')) "'" else "") + s.replace("\"", "\"\"") + "\""
private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private val DAYS = DateTimeFormatter.ofPattern("MMMM MMM d yyyy", Locale.ENGLISH)
private val BETWEEN = Regex("[^\\p{L}\\p{N}.]+")

/** Transactions with every word of [text] in them, newest first: in the name, the account, the month or the amount. */
fun MoneyData.find(text: String): List<Pair<Account, SavedEntry>> {
    val words = text.lowercase().replace("$", " ").replace(Regex("(?<=\\d),(?=\\d{3})"), "").split(BETWEEN).map { it.trim('.') }.filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return accounts.flatMap { a ->
        a.entries.filter { e ->
            val hay = "${e.name} ${nameFor(e).orEmpty()} ${a.called} ${e.day.date().format(DAYS)}".lowercase()
            val size = Math.abs(e.cents)
            val exact = "${size / 100}.${"%02d".format(Locale.ROOT, size % 100)}"
            words.all { w -> if (w[0].isDigit()) w == exact || w == "${size / 100}" || w in hay.split(BETWEEN) || (w.length > 3 && w in hay) else w in hay }
        }.map { a to it }
    }.sortedByDescending { it.second.day }
}
