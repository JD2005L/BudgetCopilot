package io.github.jd2005l.budgetcopilot.money

/** Everyday banking words. They describe a layout, so they may be shown; every other word is hidden. */
private val SAFE = """
    a about account accounts activity alert alerts all amount an and any approved are as at atm authorized available balance
    been bank bill by call card cards charge charged chequing checking cheque click credit cad date dear debit declined
    deposit deposited description details did e ending filter fee for from funds has have here hello hi if in interac into is it
    just limit low made memo mastercard merchant more my name new no not of on online only or out over payment pending
    please point posted preauthorized purchase purchases received recognize refund sale scotiabank scotia sent status sub
    tap the this to transaction transactions transfer transferred type us used using view visa was we were with
    withdrawal withdrawals withdrawn you your posted
    jan feb mar apr may jun jul aug sep sept oct nov dec january february march april june july august september october
    november december mon tue wed thu fri sat sun am pm est edt mst mdt pst pdt cst cdt
    csv ofx qfx qbo pcbanking hidden
""".split(Regex("\\s+")).filter { it.isNotEmpty() }.toSet()

private const val HIDDEN = "[hidden]"

/** Keeps the shape of [text] and none of its content: digits become #, an amount loses its size, and any word not in [SAFE] becomes [HIDDEN]. */
fun hide(text: String): String = Regex("[\\p{L}\\p{M}\\p{N}'’]+|[^\\p{L}\\p{M}\\p{N}'’]+").findAll(text).joinToString("") { m ->
    val w = m.value
    when {
        w.none(Char::isLetterOrDigit) -> if (w.any { it.isSurrogate() }) " " else w
        w.all(Char::isDigit) -> "#".repeat(w.length)
        w.lowercase() in SAFE -> w
        else -> HIDDEN
    }
}.replace(Regex("#+(,###)+(?=\\.##(?!#))"), "#,###").replace(Regex("(?<![,#.])#+(?=\\.##(?![#.]))"), "#")
    .replace(Regex("\\[hidden](?:[ \\-.*&/]+\\[hidden])+"), HIDDEN)

private val OPEN_VALUES = setOf("TRNTYPE", "CURDEF", "ACCTTYPE", "SEVERITY", "LANGUAGE", "CODE", "CORRECTACTION")

/** What a downloaded file looks like, with everything personal hidden. This is what the results page shows. */
fun describe(bytes: ByteArray): String {
    val text = decode(bytes)
    val ofx = text.indexOf("<OFX>", ignoreCase = true)
    if (ofx >= 0) {
        val seen = linkedMapOf<String, Pair<String, Int>>()
        for (m in OFX_TAG.findAll(text.substring(ofx))) {
            if (m.groupValues[1].isNotEmpty()) continue
            val tag = m.groupValues[2].uppercase()
            val v = m.groupValues[3].trim()
            val shown = if (tag in OPEN_VALUES && v.all { it.isLetterOrDigit() } && v.length <= 12) v else hide(v)
            val before = seen[tag]
            seen[tag] = (before?.first?.takeIf { it.isNotEmpty() } ?: shown) to (before?.second ?: 0) + 1
        }
        val head = text.substring(0, ofx).lines().map { it.trim() }.filter { Regex("(OFXHEADER|DATA|VERSION|SECURITY|ENCODING|CHARSET|COMPRESSION):[\\w-]+") matches it }
        return (head + seen.map { (tag, v) -> "<$tag>${v.first}" + if (v.second > 1) "   x${v.second}" else "" }).joinToString("\n")
    }
    val rows = csvRows(text)
    if (rows.isEmpty() || rows.maxOf { it.size } < 2) return "Not a kind the app knows. It starts: " + hide(text.take(120).filter { !it.isISOControl() })
    val header = headerRow(rows)
    val body = rows.drop(header + 1)
    fun line(r: List<String>) = r.joinToString(" | ") { hide(it) }
    return buildList {
        add("${body.size} rows of ${rows.maxOf { it.size }} columns")
        add(if (header >= 0) "Headings: " + line(rows[header]) else "No headings")
        body.map(::line).distinct().take(4).forEach { add("Row: $it") }
    }.joinToString("\n")
}

/** What a bank alert says: an amount, and where, if the wording gives one away. */
data class AlertFacts(val amount: Cents?, val where: String?)

fun readAlert(text: String): AlertFacts {
    val amount = Regex("\\$\\s?\\d[\\d,]*(?:\\.\\d{2})?").find(text)?.value?.let(::money)
    val where = Regex("\\b(?:at|from|to)\\s+(?!your\\b|account\\b)([^.,;]+?)(?=\\s+(?:on|with|was|using|for|has|from)\\b|[.,;]|$)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)
    return AlertFacts(amount, where?.trim()?.takeIf { w -> w.any(Char::isLetter) && !w.first().isLowerCase() })
}
