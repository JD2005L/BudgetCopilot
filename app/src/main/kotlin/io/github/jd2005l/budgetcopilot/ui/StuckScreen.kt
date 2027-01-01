package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

class StuckActions(val onCopy: () -> Unit, val onBackup: () -> Unit, val onUpdate: () -> Unit, val onEmpty: () -> Unit)

/** The saved file is there and doesn't open. Nothing is written until one of these is picked. [copy]: the day of the newest copy that does open. */
@Composable
fun StuckScreen(copy: LocalDate?, today: LocalDate, updateLine: String?, a: StuckActions) {
    var ask by remember { mutableStateOf<Ask?>(null) }
    Sure(ask) { ask = null }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenTitle("BudgetCopilot")
        BlockCard(Look.colors.bill, Modifier.fillMaxWidth(), corner = 32) {
            Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Your data couldn't be opened", style = Type.say, color = Look.colors.bill.on)
                Text("It's still on this phone, and nothing was changed or deleted. Your bank isn't touched by this.", style = Type.body, color = Look.colors.bill.soft)
            }
        }
        if (copy != null) BigButton("Go back to ${if (copy == today) "this morning" else copy.near(today)}", a.onCopy)
        else BigButton("Bring back my backup", a.onBackup)
        if (copy != null) Text("The app keeps a copy of each day. Only what changed since then is missing, and your next download fills in the transactions.", Modifier.padding(horizontal = 6.dp), style = Type.small, color = Look.colors.quiet)
        Group {
            if (copy != null) OpenRow("Bring back my backup", "From Google Drive, or wherever you keep it", a.onBackup)
            OpenRow("Look for an update", updateLine ?: "A newer version may be able to open it", a.onUpdate)
            OpenRow("Start again with nothing", "The old file is kept on this phone") {
                ask = Ask("Start again with nothing?", "You would bring in your transactions and answer the questions again.", "Start again", "Go back", a.onEmpty)
            }
        }
    }
}
