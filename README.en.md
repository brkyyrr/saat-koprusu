<p align="center"><img src="onizleme/kapak_en.png" alt="Three screens of the Saat Köprüsü app: watch faces, today's summary and face details"></p>

<p align="center">
<a href="https://github.com/brkyyrr/saat-koprusu/releases/latest"><b>⬇ Download the app</b></a> ·
<a href="#installation"><b>Installation</b></a> ·
<a href="APPS.md"><b>Watch apps</b></a> ·
<a href="SECURITY.md"><b>Security report</b></a> ·
<a href="#questions"><b>Questions</b></a> ·
<a href="https://github.com/brkyyrr/watch-gt5-kadranlari/blob/main/README.en.md"><b>12 free watch faces</b></a> ·
<a href="README.md"><b>Türkçe</b></a>
</p>

Saat Köprüsü ("Watch Bridge") is a free Android app for using the Huawei Watch GT 5 without Huawei Health. It sends WhatsApp, SMS and call notifications to your watch and lets you manage watch faces, weather and alarms from your phone. **The app has no internet permission**, so your data stays on your phone. The interface follows your phone's language: English or Turkish.

![Five screens of the app](onizleme/ekranlar_en.png)

<sub>Step, heart rate and sleep values in the pictures are sample data.</sub>

## Features

- **Notifications:** WhatsApp, texts and calls go to the watch. Unless you add them, other apps' notifications are skipped without being read.
- **Directions:** turns from Google Maps appear on the watch with an arrow, the distance and the road name. Off by default.
- **Medicine and water:** the watch is notified when it is time, and your reply is recorded on the phone only.
- **Energy score:** a rough 0-100 estimate from sleep, heart rate and movement. Not a medical measurement.
- **Site reminders:** complete or snooze task reminders from a web app whose address you enter. Off by default.
- **Quick replies:** answer messages from the watch with replies you wrote yourself.
- **Hidden codes:** you see that a text with a verification code arrived, but the code is not shown on the watch.
- **Watch faces:** see the faces on your watch as pictures, then switch, delete or install one.
- **Weather:** shows the city you choose, on the watch and in the app. Your location is never read.
- **Morning summary:** one notification with your energy score, your sleep, the weather and the watch battery.
- **Health and sleep:** your week compared with the one before, and all-day charts of stress and blood oxygen. If you like, the summary goes to the watch on Sunday evenings.
- **Health alerts:** set alerts for high and low heart rate, low oxygen and sitting too long from your phone. These are not medical measurements.
- **Routes:** load the track in a GPX file onto the watch.
- **Calendar:** appointments for the next seven days go to the watch calendar. Off by default.
- **Backup:** save your settings and health records to one file and restore them.
- **More:** ring the watch, watch alarms, contacts to call from the watch, music control, low battery alert.

## Apps you use with the watch

Five small apps run on your phone; since version 1.8, Directions uses the watch's own navigation screen with arrows. Workout timer and Wrist music are controlled with the buttons on the watch's music card. Nothing is installed on the watch. See the **[illustrated guide](APPS.md)**.

<table><tr>
<td width="50%"><a href="APPS.md#directions"><img src="onizleme/uygulama_yol_en.png" alt="Directions"></a></td>
<td width="50%"><a href="APPS.md#medicine-and-water"><img src="onizleme/uygulama_ilac_en.png" alt="Medicine and water"></a></td>
</tr></table>

<table><tr>
<td width="33%"><a href="APPS.md#site-reminders"><img src="onizleme/uygulama_site_en.png" alt="Site reminders"></a></td>
<td width="33%"><a href="APPS.md#workout-timer"><img src="onizleme/uygulama_antrenman_en.png" alt="Workout timer"></a></td>
<td width="33%"><a href="APPS.md#wrist-music"><img src="onizleme/uygulama_muzik_en.png" alt="Wrist music"></a></td>
</tr></table>

<sub>The phone screens are real, the watch screens are illustrations.</sub>

## Requirements

| | Requirement | Details |
|:---:|---|---|
| ⌚ | **Huawei Watch GT 5** | Tested on the 46 mm model with HarmonyOS 6.0. No other watch is supported |
| 📱 | **Android 12 or newer** | iPhone is not supported |
| 🔗 | **One connection** | The watch connects to one app at a time. Huawei Health does not work with the watch while Saat Köprüsü is in use |

## Installation

1. **Download.** From the [latest release](https://github.com/brkyyrr/saat-koprusu/releases/latest), get the file starting with `SaatKoprusu`. If you want weather on the watch, get `SaatKoprusuHava` too.
2. **Install.** Tap the file. If your phone asks to allow unknown sources, allow it; you can turn that off again afterwards.
3. **Finish the setup.** The **Finish setup** section opens the needed permissions one by one and says why each is needed.
4. **Add the watch.** If it was paired with Huawei Health before, you have two options:
   - **Without a reset:** enter your 17-digit Huawei account number as the "Auth key". [Gadgetbridge's Huawei page](https://gadgetbridge.org/basics/pairing/huawei-honor-pairing/) explains how to find it. Do not share this number.
   - **With a reset:** factory reset the watch and add it as a new one. Data on the watch is erased.
5. **Choose your city.** If you installed the weather add-on, tap **Choose city** on the **Today** tab.

## Security

<a href="https://github.com/brkyyrr/saat-koprusu/actions/workflows/guvenlik.yml"><img src="https://github.com/brkyyrr/saat-koprusu/actions/workflows/guvenlik.yml/badge.svg" alt="Status of the automatic security checks"></a>

The app cannot go online, so it cannot send your notifications to a server. It was tested against attacks on a phone, its code and libraries were scanned, and the issues found were fixed. The **[security report](SECURITY.md)** covers the tests, the findings and what cannot be guaranteed. Automatic checks run on every change.

## Permissions

| Permission | Why |
|---|---|
| Nearby devices | To talk to the watch over Bluetooth |
| Notification access | To pass WhatsApp, texts, calls and, if you choose, reminders from one site and Google Maps directions to the watch. You can turn each one off |
| Calendar (optional) | Asked only if you turn on **Calendar appointments**. To pass the name, time and place of appointments to the watch |
| Background use | So messages arrive while the phone sleeps |

It does **not** ask for internet, location, contacts, SMS or call log access. Weather is a separate add-on: only that part goes online, it asks [Open-Meteo](https://open-meteo.com) only about the city you chose, and it cannot see your notifications.

## Questions

**Why do some faces have no picture?** The watch only sends the name of a face. Pictures of this project's [twelve faces](https://github.com/brkyyrr/watch-gt5-kadranlari/blob/main/README.en.md) are built in, and faces you install with this app get theirs automatically. For the rest, tap the face and pick your own picture with **Choose a picture**.

**Why do messages stop arriving after a while?** Your phone may be putting the app to sleep. Finish the background steps under **Finish setup**. Xiaomi phones may turn this permission off after an update.

**Why is the notification access switch greyed out?** Open the app's info screen, tap ⋮ at the top right and choose **Allow restricted settings**.

**Why does Play Protect block the installation?** This can happen with apps from outside the store that read notifications. Turning Play Protect off is not recommended; you can review the code and build the app yourself.

**Should I update my watch?** The app was tested only with HarmonyOS 6.0. From 6.1 on, the watch may reject faces from outside the store.

## For developers

The source is based on Gadgetbridge [`0a56a2c2`](https://codeberg.org/Freeyourgadget/Gadgetbridge/commit/0a56a2c2a2e9c1ceb0b80703bd35b5cb28e5647f). The first commit is that version unchanged; later commits contain the changes made in this project. The app is a separate product flavor named `kopru`, and the weather add-on is the `hava` module. The Android SDK is required; builds use JDK 21.

```sh
./gradlew :app:assembleKopruDebug                       # app
./gradlew :hava:assembleRelease                         # weather add-on
./gradlew -PkopruTest :app:testKopruDebugUnitTest --tests "*kopru*"
```

The app and the add-on must be signed with the same key, otherwise weather does not work.

## License and thanks

[AGPL-3.0](LICENSE). The part that talks to the watch is the work of the [Gadgetbridge](https://gadgetbridge.org) volunteers; their original README is [here](README.gadgetbridge.md). Changes were made in December 2026. Weather data: [Open-Meteo](https://open-meteo.com) (CC BY 4.0). Font: Roboto Flex (SIL OFL).

This is not an official Huawei or Gadgetbridge product. Please report problems [here](https://github.com/brkyyrr/saat-koprusu/issues), not to them.
