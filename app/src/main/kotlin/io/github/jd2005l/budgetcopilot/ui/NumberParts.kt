package io.github.jd2005l.budgetcopilot.ui

import io.github.jd2005l.budgetcopilot.money.mainPay
import io.github.jd2005l.budgetcopilot.bank.forBills
import io.github.jd2005l.budgetcopilot.money.days
import io.github.jd2005l.budgetcopilot.money.overdue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.CardDue
import io.github.jd2005l.budgetcopilot.bank.Figures
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.called
import io.github.jd2005l.budgetcopilot.bank.cameFrom
import io.github.jd2005l.budgetcopilot.bank.counted
import io.github.jd2005l.budgetcopilot.bank.joined
import io.github.jd2005l.budgetcopilot.bank.named
import io.github.jd2005l.budgetcopilot.bank.Change
import io.github.jd2005l.budgetcopilot.bank.open
import io.github.jd2005l.budgetcopilot.bank.plainName
import io.github.jd2005l.budgetcopilot.bank.pots
import io.github.jd2005l.budgetcopilot.bank.say
import io.github.jd2005l.budgetcopilot.bank.tidy
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Expected
import io.github.jd2005l.budgetcopilot.money.Outlook
import io.github.jd2005l.budgetcopilot.money.Regular
import io.github.jd2005l.budgetcopilot.money.Rhythm
import io.github.jd2005l.budgetcopilot.money.aYear
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.asExact
import io.github.jd2005l.budgetcopilot.money.candidates
import io.github.jd2005l.budgetcopilot.money.keyOf
import io.github.jd2005l.budgetcopilot.money.missed
import io.github.jd2005l.budgetcopilot.money.nearestDollars
import io.github.jd2005l.budgetcopilot.money.next
import io.github.jd2005l.budgetcopilot.money.subscriptions
import io.github.jd2005l.budgetcopilot.money.total
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val long = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)
private val brief = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)
internal val withYear = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)

/** "tomorrow", "Friday", or "Friday, March 8" once a weekday alone could mean two days. */
fun LocalDate.near(today: LocalDate): String = when (ChronoUnit.DAYS.between(today, this)) {
    0L -> "today"
    1L -> "tomorrow"
    in 2L..6L -> weekday()
    else -> format(long)
}

private fun String.capital() = replaceFirstChar { it.uppercase() }

/** An estimate says that it is one. */
fun Regular.about() = if (varies) "About ${estimate.asDollars()}" else estimate.asDollars()

class NumberActions(/** What is usually spent a day besides bills. */ val usual: Cents?, val onTaps: () -> Unit, val cards: List<CardDue>, val onCard: (String) -> Unit, val onRegular: (String) -> Unit, val onAfford: () -> Unit, val onGoals: () -> Unit, /** What to pay to cards that are being cleared, by id. */ val toPay: List<CardDue> = emptyList(), val onClear: (String) -> Unit = {}, /** Cards that were going to be paid in full. */ val full: List<Pair<String, String>> = emptyList(), /** In savings accounts. */ val savings: Cents = Cents.ZERO, /** Spent more than the number, and not made up yet. */ val behind: Boolean = false, /** More than one of them pays, so a payday needs a name. */ val pays: Int = 1, val onFit: () -> Unit = {}, /** What the last download brought, until it was seen. */ val change: Change? = null, val onSeen: () -> Unit = {}, /** The newest month in a few words, and the way to all of them. */ val month: String? = null, val onMonths: () -> Unit = {})

/** The number worked out from someone's own transactions, and what it rests on. */
@Composable
fun RealNumber(o: Outlook, today: LocalDate, goals: Boolean, a: NumberActions) {
    val payday = o.payday
    val due = payday != null && payday.day <= today
    Hero(
        o.perDay, o.total,
        until = when {
            o.pull != null -> "until ${today.plusDays(o.pull!!.days).near(today)}, to catch up"
            payday == null -> "for the next month"
            due -> "until your pay comes in"
            else -> "until payday " + payday.day.near(today).let { if (it == "tomorrow") it else "on $it" }
        },
        state = if (o.isShort) "Short" else if (o.pull != null) "Catching up" else if (a.behind) "A bit over" else if (o.perDay < Cents.dollars(10)) "Tight" else "On track",
    )
    a.change?.let { ChangeCard(it, o.perDay, a.onSeen) }
    if (o.taps.isNotEmpty()) Group {
        val all = o.taps.map { it.amount }.total().asExact()
        val n = "${o.taps.size} ${if (o.taps.size == 1) "purchase" else "purchases"}"
        if (o.spentToday > Cents.ZERO) OpenRow(
            if (o.leftToday > Cents.ZERO) "About ${o.leftToday.asDollars()} left for today" else "Today's amount is used up",
            "${o.spentToday.asExact()} spent today" + (if (o.spentToday < o.taps.map { it.amount }.total()) ", $all since your last download" else "") + ". From bank alerts, so not confirmed yet.", a.onTaps,
        ) else OpenRow("$n since your last download", "$all, off your number already. From bank alerts, so not confirmed yet.", a.onTaps)
    }
    FitLink(
        "Bills, goals and your floor are off already." + if (o.isShort || a.usual == null) "" else " You usually spend about ${a.usual.nearestDollars()} a day besides bills" + Cents(a.usual.value - o.perDay.value).let { over ->
            if (over > Cents.dollars(3)) ", about ${over.nearestDollars()} more than this." else ", and that fits."
        }, a.onFit,
    )
    if (o.isShort) Note(
        "About ${o.short.nearestDollars()} is missing by ${o.shortBy!!.near(today)}",
        "That's with every bill paid on its day and pay on the low side. Look through Bills first, in case something there isn't right.",
        Look.colors.press,
    )
    if (o.isShort && goals) Group { OpenRow("Your goals can wait", if (o.saved > Cents.ZERO) "${o.saved.asDollars()} is set aside in chequing. Take some back, or pause them." else "Pause them until this has passed.", a.onGoals) }
    if (o.isShort && a.savings > Cents.ZERO) Note(
        "There's ${a.savings.asDollars()} in savings",
        if (a.savings >= o.short) "Moving about ${o.short.nearestDollars()} of it to chequing covers what's missing." else "It covers part of what's missing.",
        Look.colors.income,
    )
    if (o.isShort) a.full.firstOrNull()?.let { (id, name) -> Group { OpenRow("Can't pay all of $name this month?", "Make a plan to clear it. Your number gets some room back.") { a.onClear(id) } } }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(18.dp)).background(Look.colors.card)
            .clickable(role = Role.Button, onClick = a.onAfford).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.afford, null, Modifier.size(20.dp), tint = Look.colors.onChosen)
        Text("Can I afford this?", style = Type.strong, modifier = Modifier.weight(1f))
        Icon(Icons.next, null, Modifier.size(18.dp), tint = Look.colors.quiet)
    }
    a.cards.forEach { (id, name, on, pay) ->
        val by = on.near(today).let { if (it == "today" || it == "tomorrow") it else "by $it" }
        Group { OpenRow(if (pay == null) "$name has to be paid $by" else "Pay ${pay.asExact()} to $name $by", (if (pay == null) "" else "It's left out of your number already. ") + "No payment seen yet." + if (pay == null) " At least the minimum has to be paid." else "") { a.onCard(id) } }
    }
    a.toPay.filter { p -> a.cards.none { it.id == p.id } }.forEach { p ->
        Group { OpenRow("Pay ${p.pay!!.asExact()} to ${p.name}", "It's set aside. The sooner it's paid, the less interest.") { a.onCard(p.id) } }
    }
    val bill = o.bills.firstOrNull()
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (bill != null) FactBlock(Icons.bills, bill.amount.asDollars(), bill.regular.name, "${bill.whenDue(o, today)}. Set aside.", Look.colors.bill, Modifier.weight(1f))
        if (payday != null) FactBlock(
            Icons.up, payday.amount.asDollars(), if (a.pays > 1) "Payday, ${payday.regular.name}" else "Payday",
            if (due) "Was due ${if (payday.day == today) "today" else payday.day.format(brief)}." else "${payday.day.near(today).capital()}. ${if (payday.regular.varies) "About this much." else ""}".trim(),
            Look.colors.income, Modifier.weight(1f),
        )
    }
    val held = o.heldFor
    if (!o.isShort && held != null && o.held >= Cents.dollars(20)) Note(
        "${o.held.nearestDollars()} is kept for later",
        "It's for the bills and the days after payday. The biggest bill is ${held.regular.name}, ${held.regular.about().replaceFirstChar { it.lowercase() }} on ${held.day.format(brief)}.",
        Look.colors.bill,
    )
    o.news.take(2).forEach { NewsNote(it, today, a.onRegular) }
    a.month?.let { Group { OpenRow("Where it went", it, a.onMonths) } }
    if (ChronoUnit.DAYS.between(o.knownTo, today) > 3) Text(
        "Worked out from what the bank showed on ${o.knownTo.format(brief)}" + (a.usual?.let { ", with about ${it.nearestDollars()} a day spent since" } ?: "") + ". Newer transactions make it exact.",
        Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet,
    )
}

/** What the amount above it counts, and the way to all of it. */
@Composable
fun FitLink(text: String, onClick: () -> Unit) = Text(
    buildAnnotatedString {
        append("$text ")
        withStyle(SpanStyle(color = Look.colors.onChosen, fontWeight = Type.strong.fontWeight)) { append("How it adds up") }
    },
    Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp).heightIn(min = 40.dp).wrapContentHeight(), style = Type.small, color = Look.colors.quiet,
)

private fun Expected.whenDue(o: Outlook, today: LocalDate) = when {
    day <= o.knownTo && day < today -> "Due ${day.format(brief)}, not seen yet"
    day < today -> "Was due ${day.format(brief)}"
    else -> day.near(today).capital()
}

@Composable
private fun Note(title: String, text: String, paint: Paint) {
    BlockCard(paint, Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = Type.strong, color = paint.on)
            Text(text, style = Type.small, color = paint.soft)
        }
    }
}

/** The real amount of something that was only a guess until now. */
@Composable
private fun NewsNote(r: Regular, today: LocalDate, onOpen: (String) -> Unit) {
    val real = Cents(Math.abs(r.seen.last().amount.value))
    val off = real - r.lastGuess!!
    val more = off > Cents.ZERO
    Group {
        OpenRow(
            "${r.name} came in at ${real.asExact()}",
            "${Cents(Math.abs(off.value)).nearestDollars()} ${if (more) "more" else "less"} than expected, on ${r.seen.last().date.format(brief)}. Your number already counts it.",
        ) { onOpen(r.key) }
    }
}

/** Everything regular that was found, each openable to correct it. */
@Composable
fun RealBills(data: MoneyData, f: Figures, today: LocalDate, onRegular: (String) -> Unit, onMissing: () -> Unit, onCard: (String) -> Unit, onRenews: () -> Unit) {
    val off = { r: Regular -> data.plan.said[r.key]?.out == true }
    val renews = subscriptions(data.counted(f.found))
    val (pay, bills) = f.found.filterNot(off).partition { it.income }
    val o = f.outlook
    val before = o?.payday?.day
    if (bills.isEmpty()) Text("No regular bills found yet. They show up once the same one has come a few times.", style = Type.body, color = Look.colors.quiet)
    val near = o?.bills?.distinctBy { it.regular.key }
    val far = if (near == null) emptyList() else bills.filter { b -> near.none { it.regular.key == b.key } }.map { Expected(it, it.next()) }.sortedBy { it.day }
    val coming = near ?: bills.map { Expected(it, it.next()) }
    val (soon, later) = coming.partition { before == null || it.day < before }
    if (soon.isNotEmpty()) Part(if (before == null) "Coming up" else "Before payday") { soon.forEach { RegularRow(it, o, today, onRegular) } }
    if (later.isNotEmpty()) Part("After payday") { later.forEach { RegularRow(it, o, today, onRegular) } }
    if (far.isNotEmpty()) Part("Further ahead") {
        val put = data.forBills(data.counted(f.found), today).associate { it.first.key to it.second }
        val pays = mainPay(f.found.filterNot(off)) != null
        far.forEach { e ->
            val s = put[e.regular.key]
            OpenRow(e.regular.name, "${e.regular.about()} on ${e.day.format(if (e.day.year == today.year) brief else withYear)}." + (s?.let { (if (it.held.value > 0) " ${it.held.asDollars()} is set aside, and ${minOf(it.each, it.left).asDollars()} more" else " ${minOf(it.each, it.left).asDollars()} is set aside") + " each ${if (pays) "payday" else "month"}." } ?: "")) { onRegular(e.regular.key) }
        }
    }
    CardRows(data, today, onCard)
    if (renews.isNotEmpty()) Group {
        val cancel = renews.count { data.plan.said[it.key]?.unused == true }
        OpenRow("Subscriptions", "${renews.size} small ${if (renews.size == 1) "thing" else "things"}, about ${Cents(renews.map { it.aYear() }.total().value / 12).asDollars()} a month" + if (cancel > 0) ". $cancel to cancel." else "", onRenews)
    }
    if (pay.isNotEmpty()) Part("Who pays you") { pay.forEach { RegularRow(Expected(it, it.next()), o, today, onRegular) } }
    val not = f.found.filter(off)
    // Once it is long ago, it isn't found any more, and it can still come back.
    val gone = data.plan.said.filter { (k, s) -> s.ended != null && s.name != null && not.none { it.key == k } }
    if (not.isNotEmpty() || gone.isNotEmpty()) Part("Not counted") { gone.forEach { (k, s) -> OpenRow(s.name!!, "Ended on ${LocalDate.ofEpochDay(s.ended!!).format(brief)}. Tap if it's back.") { onRegular(k) } }; not.forEach { r -> OpenRow(r.name, if (data.plan.said[r.key]?.ended != null) "Ended. Tap if it's back." else "Tap to count it again") { onRegular(r.key) } } }
    Group { OpenRow("Add an employer or a bill", "From your transactions, or typed in", onMissing) }
}

@Composable
private fun Part(title: String, rows: @Composable () -> Unit) {
    Text(title, style = Type.name, modifier = Modifier.padding(top = 4.dp))
    Group(rows)
}

@Composable
private fun RegularRow(e: Expected, o: Outlook?, today: LocalDate, onOpen: (String) -> Unit) {
    val whenIs = if (o == null) e.day.near(today).capital() else e.whenDue(o, today)
    OpenRow(e.regular.name, "${e.regular.about()}. $whenIs.") { onOpen(e.regular.key) }
}

/** The ones found, with a first guess at their names: to name, to put right, or to say no to. */
@Composable
fun PickRegulars(money: Money, found: List<Regular>, today: LocalDate) {
    var changing by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val (typed, seen) = found.partition { it.key.startsWith("=") }
        typed.forEach { r ->
            Group {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                    Text(r.name, style = Type.strong)
                    Text("${r.about()}, next ${r.next().near(today)}. You typed this one in. Under Bills, a tap on it changes it.", style = Type.small, color = Look.colors.quiet)
                }
            }
        }
        seen.forEach { r ->
            val said = money.data.plan.said[r.key]
            val yes = said?.out != true
            // The name as it is typed: an empty one is kept empty here, and goes back to the guess.
            var name by remember(r.key) { mutableStateOf(said?.name ?: r.name) }
            val later = settling()
            Group {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WordField("Name", name, if (r.income) "Employer's name" else "Name of the bill", fill = Look.colors.ground) {
                        name = it
                        later { money.change { d -> d.say(r.key) { s -> s.copy(name = it.trim().ifEmpty { null }) } } }
                    }
                    Text("The bank writes \"${r.seen.last().name}\". It came ${r.seen.size} times, last on ${r.seen.last().date.format(brief)}.", Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet)
                }
                SwitchRow(if (r.income) "This is pay" else "This is a regular bill", if (yes) "${r.about()}. Next: ${r.next().near(today)}." else "Your number doesn't count it.", yes) { on ->
                    money.change { it.say(r.key) { s -> s.copy(off = !on, ended = if (on) null else s.ended) } }
                }
                if (yes) OpenRow(r.rhythm.label, if (changing == r.key) null else "Tap if that isn't right") { changing = if (changing == r.key) null else r.key }
                if (yes && changing == r.key) Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Pick(if (r.income) Rhythm.OF_PAY else Rhythm.entries, r.rhythm, { it.label }) { c ->
                        money.change { it.say(r.key) { s -> s.copy(rhythm = c) } }
                        changing = null
                    }
                }
            }
        }
    }
}

/** One choice out of a few, as a list. */
@Composable
fun <T> Pick(choices: List<T>, now: T?, label: (T) -> String, more: (T) -> String? = { null }, onPick: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        choices.forEach { c ->
            val on = c == now
            val paint = if (on) Look.colors.dark else Paint(Look.colors.card, Look.colors.ink, Look.colors.quiet)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(18.dp)).background(paint.fill)
                    .selectable(on, role = Role.RadioButton) { onPick(c) }.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(label(c), style = Type.strong, color = paint.on)
                    more(c)?.let { Text(it, style = Type.small, color = paint.soft) }
                }
                if (on) Icon(Icons.check, null, Modifier.size(20.dp), tint = paint.on)
            }
        }
    }
}

/** "1,234.50" and "$1234.5" are the same; null for anything that isn't an amount. */
fun readTyped(text: String): Long? = text.replace(Regex("[$,\\s]"), "").takeIf { it.matches(Regex("-?\\d{1,7}(\\.\\d{0,2})?")) }?.toBigDecimal()?.movePointRight(2)?.toLong()

@Composable
fun AmountField(label: String, start: String, focus: Boolean = false, onChange: (String) -> Unit) {
    val first = remember { FocusRequester() }
    if (focus) LaunchedEffect(Unit) { first.requestFocus() }
    // The cursor starts after what is there already, so typing adds to it and doesn't land in front.
    var words by remember { mutableStateOf(TextFieldValue(start, TextRange(start.length))) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Look.colors.card)
            // The sign and the edges are part of the field to anyone tapping it.
            .pointerInput(Unit) { detectTapGestures { first.requestFocus() } }.padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("$", style = Type.figure, color = Look.colors.quiet)
        BasicTextField(
            words,
            {
                if (it.text.length <= 12) words = it
                onChange(words.text)
            },
            Modifier.fillMaxWidth().focusRequester(first).semantics { contentDescription = label },
            singleLine = true,
            textStyle = Type.figure.copy(color = Look.colors.ink),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            cursorBrush = SolidColor(Look.colors.onChosen),
        )
    }
}

/** One bill or pay: who it is, when it came, and every way to put it right. */
@Composable
fun RegularScreen(money: Money, key: String, f: Figures, today: LocalDate, onDone: () -> Unit) {
    val r = f.found.find { it.key == key }
    val said = money.data.plan.said[key]
    val saved = money.data.accounts.flatMap { it.entries }.filter { keyOf(it.open()) == key }.sortedByDescending { it.day }
    var naming by remember(key) { mutableStateOf<SavedEntry?>(null) }
    var all by remember(key) { mutableStateOf(false) }
    val ended = said?.ended?.let(LocalDate::ofEpochDay)
    val income = key.startsWith("+")
    var name by remember(key) { mutableStateOf(said?.name ?: r?.name ?: saved.firstOrNull()?.let { plainName(it.name) }.orEmpty()) }
    fun change(how: (io.github.jd2005l.budgetcopilot.bank.Said) -> io.github.jd2005l.budgetcopilot.bank.Said) = money.change { it.say(key, how) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val paint = if (income) Look.colors.income else Look.colors.bill
        BlockCard(paint, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(24.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name.ifBlank { saved.firstOrNull()?.let { plainName(it.name) }.orEmpty() }, style = Type.name, color = paint.on)
                if (r != null && said?.out != true) {
                    Text(r.about(), style = Type.figure, color = paint.on)
                    Text("Next: ${r.next().near(today)}", style = Type.strong, color = paint.on)
                    if (r.varies) Text(
                        "An estimate from the last ${minOf(6, r.seen.size)}, ${if (income) "on the low side" else "on the high side"}. The real amount takes its place when it comes in.",
                        style = Type.small, color = paint.soft,
                    )
                } else Text(
                    if (ended != null) "Ended on ${ended.format(brief)}" else if (said?.rhythm != null && !said.off && saved.isNotEmpty()) "Nothing since ${saved[0].open().date.format(brief)}, so it isn't counted" else "Not counted",
                    style = Type.strong, color = paint.on,
                )
            }
        }
        val late = r?.overdue()
        if (late != null && said?.out != true) {
            Text("It was due ${late.format(brief)}, and your downloads don't show it. Its money stays set aside until it does.", style = Type.strong)
            Group {
                OpenRow("It still has to be paid", "Keep the money aside", onDone)
                OpenRow("I paid it another way, or it's skipped", "Counts again from ${r.days().first { it > late }.near(today)}") { change { it.copy(skipped = late.toEpochDay()) } }
                OpenRow("It has ended", "Stop setting money aside for it") { change { it.copy(off = true) } }
            }
        }
        Text(if (income) "Who pays this?" else "What is this bill?", style = Type.name)
        val later = settling()
        WordField("Name", name, if (income) "Employer's name" else "Name of the bill") {
            name = it
            later { change { s -> s.copy(name = it.trim().ifEmpty { null }) } }
        }
        val other = remember(money.data, name) { money.data.called(key, name, today) }
        if (other != null) Group { OpenRow("You have another ${name.trim()}", "Tap to put them together. All the lines of both then count as one.") { money.change { it.joined(key, other) }; onDone() } }
        else Text("The name goes for every line from this payee, the ones to come too.", Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet)
        if (r != null && said?.out != true && (said?.unused == true || subscriptions(listOf(r)).isNotEmpty())) UnusedRow(said?.unused == true) { on -> change { it.copy(unused = on) } }
        if (income && said?.off != true && (r != null || ended != null)) Group {
            if (ended != null || r == null) OpenRow("It still comes", "Count it again") { change { it.copy(ended = null) } }
            else {
                val last = r.seen.last().date
                OpenRow(
                    if (r.missed()) "Nothing since ${last.format(brief)}. Has it ended?" else "Has this job or pay ended?",
                    if (r.missed()) "Tap if it has. Is it only late? Leave it, and it's still counted." else "Tap if it has. Your number stops counting on it.",
                ) { change { it.copy(ended = last.toEpochDay()) } }
            }
        }
        if (ended == null) Text("How often it comes", style = Type.name)
        if (ended == null) Pick<Rhythm?>((if (income) Rhythm.OF_PAY else Rhythm.entries) + null, if (said?.off == true) null else r?.rhythm ?: said?.rhythm, { it?.label ?: if (income) "It isn't regular pay" else "It isn't a regular bill" }) { c ->
            change { s -> if (c == null) s.copy(off = true) else s.copy(off = false, rhythm = c) }
        }
        if (saved.isNotEmpty()) {
            Text("Every line from this payee", style = Type.name)
            Text(if (income) "Is one from another employer? Tap it, and type who paid it." else "Is one for something else? Tap it, and type what it was for.", style = Type.small, color = Look.colors.quiet)
            Group {
                saved.take(if (all) 100 else 8).forEach { e ->
                    LineRow(e, if (income) "Say who paid it" else "Say what it was for") { naming = if (naming == e) null else e }
                    if (naming == e) WhoPaid(income, later = saved.any { o -> o.day > e.day }) { who, after ->
                        naming = null
                        val rest = saved.any { o -> o != e && !(after && o.day >= e.day) }
                        money.change { d -> d.cameFrom(e, who, after) }
                        if (!rest) onDone()
                    }
                }
                if (saved.size > 8 && !all) OpenRow("Show all ${saved.size}", null) { all = true }
            }
        }
        BigButton("Done", onDone)
    }
}

/** One transaction: who the bank says it was, when, and how much. */
@Composable
private fun LineRow(e: SavedEntry, label: String, more: String? = null, onClick: () -> Unit) {
    val it = e.open()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(it.name, style = Type.body)
            Text(it.date.format(brief) + more?.let { m -> ". $m" }.orEmpty(), style = Type.small, color = Look.colors.quiet)
        }
        Text(Cents(Math.abs(it.amount.value)).asExact(), style = Type.strong)
    }
}

/** Who one deposit came from, or what one payment was for, when the bank's words don't say it. */
@Composable
private fun WhoPaid(income: Boolean, later: Boolean, onSave: (String, Boolean) -> Unit) {
    var who by remember { mutableStateOf("") }
    var after by remember { mutableStateOf(true) }
    Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WordField(if (income) "Who paid this" else "What this was for", who, if (income) "Employer's name" else "Name of the bill", fill = Look.colors.ground) { who = it }
        if (later) SwitchRow("The later ones too", "Newer ones like it get this name as well", after) { after = it }
        BigButton("Save", { if (who.isNotBlank()) onSave(who, after) }, enabled = who.isNotBlank())
    }
}

/** The other way around: type the name of an employer or a bill, then tap one of its transactions. Its payee does the rest. */
@Composable
fun AddRegularScreen(money: Money, today: LocalDate, onPick: (String) -> Unit) {
    var how by remember { mutableStateOf(0) }
    val income = how == 0
    var name by remember { mutableStateOf("") }
    var find by remember { mutableStateOf("") }
    val lines = remember(money.data, income) {
        val can = candidates(money.data.pots()).flatMap { it.second.keys }.toSet()
        money.data.accounts.flatMap { it.entries }.filter { (it.cents > 0) == income && keyOf(it.open()) in can }.sortedByDescending { it.day }
    }
    val shown = lines.filter { find.isBlank() || find.trim() in it.name || it.name.contains(find.trim(), ignoreCase = true) || find.trim().removePrefix("$") in Cents(Math.abs(it.cents)).asExact().replace(",", "") }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Pick(listOf(0, 1, 2), how, { listOf("An employer, or other pay", "A bill from my transactions", "A bill or cost I'll type in")[it] }, { if (it == 2) "Rent, insurance, a car repair: anything still to come" else null }) { how = it }
        if (how == 2) {
            BillForm(money, today, null) { onPick(it) }
            return@Column
        }
        Text("What do you call it?", style = Type.name)
        WordField("Name", name, if (income) "Employer's name" else "Name of the bill") { name = it }
        Text(if (income) "Tap one time they paid you" else "Tap one time you paid it", style = Type.name)
        Text("One is enough. Every line from the same payee follows, the ones to come too.", style = Type.small, color = Look.colors.quiet)
        if (lines.size > 12) WordField("Find", find, "Find by name or amount") { find = it }
        if (shown.isEmpty()) Text(if (lines.isEmpty()) "Nothing here yet. Bring in your transactions first." else "Nothing matches.", style = Type.strong)
        else Group {
            shown.take(60).forEach { e ->
                val key = keyOf(e.open())
                LineRow(e, "Choose", money.data.plan.said[key]?.name?.let { "Called $it now" }) {
                    // Put together with one that has this name already, it goes on under that one's key.
                    val other = money.data.called(key, name, today)
                    money.change { it.named(key, name, today) }
                    onPick(other ?: key)
                }
            }
        }
    }
}
