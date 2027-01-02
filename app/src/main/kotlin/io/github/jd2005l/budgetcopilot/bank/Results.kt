package io.github.jd2005l.budgetcopilot.bank

import android.os.Build
import io.github.jd2005l.budgetcopilot.BuildConfig
import io.github.jd2005l.budgetcopilot.money.hide
import io.github.jd2005l.budgetcopilot.money.readAlert
import java.time.LocalDate

/** The questions the guide asks, with the choices. An empty list is a question answered in words. */
enum class Question(val ask: String, val choices: List<String>, val many: Boolean = false) {
    PASSWORD("How did your password get in?", listOf("It was filled in for me", "I typed it", "It opened the Scotiabank app instead")),
    CODE("Did the bank send you a code?", listOf("No", "Yes", "Yes, and it offered to remember this phone")),
    FOUND("Where was Download?", listOf("Right there on the page", "Only after ticking Desktop site", "I never found it")),
    KINDS("Which kinds of file did it list?", listOf("CSV", "Quicken (QFX)", "Money (OFX)", "QuickBooks (QBO)", "Excel", "PDF"), many = true),
    WORDS("What was the button called, and which dates could you pick?", emptyList()),
    ALERTS("Which alerts does the Scotiabank app offer for purchases, and what is the lowest amount?", emptyList()),
}

/**
 * What the app learned about the bank, in a form that can be shown to someone else. Files and alerts
 * have every name, shop and number hidden before they get here. Nothing sends this: it is only shared by hand.
 */
fun results(data: MoneyData): String = buildList {
    add("BudgetCopilot ${BuildConfig.VERSION_NAME} bank check, Android ${Build.VERSION.RELEASE}")
    add("\nSteps")
    data.accounts.filter { !it.skip }.let { if (data.plan.ready) laterSteps(it, data.quicken, LocalDate.now()) else visitSteps(it) }.forEach { add("${it.key}: ${data.check.steps[it.key] ?: "not reached"}") }
    add("\nAnswers")
    Question.entries.forEach { add("${it.name}: ${data.check.answers[it.name] ?: "not answered"}") }
    data.check.files.forEachIndexed { i, f -> add("\nFile ${i + 1}\n$f") }
    if (data.routes.isNotEmpty() || data.check.repeated.isNotEmpty()) {
        add("\nRepeating a download (experimental)")
        data.routes.forEach { r -> add(data.account(r.account)?.kind?.label ?: "An account that is gone"); r.taps.forEachIndexed { i, t -> add("${i + 1}. ${t.shared()}") } }
        addAll(data.check.repeated)
    }
    add("\nAlerts read: ${data.alerts.size}")
    data.alerts.take(12).forEach { a ->
        val facts = readAlert(a.text.ifBlank { a.title })
        add("Title: ${hide(a.title)}\nText: ${hide(a.text)}\nAmount ${if (facts.amount != null) "found" else "not found"}, shop ${if (facts.where != null) "found" else "not found"}")
    }
}.joinToString("\n")
