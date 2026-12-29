# BudgetCopilot

A simple, guided budgeting app for Android. It shows one number: what is safe to spend each day until payday, with bills, savings and the credit card already taken off.

- **Low effort.** One idea per screen, one button to press, and every longer task is a guide that keeps your place.
- **Private.** Everything stays on your phone. There is no server, no account and no tracking. See [PRIVACY.md](PRIVACY.md).
- **Checkable.** Every line is here, every release is built from it in public, and you approve each update. See [How to check this app yourself](CHECK-IT-YOURSELF.md).

**Not ready to install yet.** Google Play Protect stopped version 0.1.0 as an app it doesn't know and called it possibly harmful. Please don't install past that warning. How the app will be handed out is being settled first. It needs Android 13 or newer.

## Where it is now

This is an early version. It has the look, the guides, the lock, updates and a practice mode with made-up numbers. It can't read real transactions yet. That comes next, from files you download from your own bank. It will never ask for your bank password.

## For developers

```
./gradlew test :app:lintRelease :app:assembleRelease   # JDK 21 and the Android SDK
tools/check-apk.sh app/build/outputs/apk/release/app-release.apk
```

| Where | What |
| --- | --- |
| `money/` | The arithmetic, in plain Kotlin with no Android or network code |
| `app/.../guide/` | The guide pattern and each guide |
| `app/.../update/` | Looking for, checking and installing updates |
| `app/.../ui/` | The look ("Bold blocks") and the screens |

To release: raise both numbers in `version.properties`, say what changed in `releases/VERSION.txt` (plain words, one sentence per line, shown in the app), merge, then push the tag `vVERSION`. The [release workflow](.github/workflows/release.yml) does the rest.

[MIT licence](LICENSE). The typeface is [Outfit](licenses/Outfit-OFL.txt).
