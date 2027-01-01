package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.ahead
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.guide.plain
import io.github.jd2005l.budgetcopilot.money.Ahead
import io.github.jd2005l.budgetcopilot.money.AheadDay
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.Mood
import io.github.jd2005l.budgetcopilot.money.What
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.nearestDollars
import io.github.jd2005l.budgetcopilot.money.total
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val date = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val full = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)
private val monthAndYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

// These mean the same in every set of colours.
private val DIPS = Paint(Color(0xFFFFD84A), Color(0xFF15151F), Color(0xFF3D3210))
private val EMPTY = Paint(Color(0xFFC9241A), Color.White, Color(0xFFFFE9E5))
private val STOP = Paint(Color(0xFFFF8A73), Color(0xFF2A0E09), Color(0xFF4A1B12))
private val PAY = Paint(Color(0xFF14784A), Color.White, Color.White)
private val OUT = Paint(Color(0xFF3B5BDB), Color.White, Color.White)

/** Before there is a number there is nothing to look ahead from. */
@Composable
fun AffordFirst(bank: BankCard, onNumber: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScreenTitle("Can I afford this?")
        Text("Type a price, and a calendar shows every day after it. It needs your transactions and your number first.", style = Type.body, color = Look.colors.quiet)
        if (bank.has) BigButton("Get my number", onNumber) else BigButton(bank.button, bank.onImport)
    }
}

/** A price, a day, and every day after that: what comes, what goes and about what is left. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AffordScreen(data: MoneyData, today: LocalDate, onFloor: () -> Unit, onFit: () -> Unit, onSave: (Long) -> Unit) {
    val a = remember(data, today) { data.ahead(today) } ?: return
    var price by rememberSaveable { mutableLongStateOf(0) }
    var picked by rememberSaveable { mutableLongStateOf(0) }
    val on = maxOf(today, minOf(LocalDate.ofEpochDay(picked), a.days.last().day))
    var month by rememberSaveable { mutableIntStateOf(0) }
    fun show(day: LocalDate) {
        picked = day.toEpochDay()
        month = (day.year - today.year) * 12 + day.monthValue - today.monthValue
    }
    var open by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            ScreenTitle("Can I afford this?")
            SmallButton("Floor ${Cents(data.plan.cushion).asDollars()}", onFloor, Paint(Look.colors.chosen, Look.colors.onChosen, Look.colors.onChosen))
        }
        AmountField("Price", if (price == 0L) "" else plain(price)) { price = readTyped(it)?.coerceAtLeast(0) ?: 0 }
        Verdict(data, a, Cents(price), on, today, ::show) { onSave(price) }
        Month(a, Cents(price), on, today.withDayOfMonth(1).plusMonths(month.toLong()), today, month, { month = it }, open) {
            // The same day again puts its details away.
            open = !(open && it == on)
            picked = it.toEpochDay()
        }
        Chart(a, Cents(price), on, today)
        Text(
            "Days ahead are estimates, with about ${a.everyday.nearestDollars()} of usual spending each day. Your floor is still in them, and what's set aside for goals isn't." +
                if (a.pay) "" else " No regular pay is known yet, so it looks one month ahead.",
            Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet,
        )
        FitLink("That's why they aren't the amount on Home.", onFit)
    }
}

@Composable
private fun Verdict(data: MoneyData, a: Ahead, price: Cents, on: LocalDate, today: LocalDate, onTry: (LocalDate) -> Unit, onSave: () -> Unit) {
    val o = remember(a, price, on) { a.outcome(price, on) }
    val best = remember(a, price) { if (price > Cents.ZERO) a.best(price) else null }
    val low = "about ${o.left.nearestDollars()} on ${o.low.day.format(date)}"
    val whenIs = if (on == today) "today" else "on ${on.format(date)}"
    val (paint, title, text) = if (price == Cents.ZERO) when (o.mood) {
        Mood.FINE -> Triple(Look.colors.income, "Looking good", "Every bill ahead is covered. The lowest you reach is $low. Type a price to see what it would change.")
        Mood.DIPS -> Triple(DIPS, "A bit close", "Without buying anything, you'd use some of your floor: $low.")
        Mood.EMPTY -> Triple(STOP, "It's tight ahead", if (o.left < Cents.ZERO) "With your usual spending, you'd be about ${Cents(-o.left.value).nearestDollars()} short on ${o.low.day.format(date)}." else "With your usual spending, you'd have $low.")
    } else when (o.mood) {
        Mood.FINE -> Triple(Look.colors.income, if (on == today) "Yes, you can" else "Yes, ${if (on == best) "from" else "on"} ${on.format(date)}", "Every bill is paid and you stay above your floor. The lowest you reach is $low.")
        Mood.DIPS -> Triple(DIPS, "You could, but it dips", if (o.anyway) "Your floor is needed even without this. With it, you'd have $low." else "Bills are still paid, but it uses your safety floor. You'd have $low.")
        Mood.EMPTY -> Triple(
            STOP, if (on == today) "Not today" else "Not on ${on.format(date)}",
            (if (o.left < Cents.ZERO) "You'd be about ${Cents(-o.left.value).nearestDollars()} short on ${o.low.day.format(date)}." else "You'd have only $low.") + if (o.anyway) " It's tight then even without this." else "",
        )
    }
    val number = remember(data, price, on) {
        if (price == Cents.ZERO || o.mood != Mood.FINE) null
        else {
            val was = data.figures(today).outlook!!.most.asDollars()
            data.figures(today, price, on).outlook!!.most.asDollars().takeIf { it != was }?.let { "Your number would go from $was to $it a day." }
        }
    }
    BlockCard(paint, Modifier.fillMaxWidth(), corner = 30, padding = PaddingValues(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = Type.title, color = paint.on)
                Text(listOfNotNull(text, number).joinToString(" "), style = Type.body, color = paint.soft)
            }
            if (price > Cents.ZERO && o.mood != Mood.FINE) {
                val dark = Paint(Color(0xFF15151F), Color.White, Color.White)
                if (best != null) SmallButton("Try ${if (best == today) "today" else best.format(full)}", { onTry(best) }, dark)
                else SmallButton("Save for it instead", onSave, dark)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Month(a: Ahead, price: Cents, on: LocalDate, first: LocalDate, today: LocalDate, month: Int, onMonth: (Int) -> Unit, open: Boolean, onPick: (LocalDate) -> Unit) {
    val byDay = remember(a) { a.days.associateBy { it.day } }
    val last = (a.days.last().day.minusDays(6)).let { (it.year - today.year) * 12 + it.monthValue - today.monthValue }.coerceAtLeast(0).coerceAtMost(2)
    val scale = LocalDensity.current
    // Seven columns only hold so much. A tap shows everything in a day at the size someone chose.
    val fits = Density(scale.density, minOf(scale.fontScale, 1.2f))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Turn(back = true, month > 0) { onMonth(month - 1) }
            Text(first.format(monthAndYear), Modifier.weight(1f), style = Type.name, textAlign = TextAlign.Center)
            Turn(back = false, month < last) { onMonth(month + 1) }
        }
        Text("Tap a day to see what happens on it.", Modifier.fillMaxWidth(), style = Type.small, color = Look.colors.quiet, textAlign = TextAlign.Center)
        CompositionLocalProvider(LocalDensity provides fits) {
            Row(Modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { Text(it, Modifier.weight(1f), style = Type.small, color = Look.colors.quiet, textAlign = TextAlign.Center, maxLines = 1) }
            }
            val lead = first.dayOfWeek.value % 7
            val weeks = (lead + first.lengthOfMonth() + 6) / 7
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(weeks) { w ->
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(7) { d ->
                            val day = first.plusDays((w * 7L + d - lead))
                            val it = byDay[day]
                            if (it == null) Box(Modifier.weight(1f).height(56.dp), Alignment.TopStart) {
                                if (day.month == first.month) Text("${day.dayOfMonth}", Modifier.padding(start = 7.dp, top = 5.dp).clearAndSetSemantics { }, style = Type.small, color = Look.colors.quiet)
                            } else DayCell(a, it, price, on, compact = scale.fontScale > 1.1f, Modifier.weight(1f).fillMaxHeight()) { onPick(day) }
                        }
                    }
                    // Right under its week, where the finger is.
                    val here = (0L..6L).map { first.plusDays(w * 7L + it - lead) }
                    if (open && on in here) byDay[on]?.let { CompositionLocalProvider(LocalDensity provides scale) { DayCard(a, it, price) } }
                }
            }
        }
        FlowRow(Modifier.padding(top = 2.dp, start = 2.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Key(PAY.fill, RoundedCornerShape(3.dp), "Payday")
            Key(OUT.fill, RoundedCornerShape(3.dp), "Bill or card")
            Key(DIPS.fill, RoundedCornerShape(3.dp), "In your floor")
            Key(EMPTY.fill, RoundedCornerShape(3.dp), "Near zero")
        }
    }
}

@Composable
private fun Turn(back: Boolean, can: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(17.dp)).clickable(can, role = Role.Button, onClick = onClick), Alignment.Center) {
        Icon(if (back) Icons.back else Icons.next, if (back) "Month before" else "Next month", Modifier.size(20.dp), tint = if (can) Look.colors.ink else Look.colors.line)
    }
}

@Composable
private fun Key(color: Color, shape: Shape, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(shape).background(color))
        Text(text, style = Type.small, color = Look.colors.quiet)
    }
}

/** "$1,308", or "$1.3k" where there is less room. */
private fun Cents.brief(compact: Boolean): String {
    val dollars = Math.round(value / 100.0)
    val hundreds = (Math.abs(dollars) + 50) / 100
    return if (Math.abs(dollars) >= 10_000 || compact && hundreds >= 10) "${if (dollars < 0) "-" else ""}$" + (if (Math.abs(dollars) >= 10_000) "${(Math.abs(dollars) + 500) / 1000}" else "${hundreds / 10}.${hundreds % 10}") + "k"
    else Cents(dollars * 100).asDollars()
}

@Composable
private fun DayCell(a: Ahead, d: AheadDay, price: Cents, on: LocalDate, compact: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val left = a.left(d, price, on)
    val mood = a.mood(left, d.floor)
    val paint = when (mood) {
        Mood.FINE -> Paint(Look.colors.card, Look.colors.ink, Look.colors.ink)
        Mood.DIPS -> DIPS
        Mood.EMPTY -> EMPTY
    }
    val spoken = d.day.format(full) + ", about ${left.nearestDollars()} left" + (if (mood == Mood.DIPS) ", in your floor" else if (mood == Mood.EMPTY) ", near zero" else "") +
        d.happens.joinToString("") { ", ${it.name}" }
    Box(
        modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(13.dp)).background(paint.fill)
            .then(if (d.day == on) Modifier.border(3.dp, if (mood == Mood.FINE) Look.colors.onChosen else if (mood == Mood.DIPS) DIPS.on else Look.colors.ink, RoundedCornerShape(13.dp)) else Modifier)
            .clickable(onClick = onPick)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                selected = d.day == on
                onClick(null) { onPick(); true }
            },
    ) {
        Column(Modifier.padding(top = 5.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("${d.day.dayOfMonth}", Modifier.padding(start = 7.dp), style = Type.small.copy(fontWeight = Type.strong.fontWeight), color = paint.on)
            val pay = d.happens.filter { it.what == What.PAY }.map { it.amount }.total()
            val out = d.happens.filter { it.what == What.BILL || it.what == What.CARD }.map { it.amount }.total()
            if (pay != Cents.ZERO) Tag("+" + pay.brief(compact), PAY, mood)
            if (out != Cents.ZERO) Tag(out.brief(compact), OUT, mood)
        }
        Text(left.brief(compact), Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp), style = Type.small.copy(fontSize = 12.sp, lineHeight = 15.sp, letterSpacing = (-0.2).sp), color = paint.on, maxLines = 1, softWrap = false)
    }
}

/** What comes or goes on a day, across the whole width of it. Its colours are never the ones that warn. */
@Composable
private fun Tag(text: String, paint: Paint, mood: Mood) {
    val shape = RoundedCornerShape(6.dp)
    Text(
        text, Modifier.fillMaxWidth().padding(horizontal = 3.dp).then(if (mood == Mood.FINE) Modifier else Modifier.border(1.dp, Color.White, shape)).clip(shape).background(paint.fill).padding(vertical = 2.dp),
        style = Type.small.copy(fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = (-0.3).sp, fontWeight = Type.button.fontWeight), color = paint.on, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
    )
}

/** Everything on the day that was tapped. */
@Composable
private fun DayCard(a: Ahead, d: AheadDay, price: Cents) {
    val view = remember { BringIntoViewRequester() }
    val bar = with(LocalDensity.current) { 130.dp.toPx() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // Scrolls just enough, and past the tabs that lie over the foot of the screen.
    LaunchedEffect(d.day, size) { if (size != IntSize.Zero) view.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + bar)) }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).bringIntoViewRequester(view).onSizeChanged { size = it }
            .clip(RoundedCornerShape(22.dp)).background(Look.colors.card).border(2.dp, Look.colors.onChosen, RoundedCornerShape(22.dp)).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(d.day.format(full), style = Type.strong)
            if (price > Cents.ZERO) Line("This", "-${price.asDollars()}")
            if (d.happens.isEmpty()) Text("No pay or bills on this day.", style = Type.body, color = Look.colors.quiet)
            d.happens.forEach {
                val mark = if (it.what == What.PAY) PAY.fill else if (it.what == What.GOAL) Look.colors.quiet else OUT.fill
                Line(it.name, (if (it.about) "about " else "") + (if (it.amount > Cents.ZERO) "+" else "") + it.amount.asDollars(), mark = mark)
            }
            if (a.everyday > Cents.ZERO) Line("Usual spending", "about -${a.everyday.nearestDollars()}")
            Line("Left at the end", "about ${a.left(d, price, d.day).nearestDollars()}", strong = true)
            if (d.floor > Cents.ZERO) Line("Your floor by then", d.floor.asDollars())
        }
    }
}

@Composable
private fun Line(name: String, amount: String, strong: Boolean = false, mark: Color? = null) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (mark != null) Box(Modifier.size(12.dp).clip(RoundedCornerShape(4.dp)).background(mark))
        Text(name, Modifier.weight(1f), style = if (strong) Type.strong else Type.body, color = if (strong) Look.colors.ink else Look.colors.quiet)
        Text(amount, style = Type.strong)
    }
}

private const val EIGHT_WEEKS = 57

/** The same days as a line: with it, without it, and the floor. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chart(a: Ahead, price: Cents, on: LocalDate, today: LocalDate) {
    val days = a.days.take(EIGHT_WEEKS)
    if (days.size < 3) return
    val buying = price > Cents.ZERO
    val with = days.map { a.left(it, price, on).value }
    val without = days.map { it.left.value }
    val floor = days.map { it.floor.value }
    val top = maxOf((with + without + floor).max(), 100_00L)
    val bottom = minOf(with.min(), without.min(), -top / 6)
    val ink = Look.colors.ink
    val quiet = Look.colors.quiet
    val low = with.min()
    val spoken = "A line of what's left over the next ${if (a.pay) "eight weeks" else "month"}. ${if (buying) "If you buy it, it" else "It"} goes from about ${Cents(with.first()).nearestDollars()} to about ${Cents(with.last()).nearestDollars()}, and is lowest at about ${Cents(low).nearestDollars()} on ${days[with.indexOf(low)].day.format(date)}."
    Group {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (a.pay) "The next eight weeks" else "The next month", style = Type.strong)
            Box(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = spoken }) {
                Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                    fun y(v: Long) = size.height * (top - v) / (top - bottom).toFloat()
                    fun x(i: Int) = size.width * i / (days.size - 1)
                    fun path(l: List<Long>) = Path().apply { l.forEachIndexed { i, v -> if (i == 0) moveTo(0f, y(v)) else lineTo(x(i), y(v)) } }
                    drawRect(EMPTY.fill.copy(alpha = 0.2f), Offset(0f, y(0)), Size(size.width, size.height - y(0)))
                    // Everything from zero up to the floor is a band, so a line that dips into it shows right away.
                    drawPath(path(floor).apply { lineTo(size.width, y(0)); lineTo(0f, y(0)); close() }, DIPS.fill.copy(alpha = 0.4f))
                    if (buying) drawPath(path(without), quiet, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx()))))
                    drawPath(path(with), ink, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
                    val at = days.indexOfFirst { it.day == on }
                    if (buying && at >= 0) {
                        drawCircle(ink, 6.dp.toPx(), Offset(x(at), y(with[at])))
                        drawCircle(DIPS.fill, 3.5.dp.toPx(), Offset(x(at), y(with[at])))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(0, (days.size - 1) / 2, days.size - 1).forEach { Text(if (it == 0) "Today" else days[it].day.format(date), style = Type.small, color = quiet) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LineKey(ink, if (buying) "If you buy it" else "What's left")
                if (buying) LineKey(quiet, "If you don't", dots = true)
                if (floor.last() > 0) Key(DIPS.fill.copy(alpha = 0.6f), RoundedCornerShape(3.dp), "Your floor")
                Key(EMPTY.fill.copy(alpha = 0.35f), RoundedCornerShape(3.dp), "Below zero")
            }
        }
    }
}

@Composable
private fun LineKey(color: Color, text: String, dots: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.width(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (dots) repeat(4) { Spacer(Modifier.size(2.dp).background(color)) } else Spacer(Modifier.fillMaxWidth().height(3.dp).background(color))
        }
        Text(text, style = Type.small, color = Look.colors.quiet)
    }
}
