# BudgetCopilot

A simple, guided budgeting app for Android. It shows one number: what is safe to spend each day until payday, with bills, savings and the credit card already taken off.

- **Low effort.** One idea per screen, one button to press, and every longer task is a guide that keeps your place.
- **Private.** Everything stays on your phone unless you turn on one of two things: your own ChatGPT, or an encrypted backup in a place you pick. There is no server, no account and no tracking. See [PRIVACY.md](PRIVACY.md).
- **Checkable.** Every line is here, every release is built from it in public, and you approve each update. See [How to check this app yourself](CHECK-IT-YOURSELF.md).

**[Install it, one step at a time](https://jd2005l.github.io/BudgetCopilot/).** It needs Android 13 or newer. It isn't in the Play Store, so Google Play Protect will warn that it doesn't know this app. The guide shows that screen and explains it.

## Where it is now

This is an early version. It guides you through downloading the transactions of each of your Scotiabank accounts and works out your number from them. An account with nothing to download is linked by typing its balance. Regular pay and bills are found by themselves and estimated, and the real amount takes the place of the estimate when it comes in ([`Regulars.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/Regulars.kt), [`Outlook.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/Outlook.kt)). Who they are goes by the payee on the bank's own line. What is found gets a first name to confirm, correct or turn down, a name goes for every line of that payee, and an employer or a bill can also be added by picking one of its transactions. Bills that come every few months or once a year are saved up for a bit each payday, and a bill the transactions can't show, such as rent by e-transfer, can be typed in ([`Planned.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/Planned.kt)). Pay from someone new, or pay that stays away, is asked about, so that it joins or takes the place of the pay before it ([`Payers.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/Payers.kt)). It has only been tried with made-up files so far, so compare it with your bank at first. It can also read purchase alerts from the Scotiabank app if you allow that: they come off the number until a download shows the same purchase ([`Taps.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/Taps.kt)). What you usually spend besides bills is counted for the days ahead and for the days since the last download, and a late bill stays set aside until it shows up or you say what happened. You can connect your own ChatGPT plan to ask about your money, to have it check from this source who can see your data, before each update or whenever you ask ([`Review.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/ai/Review.kt)), and, if you turn that on, to double-check what the app made of your transactions with a number in place of each personal name ([`Nameless.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/Nameless.kt)). You can save a little each payday, for a birthday that comes back every year or for something years away, say which account each goal is kept in so that it follows what is really there and adds more after a missed transfer ([`Keeping.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/bank/Keeping.kt)), keep track of a TFSA and how much may still go in ([`Tfsa.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/Tfsa.kt)) from the transactions you bring in and [the CRA's yearly limits](limits/tfsa.txt), keep track of an RESP and the grant that can still come ([`Resp.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/Resp.kt)), and try a price before you buy: a calendar shows every day ahead with its pay and bills, and what would be left ([`Ahead.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/Ahead.kt)). A safety floor that the number treats as zero grows a little each payday ([`Floor.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/bank/Floor.kt)). Every credit card is meant to be paid in full each month: what is owed comes off the number, and a card with more on it than that gets a plan to clear it ([`Cards.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/bank/Cards.kt)). After a day that went over, you pick a gradual or a faster way back ([`CatchUp.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/CatchUp.kt)), and when there is plenty in your accounts it suggests where some of it could go. After the first time, one tap opens your bank, and a bar under its page says what to fetch and from which day ([`Visit.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/bank/Visit.kt)). Signing in and every tap there stay yours. The number can sit on your home screen and says when something is due, a few reminders look and sound different from the rest and stay until they are done ([`Nudges.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/Nudges.kt)), a two-minute look at your week waits every Sunday, each month can be looked back at with what it went to ([`Months.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/Months.kt)), and small things that renew by themselves are in one list. An encrypted backup in a place you choose, such as your own Google Drive, brings everything back on a new phone, chat and settings included. It will never ask for your bank password.

## For developers

```
./gradlew test :app:lintRelease :app:assembleRelease   # JDK 21 and the Android SDK
tools/check-apk.sh app/build/outputs/apk/release/app-release.apk
```

`-PpracticeBank=http://localhost:PORT/` and `-PpracticeAi=http://localhost:PORT` point a test build at a pretend bank and a pretend OpenAI. `check-apk.sh` refuses such a build.

| Where | What |
| --- | --- |
| `money/` | The arithmetic and the bank file reader, in plain Kotlin with no Android or network code |
| `app/.../bank/` | The visit to the bank's site, the files it gives, alerts, and the encrypted store |
| `app/.../ai/` | Signing in to someone's own ChatGPT, the chat, the double-check, and the privacy check |
| `app/.../guide/` | The guide pattern and each guide |
| `app/.../update/` | Looking for, checking and installing updates |
| `app/.../ui/` | The look ("Bold blocks") and the screens |

To release: raise both numbers in `version.properties`, say what changed in `releases/VERSION.txt` (plain words, one sentence per line, shown in the app), merge, then push the tag `vVERSION`. The [release workflow](.github/workflows/release.yml) does the rest.

[MIT licence](LICENSE). The typeface is [Outfit](licenses/Outfit-OFL.txt).
