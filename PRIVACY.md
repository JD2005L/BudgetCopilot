# Privacy

BudgetCopilot keeps everything on your phone. There is no account, no server and no company in the middle. The person who writes it can't see your money, your settings or that you use it.

## Every internet address the app uses

| Address | When | What it learns |
| --- | --- | --- |
| `github.com`, and `*.githubusercontent.com` where GitHub keeps release files | When you open the app (at most once an hour) and once a day, unless you turn off **Look for updates**. Again when you press **Install**. | That some phone asked for the newest version, and its internet address. Nothing about you or your money is sent. |

That is the whole list. The app never contacts your bank. Buttons that open a web page do it in your own browser.

The app refuses every other address when it looks for updates (`allowed` in [`GitHub.kt`](app/src/main/kotlin/io/github/jd2005l/budgetcopilot/update/GitHub.kt)), and a build fails if a new address turns up inside it ([`tools/check-apk.sh`](tools/check-apk.sh), [`tools/addresses.txt`](tools/addresses.txt)). Later versions will add Google, for an encrypted backup in your own Drive, and OpenAI, for questions you choose to ask. Each will be listed here first.

## Every permission

| Permission | What for |
| --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Looking for updates and downloading one you chose |
| `POST_NOTIFICATIONS` | Quiet notifications, if you allow them |
| `USE_BIOMETRIC` | The fingerprint lock. Your phone does the checking and tells the app only yes or no. |
| `REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION` | Installing an update of this app after you press **Install**. The second one stops Android asking the same question twice. Nothing is ever installed without that press. |
| `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` | Added by Android's scheduler, which runs the daily look for updates |
| `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Added by Android's libraries. It keeps other apps from sending messages to this one. |

## What is kept on the phone

Your settings and how far you got in a guide, in the app's private storage. This version holds no real money information. Android's own backup is switched off for the app, so none of it is copied to Google. Uninstalling removes it all.

There is no advertising, tracking or crash reporting. The app keeps no record of amounts, shops or questions in the phone's log.

## The limit of this promise

Reading the source shows what the code does. It doesn't by itself prove what a download contains. [How to check this app yourself](CHECK-IT-YOURSELF.md) covers how the two are tied together, and what still rests on trust.
