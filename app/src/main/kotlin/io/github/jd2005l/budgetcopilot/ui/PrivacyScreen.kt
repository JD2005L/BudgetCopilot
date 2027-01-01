package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.jd2005l.budgetcopilot.BuildConfig
import io.github.jd2005l.budgetcopilot.ai.Reviews
import io.github.jd2005l.budgetcopilot.guide.PrivacyReport

/** Someone's own ChatGPT on what the version they have does with their information. */
@Composable
fun PrivacyScreen(r: Reviews, connected: Boolean, onConnect: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            if (r.done) "This is about version ${BuildConfig.VERSION_NAME}. ChatGPT can be wrong, so treat it as advice."
            else "Your own ChatGPT reads all the source of this app and tells you what leaves your phone, who gets it, and what is taken out first. None of your data is sent for this.",
            style = Type.body,
        )
        if (r.version != null) BlockCard(Look.colors.income, Modifier.fillMaxWidth()) { PrivacyReport(r, Look.colors.income.on) { r.installed(again = true) } }
        if (!connected) ChatGptButton(onConnect)
        else if (r.version == null) {
            BigButton("Make the report", { r.installed() }, Modifier.fillMaxWidth())
            Text("It takes a few minutes and uses more of your ChatGPT plan than a question does.", style = Type.small, color = Look.colors.quiet)
        } else if (r.done) Group { OpenRow("Make it again", "Reads everything once more") { r.installed(again = true) } }
    }
}
