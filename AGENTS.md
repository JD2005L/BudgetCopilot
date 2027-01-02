# Working on BudgetCopilot

- This repository is public and its readers include people deciding whether to trust the app. Write for them.
- Describe the design as simple, guided and low-effort. Never describe the people who use it. No names, health, family or other personal detail in code, comments, commits, issues, release notes or AI instructions.
- Only made-up data. No real transaction, account number, shop, amount or bank alert, not even in a test. Files from a real bank never enter the repository.
- The app never handles a bank password. By itself it never contacts a bank: the bank's page is in Chrome, out of the app's reach. The one exception is the experimental "Repeat my download" (`bank/BankPage.kt`), off until someone says yes in the import. There, too, nothing of the app goes into a sign-in page, nothing typed is noted, nobody is signed in by the app, and nothing that could move money is tapped. Say plainly that the bank hasn't approved it.
- Any task longer than a tap uses the guide pattern (`guide/Guide.kt`): one sentence, one picture, one main button, a place that is kept. Never "go there, do this, come back": the guide opens the right screen and notices by itself when the step is done. Where Android gives no way to notice, coming back counts as done, and the step says so.
- Wording: short sentences, everyday words, no blame. Estimates say "about". An error says what happened, that nothing is lost, and the one thing to do next.
- Money is `Cents`, never a floating-point number, and is never rounded up. The arithmetic lives in `money/` with tests.
- A new year's TFSA limit reaches `limits/tfsa.txt` by itself: `.github/workflows/tfsa-limits.yml` copies it from the CRA's own table, and the app reads it from there. When that workflow fails, look at the CRA's page and correct `tools/tfsa-limits.py`. A release may move the years in that file into `Tfsa.kt`. Never guess a limit.
- A new internet address or permission goes into `PRIVACY.md` and the lists in `tools/` in the same change, and onto the "Who can see my data" screen.
- A new feature also goes over what is already in the app: after an update, old transactions and settings get the same treatment as new ones. Nothing saved is lost or reset, and every new saved field has a default.
- An update that skips versions shows everything new since the installed one (`Release.since`).
- A choice is offered where it matters, in the guide or on Home, and not only in Settings. A no is remembered, and the way to change it stays close by.
- Check changes to a screen in light, dark and large text.
