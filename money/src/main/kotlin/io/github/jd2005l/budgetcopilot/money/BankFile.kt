package io.github.jd2005l.budgetcopilot.money

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.time.DateTimeException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/** The kinds of account a bank has. [owed] means its balance is money owed, not money to spend. */
enum class Kind(val label: String, val owed: Boolean) {
    CHEQUING("Chequing", false),
    SAVINGS("Savings", false),
    CARD("Credit card", true),
    LINE("Line of credit", true),
    LOAN("Loan or mortgage", true),
    OTHER("Other account", false),
}

/** One line of a statement. Money leaving is negative, whichever way round the bank wrote it. */
data class Entry(
    val date: LocalDate,
    val amount: Cents,
    val name: String,
    /** The bank's own number for it, which only Quicken-style files have. */
    val id: String? = null,
    val pending: Boolean = false,
    /** Who someone said this came from, as a key. It goes before what the bank wrote. */
    val from: String? = null,
)

data class Statement(
    /** Null when the file doesn't say, which a CSV never does. */
    val kind: Kind?,
    val entries: List<Entry>,
    val balance: Cents? = null,
    val balanceOn: LocalDate? = null,
    /** The last four digits of the account number, if the file has it. The rest is dropped here. */
    val ending: String? = null,
)

enum class Format { OFX, CSV }

/** Says in [notes] whatever had to be guessed. Notes never quote the file. */
class BankFile(val format: Format, val statements: List<Statement>, val skipped: Int, val notes: List<String>)

class UnreadableFile(message: String) : Exception(message)

/** Reads a downloaded file. [asked] is the account it was asked for, used only where the file is silent. */
fun readBankFile(bytes: ByteArray, asked: Kind?): BankFile {
    val text = decode(bytes)
    return if (Regex("<OFX>", RegexOption.IGNORE_CASE) in text) readOfx(text) else readCsv(text, asked)
}

fun decode(bytes: ByteArray): String {
    fun starts(vararg b: Int) = bytes.size >= b.size && b.indices.all { bytes[it] == b[it].toByte() }
    return when {
        starts(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        starts(0xFF, 0xFE) || starts(0xFE, 0xFF) -> String(bytes, Charsets.UTF_16)
        else -> try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1252"))
        }
    }
}

// OFX, QFX and QBO files. Version 1 leaves most closing tags out, version 2 is XML; reading tag by tag suits both.

internal val OFX_TAG = Regex("<(/?)([A-Za-z0-9._]+)[^>]*>([^<\r\n]*)")

private fun readOfx(text: String): BankFile {
    val statements = mutableListOf<Statement>()
    var skipped = 0
    var now: Statement? = null
    var line: MutableMap<String, String>? = null
    var balance = false

    fun endLine() {
        val f = line ?: return
        line = null
        val date = f["DTPOSTED"]?.let(::ofxDate)
        val amount = f["TRNAMT"]?.let(::money)
        if (date == null || amount == null) {
            skipped++
            return
        }
        val name = listOfNotNull(f["NAME"], f["MEMO"]).map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" ")
        now = now?.let { it.copy(entries = it.entries + Entry(date, amount, tidy(name), f["FITID"]?.takeIf(String::isNotBlank))) }
    }

    for (m in OFX_TAG.findAll(text.substring(text.indexOf("<OFX>", ignoreCase = true)))) {
        val closing = m.groupValues[1].isNotEmpty()
        val value = unescape(m.groupValues[3]).trim()
        when (val tag = m.groupValues[2].uppercase()) {
            "STMTRS", "CCSTMTRS" -> if (closing) {
                endLine()
                now?.let(statements::add)
                now = null
            } else now = Statement(if (tag == "CCSTMTRS") Kind.CARD else null, emptyList())
            "STMTTRN" -> {
                endLine()
                if (!closing) line = mutableMapOf()
            }
            "BANKTRANLIST" -> endLine()
            "LEDGERBAL" -> balance = !closing
            "AVAILBAL" -> balance = false
            "ACCTID" -> if (line == null) now = now?.copy(ending = now?.ending ?: value.filter(Char::isDigit).takeLast(4).takeIf { it.length == 4 })
            "ACCTTYPE" -> if (line == null) when (value.uppercase()) {
                "CHECKING" -> now = now?.copy(kind = Kind.CHEQUING)
                "SAVINGS", "MONEYMRKT" -> now = now?.copy(kind = Kind.SAVINGS)
                "CREDITLINE" -> now = now?.copy(kind = Kind.LINE)
            }
            "BALAMT" -> if (balance) now = now?.copy(balance = money(value))
            "DTASOF" -> if (balance) now = now?.copy(balanceOn = ofxDate(value))
            else -> if (!closing) line?.putIfAbsent(tag, value)
        }
    }
    endLine()
    now?.let(statements::add)
    if (statements.isEmpty()) throw UnreadableFile("no statement inside")
    return BankFile(Format.OFX, statements, skipped, emptyList())
}

private fun ofxDate(s: String): LocalDate? = try {
    LocalDate.parse(s.take(8), DateTimeFormatter.BASIC_ISO_DATE)
} catch (_: DateTimeException) {
    null
}

private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&apos;", "'").replace("&quot;", "\"").replace("&amp;", "&")

private fun tidy(s: String) = s.replace(Regex("\\s+"), " ").trim()

// CSV

/** Splits a CSV into rows of cells, with quotes and line breaks inside quotes respected. */
fun csvRows(text: String): List<List<String>> {
    val first = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return emptyList()
    val comma = listOf(',', ';', '\t').maxBy { d -> first.count { it == d } }
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    fun endCell() {
        row += cell.toString().trim()
        cell.clear()
    }
    fun endRow() {
        endCell()
        if (row.any { it.isNotEmpty() }) rows += row
        row = mutableListOf()
    }
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> {
                cell.append('"')
                i++
            }
            c == '"' -> quoted = !quoted
            quoted -> cell.append(c)
            c == comma -> endCell()
            c == '\n' -> endRow()
            c != '\r' -> cell.append(c)
        }
        i++
    }
    endRow()
    return rows
}

private class Columns(
    val date: Int,
    val amount: Int?,
    val out: Int? = null,
    val into: Int? = null,
    val balance: Int? = null,
    val names: List<Int> = emptyList(),
    val status: Int? = null,
    val type: Int? = null,
)

/** The row that names the columns, or -1: it says "date" and holds no date itself. */
internal fun headerRow(rows: List<List<String>>): Int =
    rows.take(15).indexOfFirst { r -> r.size > 1 && r.any { "date" in it.lowercase() } && r.none { looksLikeDate(it) } }

private fun readCsv(text: String, asked: Kind?): BankFile {
    val rows = csvRows(text)
    val header = headerRow(rows)
    // Only the names of the columns: an account where nothing has happened.
    if (header >= 0 && rows.drop(header + 1).all { r -> r.all(String::isBlank) }) return BankFile(Format.CSV, listOf(Statement(null, emptyList())), 0, listOf("no transactions inside"))
    if (rows.none { r -> r.any(::looksLikeDate) }) throw UnreadableFile("no dates inside")
    val body = rows.drop(header + 1)
    val notes = mutableListOf<String>()
    val at = (if (header >= 0) named(rows[header]) else null) ?: guessed(body).also { notes += "columns guessed from their contents" }
    val dates = dateFormat(body.mapNotNull { it.getOrNull(at.date) })
        ?: throw UnreadableFile("dates in a form the app doesn't know")

    val amounts = at.amount?.let { a -> body.mapNotNull { r -> r.getOrNull(a)?.let(::money) } }.orEmpty()
    val signed = amounts.any { it < Cents.ZERO }
    val typed = at.type != null && body.any { r -> direction(r.getOrNull(at.type)) != 0 }
    var skipped = 0
    val lines = body.mapNotNull { r ->
        val date = r.getOrNull(at.date)?.let { parse(it, dates) }
        val written = at.amount?.let { r.getOrNull(it) }?.let(::money)
        val size = Cents(Math.abs(written?.value ?: 0))
        val amount = when {
            written == null -> {
                val out = at.out?.let { r.getOrNull(it) }?.let(::money)
                val into = at.into?.let { r.getOrNull(it) }?.let(::money)
                if (out == null && into == null) null
                else Cents(Math.abs(into?.value ?: 0) - Math.abs(out?.value ?: 0))
            }
            signed -> written
            typed -> if (direction(r.getOrNull(at.type!!)) > 0) size else Cents(-size.value)
            asked?.owed == true -> Cents(-written.value)
            else -> written
        }
        if (date == null || amount == null) {
            skipped++
            return@mapNotNull null
        }
        val name = at.names.mapNotNull { r.getOrNull(it) }.filter { it.isNotBlank() && it != "-" }.distinct().joinToString(" ")
        val pending = at.status?.let { r.getOrNull(it) }?.contains("pending", true) == true
        Entry(date, amount, tidy(name), pending = pending) to at.balance?.let { r.getOrNull(it) }?.let(::money)
    }
    if (lines.isEmpty()) throw UnreadableFile("no amounts inside")
    // Without any sign, a few lines can all be deposits. More than that, or one that says it was bought, and it's the file that doesn't say.
    if (at.amount != null && !signed && !typed && asked?.owed != true && (lines.size > 3 || lines.any { direction(it.first.name) < 0 })) throw UnreadableFile("no way to tell money in from money out")
    if (at.amount != null) notes += when {
        signed -> "signs used as written"
        typed -> "no signs, so the type column decided"
        asked?.owed == true -> "no signs, so card amounts were taken as purchases"
        else -> "no signs and no type column, so every amount was taken as money in"
    }
    // The balance beside the newest line; within one day, whichever end of the file is newest.
    val newestFirst = lines.first().first.date > lines.last().first.date
    val newest = lines.maxOf { it.first.date }
    val last = lines.filter { it.first.date == newest && it.second != null }.let { if (newestFirst) it.firstOrNull() else it.lastOrNull() }
    return BankFile(Format.CSV, listOf(Statement(null, lines.map { it.first }, last?.second, last?.first?.date)), skipped, notes)
}

/** 1 for money in, -1 for money out, 0 when the word says neither. */
private fun direction(word: String?): Int = when {
    word == null -> 0
    Regex("credit|deposit|payment|refund|crédit|dépôt|remboursement", RegexOption.IGNORE_CASE) in word -> 1
    Regex("debit|purchase|withdrawal|fee|débit|achat|retrait|frais", RegexOption.IGNORE_CASE) in word -> -1
    else -> 0
}

private fun named(header: List<String>): Columns? {
    val h = header.map { it.lowercase().trim() }
    fun find(vararg words: String) = h.indices.firstOrNull { i -> words.any { it in h[i] } }
    val date = h.indexOfFirst { it == "date" }.takeIf { it >= 0 } ?: find("transaction date") ?: find("date") ?: return null
    val out = find("withdraw", "debit", "retrait", "débit")
    val into = find("deposit", "credit", "dépôt", "depot", "crédit")
    val amount = find("amount", "montant")
    if (amount == null && out == null && into == null) return null
    return Columns(
        date, amount, out.takeIf { amount == null }, into.takeIf { amount == null }, find("balance", "solde"),
        h.indices.filter { "description" in h[it] || h[it] in setOf("name", "payee", "memo", "details", "merchant", "détails", "bénéficiaire", "commerçant") },
        find("status"), h.indices.firstOrNull { "type" in h[it] },
    )
}

private fun guessed(body: List<List<String>>): Columns {
    val width = body.maxOf { it.size }
    fun share(i: Int, test: (String) -> Boolean) = body.count { r -> r.getOrNull(i)?.let(test) == true } * 1.0 / body.size
    val date = (0 until width).firstOrNull { share(it, ::looksLikeDate) > 0.8 } ?: throw UnreadableFile("no date column")
    val amount = (0 until width).firstOrNull { i -> i != date && share(i) { Regex("\\d[.,]\\d{2}\\)?$") in it && money(it) != null } > 0.8 }
        ?: throw UnreadableFile("no amount column")
    val names = (0 until width).filter { i -> i != date && i != amount && share(i) { c -> c.any(Char::isLetter) } > 0.3 }
    return Columns(date, amount, names = names, type = names.firstOrNull { i -> share(i) { direction(it) != 0 } > 0.8 })
}

/** An amount however a bank writes one: "$1,234.56", "-12.34", "(12.34)", "12.34-", "1 234,56". */
fun money(raw: String): Cents? {
    var s = raw.trim().replace('\u2212', '-').replace(Regex("[\\s\u00A0\u202F$]|CAD"), "")
    val negative = s.startsWith("-") || s.endsWith("-") || (s.startsWith("(") && s.endsWith(")"))
    s = s.trim('-', '+', '(', ')')
    s = if (Regex("[\\d.]*,\\d{2}") matches s && !Regex(",.*\\.") .containsMatchIn(s)) s.replace(".", "").replace(',', '.') else s.replace(",", "")
    val m = Regex("(\\d{1,12})(?:\\.(\\d{1,2})0*)?|\\.(\\d{2})").matchEntire(s) ?: return null
    val cents = (m.groupValues[1].ifEmpty { "0" }).toLong() * 100 + (m.groupValues[2].ifEmpty { m.groupValues[3] }).padEnd(2, '0').toLong()
    return Cents(if (negative) -cents else cents)
}

private val DATES: List<DateTimeFormatter> = listOf("uuuu-M-d", "M/d/uuuu", "uuuu/M/d", "d/M/uuuu", "d-MMM-uuuu", "d-MMM-uu", "MMM d, uuuu", "d MMM uuuu", "uuuuMMdd", "M/d/uu", "M-d-uuuu")
    .map { DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.ENGLISH) }

private fun parse(s: String, f: DateTimeFormatter): LocalDate? = try {
    LocalDate.parse(s.trim(), f).takeIf { it.year in 1990..2100 }
} catch (_: DateTimeException) {
    null
}

internal fun looksLikeDate(s: String) = s.any(Char::isDigit) && s.length in 6..14 && DATES.any { parse(s, it) != null }

/** The first form that fits nearly every row, so 03/04 is settled by the rows around it. */
private fun dateFormat(cells: List<String>): DateTimeFormatter? =
    DATES.maxByOrNull { f -> cells.count { parse(it, f) != null } }?.takeIf { f -> cells.any { parse(it, f) != null } }
