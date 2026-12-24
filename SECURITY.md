# Is Saat Köprüsü safe?

*Türkçe: [GUVENLIK.md](GUVENLIK.md)*

It is normal to be suspicious of an app from outside the store that reads your notifications. This page explains what I tested, what I found, and what I **cannot promise**. You can repeat every test, so you don't have to take my word for it.

> **Please note:** I ran these tests myself. No independent security firm has reviewed the app.

## The short answer

- **The app cannot go online.** It has no internet permission, and Android refused the connection when I tried. It cannot send your notifications to a server.
- **Only what you choose goes to the watch:** WhatsApp, SMS and calls. Notifications from other apps are skipped without looking at their content.
- **Verification codes do not go to the watch.** For an SMS with a code, the watch only says that it contains one. This filter looks for words, so an unusual message may get through. Add your bank to **Blocked SMS senders** and its messages are never sent.
- **The code is open.** GitHub's own computers build the code from scratch and compare the contents with the file I published.

## Tests

Results are for version 1.5.1, 24 December 2026.

| Test | Result | Try it yourself |
|---|---|---|
| **Going online.** I tried to reach a server using the app's identity; another program on the same phone could connect | Android refused: `Operation not permitted` | The permission check below |
| **Permissions.** Every permission and every part of the package open to other apps | No internet, location, contacts, SMS reading, call log, camera or microphone. 6 parts are open: one is the app's icon, and only Android itself can reach the other five | `python araclar/denetle.py app.apk` |
| **Attacking it on a phone.** Acting as a stranger app, I tried to open internal screens, send commands to the watch, use the weather add-on and crash the app with bad data | All 22 checks passed | `python araclar/telefon_testi.py` |
| **Known vulnerabilities in libraries.** 186 components against Google's OSV database | None left | [Automatic checks](https://github.com/brkyyrr/saat-koprusu/actions/workflows/guvenlik.yml) |
| **Leaked passwords and keys.** Gitleaks over the whole history | None in the code I added. I checked the kinds of the 39 warnings inherited from Gadgetbridge: setting names and public protocol constants | Automatic checks |
| **Code scan.** Semgrep, 130 rules, on the parts that talk to the watch and the parts I wrote | 9 warnings: 6 fixed below, 3 harmless | `semgrep scan --config p/java --config p/kotlin` |
| **Does the published file come from this code?** GitHub builds the code from scratch and compares every file except the signature | All identical | `python araclar/karsilastir.py` |
| **Unit tests.** Code hiding, notification filtering, weather and the watch protocol | 288 tests, no failures (3 skipped) | Automatic checks |

The automatic checks run on every change and every Monday. The file comparison runs on every new release and every Monday.

If you run Semgrep yourself, you will still see the watch face file warning: the tool does not recognise the check I added before reading.

## Problems I found and fixed

All are closed in version 1.5. If you use 1.4 or older, please update.

| Problem | What could happen | Fix |
|---|---|---|
| Four internal command entry points were open to other apps while the app was running | A malicious app on the phone could trigger needless reconnects. The connect and disconnect commands were also behind a setting that is off. Messages could not be read | Only the app itself can use them |
| Weather data was accepted from any app | Fake weather could be sent to the watch | Only accepted from the add-on with the same signature |
| Predictable random numbers were used when first meeting the watch | Someone nearby listening to Bluetooth might have been able to weaken the encryption | A secure random generator (`SecureRandom`) |
| The `guava` helper library was old (CVE-2026-102554) | Specially made data could crash the app. I did not see the app use this path | Updated to 33.7.2 |
| The description inside a watch face file could define external sources | A malformed face file could confuse the reader | Descriptions of such files are not read |
| App names were written to the phone's log | If you shared a bug report, it could show which apps notify you | Only warnings are logged unless you turn logging on |

## Is your download genuine?

Only download from [this repository's releases page](https://github.com/brkyyrr/saat-koprusu/releases). Both files carry this signature:

```
SHA-256: 9b461af55d555b17f7c6b0ee33fdc2061b048803edf09266341f9bd59ad1689c
```

To check on a computer: `apksigner verify --print-certs SaatKoprusu-1.5.1.apk`. Once installed, Android will not let a file with a different signature update the app.

## What I cannot promise

- **Notification access is a powerful permission.** Android cannot limit it to WhatsApp only. The app does the filtering; see [`Kopru.kt`](app/src/main/java/nodomain/freeyourgadget/gadgetbridge/kopru/Kopru.kt) and [`KopruKurallari.kt`](app/src/main/java/nodomain/freeyourgadget/gadgetbridge/kopru/KopruKurallari.kt).
- **The weather add-on does go online.** It only asks Open-Meteo about the city you chose and cannot see your notifications. Like any connection, it shows your IP address to the other side. If you don't want it, don't install it; everything else works.
- **The app and the add-on share a signature.** Only weather data and your chosen city pass between them, as you can see in the code.
- **The watch's own software belongs to Huawei.** I cannot check what happens inside the watch. I also did not try to capture and decrypt the Bluetooth traffic.
- **Someone holding your unlocked phone** can reach your data. A backup file you make in the app contains the watch's pairing key, so do not share it.
- **I have not read all of Gadgetbridge line by line.** The scans focused on the parts this app uses.

## If you find a vulnerability

Please do not open a public issue. [Report it privately here](https://github.com/brkyyrr/saat-koprusu/security/advisories/new). Only the latest version gets security updates.
