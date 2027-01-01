package io.github.jd2005l.budgetcopilot.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.bank.Money
import io.github.jd2005l.budgetcopilot.bank.before
import io.github.jd2005l.budgetcopilot.bank.figures
import io.github.jd2005l.budgetcopilot.bank.payers
import io.github.jd2005l.budgetcopilot.bank.say
import io.github.jd2005l.budgetcopilot.money.Pay
import io.github.jd2005l.budgetcopilot.money.Rhythm
import io.github.jd2005l.budgetcopilot.money.asDollars
import io.github.jd2005l.budgetcopilot.money.asExact
import io.github.jd2005l.budgetcopilot.money.missed
import io.github.jd2005l.budgetcopilot.ui.Icons
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.Pick
import io.github.jd2005l.budgetcopilot.ui.Type
import io.github.jd2005l.budgetcopilot.ui.WordField
import io.github.jd2005l.budgetcopilot.ui.about
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

const val NEW_PAY = "newpay"
const val LATE_PAY = "latepay"

private val day = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)

/** Someone new pays in, [of] this payee or the first one nobody has said anything about: what it is, what to call it, and which pay it takes the place of. Every answer is saved as it's given. */
fun payGuide(money: Money, of: String? = null): Guide? {
    val today = LocalDate.now()
    val p = money.data.payers(today).let { l -> l.find { it.key == of } ?: l.firstOrNull() } ?: return null
    val said = { money.data.plan.said[p.key] }
    val id = Integer.toHexString(p.key.hashCode())
    val older = money.data.before(p, today).filter { money.data.plan.said[it.key]?.ended == null }
    var pay by mutableStateOf<Pay?>(said()?.pay ?: p.pay)
    var name by mutableStateOf(said()?.name ?: p.name)
    var rhythm by mutableStateOf(said()?.rhythm ?: p.rhythm ?: Rhythm.TWO_WEEKS)
    val last = p.run.last()
    /** Already said to be pay, so it is not news. What it takes the place of is still a question. */
    val known = said()?.sure != null
    /** For each older pay: true when it still comes as well. Two that have paid side by side most likely both do. */
    val still = mutableStateMapOf<String, Boolean>()
    fun guess() = older.forEach { r ->
        if (r.key !in still) if (r.missed()) still[r.key] = false else if (r.seen.count { it.date > p.run.first().date } > 1) still[r.key] = true
    }
    guess()
    /** From here on it counts, from the day it started. */
    fun settle() = money.change { d ->
        d.say(p.key) { it.copy(off = false, ended = null, asked = today.toEpochDay(), since = p.run.first().date.toEpochDay()) }
    }
    return Guide(
        NEW_PAY,
        "telling the app about new pay",
        listOfNotNull(
            Step(
                "what-$id",
                Block.IN,
                { if (p.back) "${p.name} is paying you again. What is it?" else if (known) "${said()?.name ?: p.name} started paying you on ${p.run.first().date.format(day)}. What is it?" else "Money came in from someone new. What is it?" },
                { (if (known) "Next, say if it takes the place of other pay. " else "") + "${p.name}, ${last.amount.asExact()} on ${last.date.format(day)}." + if (p.run.size > 1) " That's ${p.run.size} deposits since ${p.run.first().date.format(day)}." else "" },
                { Pick(Pay.entries + null, pay, { it?.label ?: "It won't keep coming" }, { if (it == null) "Your number won't count on it" else null }) { pay = it } },
                { "Next" },
                act = {
                    val now = pay
                    if (now == null) {
                        money.change { d -> d.say(p.key) { it.copy(off = true, asked = today.toEpochDay()) } }
                        Done.Finish
                    } else {
                        if (now == Pay.EI && said()?.name == null) name = "EI"
                        money.change { d -> d.say(p.key) { it.copy(pay = now) } }
                        Done.Next
                    }
                },
                wordsFirst = true,
                help = Help("Knowing what pays you, and what stopped, keeps your number right.", "Not sure? Choose Something else that keeps coming if you expect more of it. You can change it later under Bills."),
            ),
            Step(
                "name-$id",
                Block.IN,
                { "What do you want to call it?" },
                { "The bank writes \"${last.name}\". Type the employer's name, or leave it. It goes for every line like it." },
                { WordField("Name", name, p.name) { name = it } },
                { "Next" },
                act = {
                    money.change { d -> d.say(p.key) { it.copy(name = name.trim().ifEmpty { null }) } }
                    Done.Next
                },
                wordsFirst = true,
                help = Help("It's shown on your Bills tab, and stays on this phone unless you ask ChatGPT about your money.", "Any name is fine."),
            ),
            Step(
                "often-$id",
                Block.IN,
                { "How often does it come?" },
                { if (p.rhythm == null) "It hasn't come often enough to tell. Your best guess is fine." else "This is what it looks like so far." },
                { Pick(Rhythm.entries, rhythm, { it.label }) { rhythm = it } },
                { "Next" },
                act = {
                    money.change { d -> d.say(p.key) { it.copy(rhythm = rhythm) } }
                    if (older.isEmpty()) settle()
                    Done.Next
                },
                wordsFirst = true,
                help = Help("This decides which day your money has to last until.", "Pick the closest one. You can change it later under Bills."),
            ),
            if (older.isEmpty()) null else Step(
                "older-$id",
                Block.BILL,
                { if (older.size == 1) "Has your pay from ${older[0].name} ended?" else "Which of these have ended?" },
                { "Your number counts only on pay that still comes. With more than one job, it counts each of them." },
                {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        older.forEach { r ->
                            Text(r.name, Modifier.padding(top = 6.dp), style = Type.name)
                            Text("${r.about()}, last on ${r.seen.last().date.format(day)}", style = Type.small, color = Look.colors.bill.soft)
                            Pick(listOf(false, true), still[r.key], { if (it) "I get both" else "It has ended" }, { if (it) "${name.ifBlank { p.name }} comes on top of it" else "${name.ifBlank { p.name }} took its place, or it just stopped" }) { still[r.key] = it }
                        }
                    }
                },
                { "Next" },
                act = {
                    val open = older.find { it.key !in still }
                    if (open != null) Done.Problem("Say for ${open.name} whether it has ended.")
                    else {
                        money.change { d -> older.fold(d) { n, r -> n.say(r.key) { it.copy(ended = if (still[r.key] == true) null else it.ended ?: r.seen.last().date.toEpochDay()) } } }
                        settle()
                        Done.Next
                    }
                },
                wordsFirst = true,
                help = Help("Pay that has ended would make your number too high.", "Expecting one last pay? Say it has ended anyway. If it comes, it simply adds to what you have."),
            ),
            Step(
                "done-$id",
                Block.MAIN,
                { "That's sorted." },
                { money.data.figures(today).outlook?.let { "Your number is ${it.perDay.asDollars()} a day now. It follows the real amounts as they come in." } ?: "Your number follows the real amounts as they come in." },
                { BigIcon(Icons.check, Look.colors.main) },
                { "Done" },
                help = Help("Your number and your goals now go by this pay.", "Something changed? Open it under Bills."),
            ),
        ),
    )
}
