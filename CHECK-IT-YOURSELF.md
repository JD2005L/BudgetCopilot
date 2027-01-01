# How to check this app yourself

You don't have to be a programmer. An AI you already use can read this repository for you.

## Ask your AI

Copy this into ChatGPT, Claude or any AI that can open web pages:

> Please read the source of the Android app BudgetCopilot at https://github.com/JD2005L/BudgetCopilot. Tell me in plain words: what information it keeps and where, every internet address it contacts and what it sends there, every permission it asks for and why, and whether anything in the code disagrees with its PRIVACY.md. If you can't open something, say so instead of guessing.

For an update, the app writes the question for you: connect your ChatGPT on the Ask tab and it reads all the source that changed and reports on your privacy before each update, or on the whole app under **Settings, Privacy report from ChatGPT**, or press **Ask another AI app about this update** on the update screen. It names your version and the new one, and links to exactly what changed between them.

An AI's answer is advice. It can miss things.

## Check that a download came from this source

Every release is built by GitHub from a public tag, never uploaded by hand. Two checks show it, for anyone comfortable with a command line.

**GitHub's own record.** This confirms which workflow and commit made the file:

```
gh attestation verify BudgetCopilot.apk --repo JD2005L/BudgetCopilot
```

**Build it again.** With JDK 21 and the Android SDK, check out the release's tag and build it, then compare the contents with the published file:

```
./gradlew :app:assembleRelease --no-build-cache
tools/compare-apks.py BudgetCopilot.apk app/build/outputs/apk/release/app-release.apk
```

Only the signature differs, because only the release workflow has the signing key.

## What still rests on trust

- Whoever holds the signing key can sign an update. That is why the app never installs one by itself, shows what changed, and links to the source of every change.
- The app accepts an update only if it is newer, matches its announced size and checksum, and is signed with the same key as the version you have ([`Release.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/update/Release.kt)).
- New yearly TFSA limits come from [`limits/tfsa.txt`](limits/tfsa.txt) without an update. The app takes only years after the ones it was built with, one after the other, each a multiple of $500 between $5,000 and $15,000 ([`TfsaLimits.kt`](money/src/main/kotlin/io/github/jd2005l/budgetcopilot/money/TfsaLimits.kt)). The worst a wrong one could do is show the wrong room.
- GitHub, Android and the libraries listed in [`app/build.gradle.kts`](app/build.gradle.kts) are trusted as they are.
