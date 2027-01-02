# Privacy

BudgetCopilot keeps everything on your phone. It has no account and no server of its own. The person who writes it can't see your money, your questions, your settings or that you use it.

One part sends something about your money, and only if you turn it on: you can connect your own ChatGPT and ask it questions. What it gets is listed below, and in the app before you sign in.

## Every internet address the app uses

| Address | When | What it learns |
| --- | --- | --- |
| `github.com`, and `*.githubusercontent.com` where GitHub keeps release files | When you open the app (at most once an hour) and once a day, unless you turn off **Look for updates**. Again when you press **Install**. Once a day at most, while next year's TFSA limit isn't known yet, it also reads the public list of [yearly limits](limits/tfsa.txt), whether or not you have a TFSA. | That some phone asked for the newest version, and its internet address. Nothing about you or your money is sent. |
| `auth.openai.com` | Only if you connect ChatGPT: signing in, keeping the sign-in alive, and signing out | Which ChatGPT account it is, that you use BudgetCopilot, and a random number made for this app on this phone |
| `api.openai.com` | Only if you connect ChatGPT: when you send a question, open an update or ask it to check the answers under **Who can see my data**, and for the double-check if you turn that on | See **What ChatGPT gets** |

| `www.scotiaonline.scotiabank.com`, and the other `scotiabank.com` addresses that page leads to | Only if you turn on **Repeat my download**, which is experimental: when you fetch transactions | What your bank learns whenever you sign in, and that it wasn't in Chrome. See **Repeat my download** |

That is the whole list. Unless you turn on **Repeat my download**, the app never contacts your bank.

## What ChatGPT gets

**When you send a question:** your question and up to 19 messages before it, your balances with the names or nicknames you gave the accounts, and the last four months of transactions with their dates, names and amounts, along with sums the app made from them: your daily amount, how much bank alerts say was spent since the last download, what you usually spend a day and spent in the last two weeks, your safety floor, the pay and bills it expects with the names you gave them, bills you typed in included, and what is set aside for those far ahead, your plans to clear a card, whether more was spent than the daily amount and how it is being made up, your savings goals with how much of each is in savings, and what your TFSA or RESP is worth, how much may still go in and the grant expected. What you called an RESP and the year a child was born are not sent. The names of people in transfer lines are swapped for "Person 1", "Person 2" and so on before anything is sent, in the transactions and in what you wrote, and are put back in the answer on your phone ([`People.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/People.kt)). It goes by the words a bank puts around a name, so it can miss one, and a first name that is also an everyday word, such as Will, stays in a question. Shops, employers and names you typed for bills go as they are. Any run of four or more digits in a name is taken out first, because it could be an account or card number (`facts` in [`Facts.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/Facts.kt)). While made-up numbers are on, only those are sent.

**When the double-check is on:** it is off until you turn it on. Then, by itself at most once a day and only when something is new, or when you ask for it: the date, amount and kind of account of each transaction that could be pay, a bill or spending in the last four months, at most 500, and which of them the app counts as regular, how often and about how much. Every name is swapped for a number first. The only words that can go along are on a fixed list of well-known companies and plain words such as "insurance", "fitness" or "transfer" (`nameless` in [`Nameless.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/Nameless.kt)). Names of people, employers and all other shops, account and card numbers, balances, goals and anything you typed are not sent. Dates and amounts can still say something about a person, and it goes through your own ChatGPT account, so OpenAI knows whose it is. The page in the app shows it word for word. ChatGPT can only point at four kinds of things, the app checks each one against its own figures, and nothing changes until you say yes ([`Second.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/bank/Second.kt)).

**When you open an update, or ask for a check under Who can see my data, in Settings:** the app's public source, without its tests and help pages. For an update, that is everything that changed since your version, and the release notes. It goes in several parts when it is long, and nothing is skipped. Nothing about you or your money (`Reviews` in [`Review.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/ai/Review.kt)).

It goes from your phone straight to OpenAI, with your own ChatGPT plan. The app asks OpenAI not to store the requests (`store: false`). What OpenAI does with them is set by its own terms and by your ChatGPT settings, not by this app. Look at **Data controls** there. The app never sees your ChatGPT password: you type it on OpenAI's page, in Chrome.

The app listens at `127.0.0.1` while that page is open, so that it can hand its answer back. That address exists only inside your phone.

## Repeat my download

This is experimental, and Scotiabank hasn't approved it. It is off until you say yes: the import asks once. Without it, everything about your bank works as described further down.

With it on, Scotiabank's page opens inside this app instead of in Chrome ([`BankPage.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/bank/BankPage.kt)). You sign in there yourself, every time. Then you show the app once how to get each account's file, and after that it taps the same things for you.

**What changes for you:** in Chrome, Android itself keeps this app away from the page, your password included. Inside the app nothing but the app's own code does. It is written so that:

- it puts nothing into the bank's sign-in address or into any page with a password box, and reads nothing from them (`mayTouch` in [`Repeat.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/bank/Repeat.kt), and the first lines of [`repeat.js`](app/src/main/assets/repeat.js)). On the bank's other pages it looks for the first thing to tap, and that is how it notices that you have signed in,
- it notes what you tap only after you press **I'm in**, or when it asks you to show it again, with a # for every number. What you type is not noted, only that a date was filled in and how the page writes one,
- a button that talks about paying, sending, transferring or trading is neither noted nor tapped,
- it opens only the bank's own addresses, and takes the file from the page or asks the bank for it with the sign-in that page has. Nothing goes to anyone else. The bank's page itself can use other companies, as it does in any browser, and Android's web page part can check addresses against Google's list of dangerous sites.

**What is kept:** the taps, with the names of your accounts as the bank's buttons show them, are in the same encrypted file as your transactions and in your backup. What signs you in is removed when the page closes. What lets the bank recognize this phone stays in the app's private storage, as it would in a browser, so that it asks for a code less often. Turning it off deletes both. The results page shows the taps with every word hidden that isn't an everyday one.

## Web pages in your browser

Some buttons open a web page in your browser instead. One of them is Scotiabank's own sign-in page, `www.scotiaonline.scotiabank.com`. It opens in Chrome with a small bar from this app underneath. You and Chrome are the ones talking to the bank: the app can't see the page, what you type or your password. When you tap the bar, Chrome also tells the app the address of the page you are on. The app doesn't read it (`BarReceiver` in [`Visit.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/bank/Visit.kt)). Another is the Canada Revenue Agency's page on `www.canada.ca`, where you can sign in to look up your TFSA room. The app opens it when you press **Open my CRA account** and gets nothing back from it.

The app refuses every other address when it looks for updates (`allowed` in [`GitHub.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/update/GitHub.kt)), and a build fails if a new address turns up inside it ([`tools/check-apk.sh`](tools/check-apk.sh), [`tools/addresses.txt`](tools/addresses.txt)).

## Every permission

| Permission | What for |
| --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Looking for updates, downloading one you chose, and ChatGPT if you connect it |
| `POST_NOTIFICATIONS` | Reminders and other notifications, if you allow them. None of them shows an amount, a shop or a name. |
| `USE_BIOMETRIC` | The fingerprint lock. Your phone does the checking and tells the app only yes or no. |
| `REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION` | Installing an update of this app after you press **Install**. The second one stops Android asking the same question twice. Nothing is ever installed without that press. |
| `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` | Added by Android's scheduler, which runs the daily look for updates and the check for a reminder, once a day at the hour you chose. The reminder is worked out on your phone, without the internet, and never shows an amount or a name (`Nudges.kt`). |
| Notification access, only if you turn it on in your phone's settings | Reading purchase alerts from the Scotiabank app. Android has one switch for all notifications, so the first thing the code does is drop everything from any other app, unread (`BankAlerts` in [`Alerts.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/bank/Alerts.kt)). An alert with no amount in it, such as a sign-in code, is kept only as its shape, with every number and name hidden. |
| `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Added by Android's libraries. It keeps other apps from sending messages to this one. |

**The list of recent apps** shows no picture of this app once you have left it. While you are switching away, Android still shows the live screen for a moment.

**The widget**, if you put it on your home screen, shows your daily number to anyone who can see that screen, and your home screen app gets it in order to draw it. With the fingerprint lock on, it shows no number unless you turn on **Show it while the app is locked**. When something is waiting, such as a card payment, payday or time for newer transactions, it says so, with no amount or name. Reminders about those three can also be read on a locked screen.

**Your bank's page** is opened in Chrome and only by you, unless **Repeat my download** is on. The app can't see it, tap on it or remember what you did there: it has no permission for that and doesn't ask for one. All it knows is which accounts you have and from which day their transactions are missing, and that is what the bar under the page says.

The app can also tell whether two other apps are on your phone, and no others: Chrome, and the Scotiabank app.

## What is kept on the phone

Your settings and how far you got in a guide, in the app's private storage.

Your balances, transactions, the names you gave your accounts, what you said about your pay and bills, employer names and bills you typed, which day a card is due, your goals and the account each is in, where you said a transfer went, what the double-check found and what you answered, what is known about your TFSA (its worth and room as you typed them, what went in and out, and which transactions that was found in), the same for an RESP with the year the child was born and what was put in and granted before, what the last download changed, the taps you showed it at the bank if you turned that on, which reminders you were given and which you said are done, when you last looked at your week, bank alerts, what you said about them and the notes for the results page are in one encrypted file. Its key is made inside your phone and can't leave it. If a downloaded file has an account's number in it, only the last four digits are kept there, to tell two accounts apart. So that one bad save can't lose everything, a copy from before the first change of each of the last seven days with changes is kept next to it, encrypted with the same key, and a file that can't be opened is set aside instead of written over. **Remove everything from my bank** in the app takes all of it out of the app, goals included, and deletes the copies. What was removed stays on the phone, still encrypted, for 30 days in case it was a mistake, unless you press **Delete it for good**. The files you downloaded from the bank stay in your phone's Downloads folder until you delete them; the app only reads them.

Your ChatGPT sign-in and your chat are in two more files, encrypted the same way. Your ChatGPT password isn't in them. **Sign out** and **Clear my chat**, in Settings under ChatGPT, empty them.

**The results page** describes how your bank's files and alerts are laid out, so that reading them can be fixed. Names, shops, amounts and account numbers are hidden before it is made. What you type in your own words is shown as you wrote it. You see all of it first, and it goes nowhere unless you press **Share it** and pick where.

**The backup** is off until you turn it on. The app asks about it until you do, or until you say you don't want one. It is one file, in a place you pick in Android's own file picker, such as your Google Drive. The app adds no internet address for it and never signs in to Drive: it hands the file to the app you picked, which sends it on, and it can reach only that one file. Before it leaves the app, the file is encrypted with AES-256 and a key made from your recovery code ([`BackupFile.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/backup/BackupFile.kt)). Whoever keeps the file can see that it exists, its size and when it changed. While it is on, the app looks at it once a day and saves it again after each change. Each time it reads the file back to see that it opens, and a save that was cut off is done over. On days when nothing changed it opens the file again, and Settings says when that last went well. It holds everything needed to put the app back as it was: your transactions, bills, goals, bank alerts, every answer and setting, your chat, and ChatGPT's last answers about privacy. It also holds the same for up to six earlier days, thinned out as they grow older, so that an earlier day can be brought back. What you remove from the app can stay in those for about a month. Your ChatGPT sign-in is left out on purpose, so that the file never opens your ChatGPT account, and you sign in again after bringing a backup back. The code is made on your phone from 120 random bits and is kept there in one more encrypted file. It goes elsewhere only when you save, print or copy it. If you save the code in Google's password manager and the file in Drive, both are in your Google account, so that account's own protection is what keeps them apart from others. **Turn it off and delete the file**, in Settings under Backup, asks that place to delete it.

Android's own backup is switched off for the app, so nothing is copied by that. Uninstalling removes everything from the phone; a backup you turned on stays where you put it.

**The technical notes**, in Settings under Your data, are a list of what went wrong in the app and when: fixed words, counts, and where in the program it stopped. They hold no amounts, names or shops, and not what an error said about itself, since that could quote something ([`Notes.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/Notes.kt)). The newest 300 lines are kept, unencrypted, in the app's private storage. You see all of it, and it goes nowhere unless you press **Share it** and pick where.

**A copy to read**, in Settings under Your data, is a page or a spreadsheet list that you save where you choose. It is not encrypted, and the app says so before you save it ([`Export.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/bank/Export.kt)).

**Delete everything**, in the same place, deletes the backup file, signs you out of ChatGPT here and at OpenAI, and then has Android empty the whole app. It says what it could not delete. Files you downloaded or saved yourself, and a recovery code you saved elsewhere, stay where you put them.

There is no advertising or tracking, and nothing is reported when the app stops. The app keeps no record of amounts, shops or questions in the phone's log.

## The limit of this promise

Reading the source shows what the code does. It doesn't by itself prove what a download contains. [How to check this app yourself](CHECK-IT-YOURSELF.md) covers how the two are tied together, and what still rests on trust.
