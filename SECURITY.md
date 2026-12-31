# Saat Köprüsü security report

*Türkçe: [GUVENLIK.md](GUVENLIK.md)*

It is reasonable to question the security of an app that reads notifications and is installed from outside the store. This report explains the tests, the issues found and what **cannot be guaranteed**. You can repeat every test and verify the results yourself.

> **Important:** The tests were run by the developer of the app. No independent security firm has reviewed it.

## Summary

- **The app cannot go online.** It has no internet permission, and Android refused a connection attempt made during testing. It cannot send your notifications to a server.
- **Only what you choose goes to the watch:** WhatsApp, SMS and calls. You can also add the browser notifications of one site by entering its address; this is off by default. If you turn on **Directions**, which is also off by default, active Google Maps navigation is sent too. Everything else is skipped without looking at its content.
- **Your calendar is read only if you turn it on.** The **Calendar appointments** option added in version 1.9 is off by default and asks for permission to read the calendar when you turn it on. The name, time and place of appointments go to the watch; descriptions and your account e-mail address do not. The app cannot change your calendar.
- **Verification codes do not go to the watch.** For an SMS with a code, the watch only says that it contains one. This filter looks for words, so an unusual message may get through. Add your bank to **Blocked SMS senders** and its messages are never sent.
- **The code is open.** GitHub's own computers build the code from scratch and compare the contents with the published file.

## Tests

Results are for version 1.9, 31 December 2026.

| Test | Result | How to repeat |
|---|---|---|
| **Going online.** A connection to a server was attempted using the app's identity; another program on the same phone could connect | Android refused: `Operation not permitted` | The permission check below |
| **Permissions.** Every permission and every part of the package open to other apps | No internet, location, contacts, SMS reading, call log, camera or microphone. Permission to read the calendar is declared and asked for only if you turn that option on. 6 parts are open: one is the app's icon, and only Android itself can reach the other five | `python araclar/denetle.py app.apk` |
| **Attacking it on a phone.** Acting as an unauthorized app, the test tried to open internal screens, send commands to the watch, use the weather add-on and crash the app with bad data | All 26 checks passed | `python araclar/telefon_testi.py` |
| **Known vulnerabilities in libraries.** 186 components against Google's OSV database | None left | [Automatic checks](https://github.com/brkyyrr/saat-koprusu/actions/workflows/guvenlik.yml) |
| **Leaked passwords and keys.** Gitleaks over the whole history | None in the code added by this project. The 39 warnings inherited from Gadgetbridge were reviewed by type: setting names and public protocol constants | Automatic checks |
| **Code scan.** Semgrep, 130 rules, on the parts that talk to the watch and the parts written for this project | 9 warnings: 6 fixed below, 3 harmless | `semgrep scan --config p/java --config p/kotlin` |
| **Does the published file come from this code?** GitHub builds the code from scratch and compares every file except the signature | All identical | `python araclar/karsilastir.py` |
| **Unit tests.** Code hiding, notification filtering, site matching, directions, medicine reminders, energy score, weekly summary, weather, the watch apps and the watch protocol | 325 tests, no failures (3 skipped) | Automatic checks |

The automatic checks run on every change and every Monday. The file comparison runs on every new release and every Monday.

If you run Semgrep yourself, you will still see the watch face file warning: the tool does not recognise the check added before reading.

## Issues found and fixed

All are closed in version 1.5. If you use 1.4 or older, please update.

| Problem | What could happen | Fix |
|---|---|---|
| Four internal command entry points were open to other apps while the app was running | A malicious app on the phone could trigger needless reconnects. The connect and disconnect commands were also behind a setting that is off. Messages could not be read | Only the app itself can use them |
| Weather data was accepted from any app | Fake weather could be sent to the watch | Only accepted from the add-on with the same signature |
| Predictable random numbers were used when first meeting the watch | Someone nearby listening to Bluetooth might have been able to weaken the encryption | A secure random generator (`SecureRandom`) |
| The `guava` helper library was old (CVE-2026-102554) | Specially made data could crash the app. No use of this path was found in the app | Updated to 33.7.2 |
| The description inside a watch face file could define external sources | A malformed face file could confuse the reader | Descriptions of such files are not read |
| App names were written to the phone's log | If you shared a bug report, it could show which apps notify you | Only warnings are logged unless you turn logging on |

## Verifying your download

Only download from [this repository's releases page](https://github.com/brkyyrr/saat-koprusu/releases). Both files carry this signature:

```
SHA-256: 9b461af55d555b17f7c6b0ee33fdc2061b048803edf09266341f9bd59ad1689c
```

To check on a computer: `apksigner verify --print-certs SaatKoprusu-1.9.apk`. Once installed, Android will not let a file with a different signature update the app.

## Limitations

- **Notification access is a powerful permission.** Android cannot limit it to WhatsApp only. The app does the filtering; see [`Kopru.kt`](app/src/main/java/nodomain/freeyourgadget/gadgetbridge/kopru/Kopru.kt) and [`KopruKurallari.kt`](app/src/main/java/nodomain/freeyourgadget/gadgetbridge/kopru/KopruKurallari.kt).
- **Site reminders rely on the address given by the browser.** Only notifications from Chrome, Edge and Brave are accepted, and the site address must match exactly. The **Done** and **Snooze** replies only press buttons on that site's notification.
- **Google Maps notifications are read while Directions is on.** Only active navigation goes to the watch. Other Maps notifications, such as location sharing, are read and dropped; they are not sent or saved. Your destinations are not saved. The code is in [`YolKurallari.kt`](app/src/main/java/nodomain/freeyourgadget/gadgetbridge/kopru/YolKurallari.kt).
- **Your medicine list is health information.** The list and history stay unencrypted in the app's private storage on the phone. Other apps cannot reach it, and it is not part of Android backups. The reminder shows the medicine name on your watch.
- **You start the heart rate broadcast.** Wrist music reads the value the watch broadcasts. Other devices nearby may receive it too, so turn the broadcast off when you do not need it.
- **The weather add-on does go online.** It only asks Open-Meteo about the city you chose and cannot see your notifications. Like any connection, it shows your IP address to the other side. The add-on is optional; everything else works without it.
- **The app and the add-on share a signature.** Only weather data and your chosen city pass between them, as you can see in the code.
- **The watch's own software belongs to Huawei.** What happens inside the watch cannot be checked. Capturing and decrypting the Bluetooth traffic was not tested.
- **Someone holding your unlocked phone** can reach your data. A backup file you make in the app is not encrypted. It contains your health records and the watch's pairing key, so do not share it.
- **Gadgetbridge was not reviewed line by line in full.** The scans focused on the parts this app uses.

## Reporting a vulnerability

Please do not open a public issue. [Report it privately here](https://github.com/brkyyrr/saat-koprusu/security/advisories/new). Only the latest version gets security updates.
