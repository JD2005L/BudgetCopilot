package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.ai.SecondLook
import io.github.jd2005l.budgetcopilot.bank.Finding
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.MoneyData
import io.github.jd2005l.budgetcopilot.bank.Sight
import io.github.jd2005l.budgetcopilot.bank.agreed
import io.github.jd2005l.budgetcopilot.bank.change
import io.github.jd2005l.budgetcopilot.bank.nameless
import io.github.jd2005l.budgetcopilot.bank.open
import io.github.jd2005l.budgetcopilot.bank.refused
import io.github.jd2005l.budgetcopilot.bank.sights
import io.github.jd2005l.budgetcopilot.bank.tidy
import io.github.jd2005l.budgetcopilot.money.Cents
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.asExact
import io.github.jd2005l.budgetcopilot.money.keyOf
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayOf = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)

private fun MoneyData.nameFor(key: String): String = plan.said[key]?.name
    ?: accounts.flatMap { it.entries }.filter { keyOf(it.open()) == key }.maxByOrNull { it.day }?.let { tidy(it.name) }.orEmpty()

private class Words(val title: String, val text: String, val yes: String, val no: String)

/** The app's own words and figures. Nothing ChatGPT wrote is ever shown here. */
private fun MoneyData.words(f: Finding): Words {
    val name = nameFor(f.keys[0])
    return when (f.what) {
        Sight.SAME -> Words("Are $name and ${nameFor(f.keys[1])} the same bill?", "One stopped about when the other began. Together, the app knows better when it's next and how much.", "Same bill", "Not the same")
        Sight.BILL -> Words("Does $name come ${f.every!!.label.lowercase()}?", if (f.keys[0].startsWith("+")) "Then the app can count on it as pay." else "Then the app can set it aside before it comes.", "Yes, count it", "No")
        Sight.HABIT -> Words("Is $name really a bill?", "It looks like ordinary shopping. If so, nothing has to be set aside for it.", "It's shopping", "It's a bill")
        Sight.TWICE -> {
            val (a, b) = f.days.map(LocalDate::ofEpochDay)
            Words("Did $name charge you two times?", "${Cents(-f.cents).asExact()} on ${a.format(dayOf)}" + (if (a == b) ", twice" else " and again on ${b.format(dayOf)}") + ". If you only bought once, ask the shop or your bank. Nothing changes in the app.", "I'll ask", "It's right")
        }
    }
}

/** Turning on the double-check, what it sends, and what it found. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecondScreen(look: SecondLook, money: Money, connected: Boolean, today: LocalDate, onConnect: () -> Unit) {
    val data = money.data
    val on = look.on
    val open = remember(data, today) { data.sights(today) }
    var shown by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (on) {
            Text(
                when {
                    look.busy -> "ChatGPT is looking. You can leave this page."
                    look.problem != null -> look.problem!!.why
                    data.second.last == null -> "It looks after your next import."
                    open.isEmpty() -> "Last checked ${LocalDate.ofEpochDay(data.second.last!!).format(dayOf)}. Nothing to change."
                    else -> "Worth a look. The app checked each one against its own figures. You decide."
                },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.body,
            )
            open.forEach { f ->
                val w = data.words(f)
                val change = remember(data, f, today) { data.change(f, today) }
                BlockCard(Look.colors.bill, Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(w.title, style = Type.strong, color = Look.colors.bill.on)
                        Text(w.text + (change?.let { (now, then) -> " Your number would go from ${now.asDollars()} to ${then.asDollars()} a day." } ?: ""), style = Type.small, color = Look.colors.bill.soft)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallButton(w.yes, { money.change { it.agreed(f) } }, Look.colors.dark)
                            SmallButton(w.no, { money.change { it.refused(f) } }, Look.colors.dark)
                        }
                    }
                }
            }
        } else {
            Text("ChatGPT can spot what the app gets wrong: a bill that changed its name, one that was missed, or something charged two times. The app does the sums, and you say yes or no to each change.", style = Type.body)
        }
        BlockCard(Look.colors.income, Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (on) "What is sent" else "What would be sent", style = Type.name, color = Look.colors.income.on)
                for ((what, sent) in listOf(
                    "The dates and amounts of the last four months of transactions" to true,
                    "Well-known companies, like Netflix or Costco, and plain words like \"insurance\" or \"transfer\"" to true,
                    "Names of people, employers and any other shop. They become numbers." to false,
                    "Account and card numbers, and your balances" to false,
                    "Anything you typed, like nicknames and goals" to false,
                )) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(if (sent) Icons.check else Icons.close, if (sent) "Sent" else "Not sent", Modifier.size(22.dp), tint = Look.colors.income.on)
                    Text(what, style = Type.body, color = Look.colors.income.on)
                }
                Text("It goes through your own ChatGPT account, so ChatGPT knows it's from you. By itself it asks at most once a day, when something is new.", style = Type.small, color = Look.colors.income.soft)
            }
        }
        if (!connected) {
            Text("It uses the ChatGPT plan you already have. Connect that first, then turn this on here.", style = Type.body)
            ChatGptButton(onConnect)
        } else if (!on) BigButton("Turn it on", { look.turn(true) }, Modifier.fillMaxWidth())
        Group {
            OpenRow(if (shown) "Hide it" else "See exactly what ${if (on) "is" else "would be"} sent", "Word for word") { shown = !shown }
            if (shown) Text(remember(data, today) { data.nameless(today).text.trim() }, Modifier.padding(horizontal = 20.dp, vertical = 12.dp), style = Type.small)
            if (on && !look.busy) OpenRow("Check again now", null) { look.look(today) }
            if (on) OpenRow("Turn it off", "Nothing more is sent. What you agreed to stays.") { look.turn(false) }
        }
    }
}
