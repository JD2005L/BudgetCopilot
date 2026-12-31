package io.github.jd2005l.budgetcopilot.guide

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import io.github.jd2005l.budgetcopilot.ui.Group
import io.github.jd2005l.budgetcopilot.ui.Icons
import io.github.jd2005l.budgetcopilot.ui.Look
import io.github.jd2005l.budgetcopilot.ui.Pick
import io.github.jd2005l.budgetcopilot.ui.SwitchRow
import io.github.jd2005l.budgetcopilot.ui.WordField
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

const val NEW_PAY = "newpay"
const val LATE_PAY = "latepay"

private val day = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)

/** Someone new pays in: what it is, what to call it, and which pay it takes the place of. Every answer is saved as it's given. */
fun payGuide(money: Money): Guide? {
    val today = LocalDate.now()
    val p = money.data.payers(today).firstOrNull() ?: return null
    val said = { money.data.plan.said[p.key] }
    val id = Integer.toHexString(p.key.hashCode())
    val older = money.data.before(p, today)
    var pay by mutableStateOf<Pay?>(said()?.pay ?: p.pay)
    var name by mutableStateOf(said()?.name ?: p.name)
    var rhythm by mutableStateOf(said()?.rhythm ?: p.rhythm ?: Rhythm.TWO_WEEKS)
    var guessed = said()?.rhythm != null
    val last = p.run.last()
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
                { if (p.back) "${p.name} is paying you again. What is it?" else "Money came in from someone new. What is it?" },
                { "${p.name}, ${last.amount.asExact()} on ${last.date.format(day)}." + if (p.run.size > 1) " That's ${p.run.size} deposits since ${p.run.first().date.format(day)}." else "" },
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
                { "The bank calls it ${p.name}. Type the employer's name, or leave it." },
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
                    money.change { d ->
                        val next = d.say(p.key) { it.copy(rhythm = rhythm) }
                        // What is overdue has most likely ended. The next step shows it, to say otherwise.
                        if (guessed) next else older.filter { it.missed() }.fold(next) { n, r -> n.say(r.key) { it.copy(ended = it.ended ?: r.seen.last().date.toEpochDay()) } }
                    }
                    guessed = true
                    if (older.isEmpty()) settle()
                    Done.Next
                },
                wordsFirst = true,
                help = Help("This decides which day your money has to last until.", "Pick the closest one. You can change it later under Bills."),
            ),
            if (older.isEmpty()) null else Step(
                "older-$id",
                Block.BILL,
                { if (older.size == 1) "Do you still get this one too?" else "Which of these do you still get?" },
                { "Turn off what has ended or was replaced, so your number stops counting on it. Leave on what comes as well." },
                {
                    Group {
                        older.forEach { r ->
                            val on = money.data.plan.said[r.key]?.ended == null
                            SwitchRow(r.name, (if (on) "Still coming." else "Ended.") + " Last on ${r.seen.last().date.format(day)}.", on) { still ->
                                money.change { d -> d.say(r.key) { it.copy(ended = if (still) null else r.seen.last().date.toEpochDay()) } }
                            }
                        }
                    }
                },
                { "Next" },
                act = {
                    settle()
                    Done.Next
                },
                wordsFirst = true,
                help = Help("Pay that has ended would make your number too high.", "Expecting one last pay? Turn it off anyway. If it comes, it simply adds to what you have."),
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
