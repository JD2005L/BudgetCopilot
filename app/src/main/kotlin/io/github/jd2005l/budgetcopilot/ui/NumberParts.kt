package io.github.jd2005l.budgetcopilot.ui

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
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.CardDue
import io.github.jd2005l.budgetcopilot.bank.Figures
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.SavedEntry
import io.github.jd2005l.budgetcopilot.bank.cameFrom
import io.github.jd2005l.budgetcopilot.bank.counted
import io.github.jd2005l.budgetcopilot.bank.open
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

class NumberActions(val cards: List<CardDue>, val onCard: (String) -> Unit, val onRegular: (String) -> Unit, val onAfford: () -> Unit, val onGoals: () -> Unit, /** What to pay to cards that are being cleared, by id. */ val toPay: List<CardDue> = emptyList(), val onClear: (String) -> Unit = {}, /** Cards that were going to be paid in full. */ val full: List<Pair<String, String>> = emptyList(), /** In savings accounts. */ val savings: Cents = Cents.ZERO, /** Spent more than the number, and not made up yet. */ val behind: Boolean = false, /** More than one of them pays, so a payday needs a name. */ val pays: Int = 1)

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
        Icon(Icons.ask, null, Modifier.size(20.dp), tint = Look.colors.onChosen)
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
    if (ChronoUnit.DAYS.between(o.knownTo, today) > 3) Text(
        "Worked out from what the bank showed on ${o.knownTo.format(brief)}. Newer transactions make it exact.",
        Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet,
    )
}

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
    val coming = o?.bills?.distinctBy { it.regular.key } ?: bills.map { Expected(it, it.next()) }
    val (soon, later) = coming.partition { before == null || it.day < before }
    if (soon.isNotEmpty()) Part(if (before == null) "Coming up" else "Before payday") { soon.forEach { RegularRow(it, o, today, onRegular) } }
    if (later.isNotEmpty()) Part("After payday") { later.forEach { RegularRow(it, o, today, onRegular) } }
    CardRows(data, today, onCard)
    if (renews.isNotEmpty()) Group {
        val cancel = renews.count { data.plan.said[it.key]?.unused == true }
        OpenRow("Subscriptions", "${renews.size} small ${if (renews.size == 1) "thing" else "things"}, about ${Cents(renews.map { it.aYear() }.total().value / 12).asDollars()} a month" + if (cancel > 0) ". $cancel to cancel." else "", onRenews)
    }
    if (pay.isNotEmpty()) Part("Pay") { pay.forEach { RegularRow(Expected(it, it.next()), o, today, onRegular) } }
    val not = f.found.filter(off)
    if (not.isNotEmpty()) Part("Not counted") { not.forEach { r -> OpenRow(r.name, if (data.plan.said[r.key]?.ended != null) "Ended. Tap if it's back." else "Tap to count it again") { onRegular(r.key) } } }
    Group { OpenRow("Something missing?", "Pick it from your transactions", onMissing) }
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

/** The ones found, to say yes or no to. */
@Composable
fun PickRegulars(money: Money, found: List<Regular>, today: LocalDate) {
    Group {
        found.forEach { r ->
            SwitchRow(r.name, "${r.rhythm.label}. ${r.about()}. Next: ${r.next().near(today)}.", money.data.plan.said[r.key]?.out != true) { on ->
                money.change { it.say(r.key) { s -> s.copy(off = !on, ended = if (on) null else s.ended) } }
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

/** One bill or pay: when it came, and every way to put it right. */
@Composable
fun RegularScreen(money: Money, key: String, f: Figures, today: LocalDate, onDone: () -> Unit) {
    val r = f.found.find { it.key == key }
    val said = money.data.plan.said[key]
    val saved = money.data.accounts.flatMap { it.entries }.filter { keyOf(it.open()) == key }.sortedByDescending { it.day }
    val entries = saved.map { it.open() }
    var naming by remember(key) { mutableStateOf<SavedEntry?>(null) }
    val ended = said?.ended?.let(LocalDate::ofEpochDay)
    val income = key.startsWith("+")
    var name by remember(key) { mutableStateOf(said?.name ?: r?.name ?: entries.firstOrNull()?.let { tidy(it.name) }.orEmpty()) }
    fun change(how: (io.github.jd2005l.budgetcopilot.bank.Said) -> io.github.jd2005l.budgetcopilot.bank.Said) = money.change { it.say(key, how) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val paint = if (income) Look.colors.income else Look.colors.bill
        BlockCard(paint, Modifier.fillMaxWidth(), corner = 32, padding = PaddingValues(24.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicTextField(
                    name,
                    {
                        name = it.replace("\n", "").take(40)
                        change { s -> s.copy(name = name.trim().ifEmpty { null }) }
                    },
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics { contentDescription = "Name" },
                    textStyle = Type.name.copy(color = paint.on), cursorBrush = SolidColor(paint.on), singleLine = true,
                )
                if (r != null && said?.out != true) {
                    Text(r.about(), style = Type.figure, color = paint.on)
                    Text("Next: ${r.next().near(today)}", style = Type.strong, color = paint.on)
                    if (r.varies) Text(
                        "An estimate from the last ${minOf(6, r.seen.size)}, ${if (income) "on the low side" else "on the high side"}. The real amount takes its place when it comes in.",
                        style = Type.small, color = paint.soft,
                    )
                } else Text(if (ended != null) "Ended on ${ended.format(brief)}" else "Not counted", style = Type.strong, color = paint.on)
            }
        }
        if (r != null && said?.out != true && (said?.unused == true || subscriptions(listOf(r)).isNotEmpty())) UnusedRow(said?.unused == true) { on -> change { it.copy(unused = on) } }
        if (income && r != null && said?.off != true) Group {
            val last = r.seen.last().date
            if (ended != null) OpenRow("It still comes", "Count it again") { change { it.copy(ended = null) } }
            else OpenRow(
                if (r.missed()) "Nothing since ${last.format(brief)}. Has it ended?" else "Has this job or pay ended?",
                if (r.missed()) "Tap if it has. Is it only late? Leave it, and it's still counted." else "Tap if it has. Your number stops counting on it.",
            ) { change { it.copy(ended = last.toEpochDay()) } }
        }
        if (ended == null) Text("How often it comes", style = Type.name)
        if (ended == null) Pick<Rhythm?>(Rhythm.entries + null, if (said?.off == true) null else r?.rhythm, { it?.label ?: if (income) "It isn't regular pay" else "It isn't a regular bill" }) { c ->
            change { s -> if (c == null) s.copy(off = true) else s.copy(off = false, rhythm = c) }
        }
        if (entries.isNotEmpty()) {
            Text("When it came", style = Type.name)
            if (income) Text("Is one from another employer? Tap it, and type who paid it.", style = Type.small, color = Look.colors.quiet)
            Group {
                saved.take(8).forEach { e ->
                    val it = e.open()
                    Row(
                        Modifier.fillMaxWidth().then(if (income) Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Say who paid it") { naming = if (naming == e) null else e } else Modifier).padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(it.date.format(brief), style = Type.body, modifier = Modifier.weight(1f))
                        Text(Cents(Math.abs(it.amount.value)).asExact(), style = Type.strong)
                    }
                    if (naming == e) WhoPaid(later = saved.any { o -> o.day > e.day }) { who, after ->
                        naming = null
                        val rest = saved.any { o -> o != e && !(after && o.day >= e.day) }
                        money.change { d -> d.cameFrom(e, who, after) }
                        if (!rest) onDone()
                    }
                }
            }
        }
        BigButton("Done", onDone)
    }
}

/** Who one deposit came from, when the bank's words don't say it. */
@Composable
private fun WhoPaid(later: Boolean, onSave: (String, Boolean) -> Unit) {
    var who by remember { mutableStateOf("") }
    var after by remember { mutableStateOf(true) }
    Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WordField("Who paid this", who, "Employer's name", fill = Look.colors.ground) { who = it }
        if (later) SwitchRow("The later ones too", "Newer ones like it get this name as well", after) { after = it }
        BigButton("Save", { if (who.isNotBlank()) onSave(who, after) }, enabled = who.isNotBlank())
    }
}

/** Everything that isn't regular yet, one row for each shop or payer. */
@Composable
fun MissingScreen(money: Money, f: Figures, onPick: (String) -> Unit) {
    val known = f.found.map { it.key }.toSet()
    val rest = candidates(money.data.pots()).flatMap { it.second.entries }.filter { it.key !in known }.sortedByDescending { (_, l) -> l.maxOf { it.date } }.take(60)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Tap a bill or pay that comes back. Then say how often.", style = Type.body, color = Look.colors.quiet)
        if (rest.isEmpty()) Text("Every transaction is accounted for.", style = Type.strong)
        else Group {
            rest.forEach { (key, l) ->
                val last = l.maxBy { it.date }
                OpenRow(tidy(last.name), "${if (last.amount > Cents.ZERO) "In" else "Out"}, ${Cents(Math.abs(last.amount.value)).asExact()} on ${last.date.format(brief)}") { onPick(key) }
            }
        }
    }
}
