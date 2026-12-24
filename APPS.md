# Apps you use with the watch

*Türkçe: [UYGULAMALAR.md](UYGULAMALAR.md)*

The **Apps** tab in Saat Köprüsü has three small apps made for the Huawei Watch GT 5. They run on your phone. Nothing is installed on the watch, and no Huawei developer account is needed.

| App | What it does |
|---|---|
| [Site reminders](#site-reminders) | Sends task reminders from a web app to the watch, and lets you complete or snooze them there |
| [Workout timer](#workout-timer) | Times your sets and rests, and notifies the watch when each one ends |
| [Wrist music](#wrist-music) | Creates music that follows your heart rate and the movement of your phone |

## Using the watch's music card

Workout timer and Wrist music use the watch's **music card** as a remote control:

1. Open the app on your phone.
2. On the watch, **swipe right** from the home screen.
3. Tap the **music card**. It shows the app's information instead of a song title.
4. Use the **previous**, **play** and **next** buttons.

> The **Music** app in the watch's app list does not work for this. It only shows songs stored on the watch.

While the app is open, these three buttons control the app and not the music on your phone. The volume buttons do not change. When you close the app, the buttons go back to normal. If the watch is not connected, use the buttons on the phone.

> The phone screens in the pictures are real. The watch screens are illustrations, so your watch may look different.

## Site reminders

![Site reminders: a reminder arrives on the watch and is answered with Done or Snooze](onizleme/uygulama_site_en.png)

Some web apps send reminders as browser notifications. This feature sends only the notifications of the site you choose to the watch. It was made for a task app called Defter.

1. On the **Apps** tab, tap **Site reminders**.
2. Enter the address of the site, for example `tasks.example.com`, and save it.
3. When a reminder reaches the watch, choose a reply:
   - **Done** presses the "complete" button of the notification.
   - **Snooze** presses the "snooze" button of the notification.

**Good to know**

- The feature is off by default. Delete the address to turn it off again.
- Notifications from other sites are skipped without being read.
- Chrome, Edge and Brave notifications are supported, including web apps added to the home screen. Only Chrome was tested.
- If a reply is not understood, the task does not change and the watch tells you so.
- The notification must have a button to complete or snooze.
- By default, reminders are sent only while the phone screen is off. To always send them, turn on **Also send while I use the phone** on the **Notifications** tab.
- Keep your browser up to date. In an old version of Chrome (145), the complete button snoozed the task instead. This is a browser fault and does not happen in version 159.

## Workout timer

![Workout timer: pause, redo and skip with the buttons](onizleme/uygulama_antrenman_en.png)

1. Pick a ready-made plan, or set the number of sets, work time and rest time.
2. Tap **Start**. You get 10 seconds to prepare.
3. Put the phone aside. The watch gets a notification at every change between work and rest.

| Plan | Sets | Work | Rest |
|---|:---:|:---:|:---:|
| Tabata | 8 | 20 s | 10 s |
| Interval | 6 | 40 s | 20 s |
| Strength | 4 | By hand | 1 min 30 s |

If you set the work time to **By hand**, press ⏯ when you finish the set and the rest starts by itself.

The timer keeps running with the phone screen off. Whether the watch vibrates depends on its notification settings. Workouts are not recorded; for calories or heart rate, use the watch's own workout screen.

## Wrist music

![Wrist music: heart rate sets the tempo and phone movement shapes the melody](onizleme/uygulama_muzik_en.png)

The music is not a recording. Your phone creates it as you listen:

- **Your heart rate** sets the tempo. Without it, you can set the tempo by hand.
- **Tilting the phone** makes notes higher or lower, and **moving it** makes them more frequent.
- **The watch buttons** switch between the Evening, Morning and Sea scenes, and start or stop the music.

**To use your heart rate**

1. On the watch, open **Settings → HR Data Broadcasts** and start the broadcast.
2. On the phone, tap **Use my heart rate**.

**Good to know**

- The watch does not send arm movement to the phone, so the movement comes from the phone itself.
- The watch may drop its normal connection to the phone during the broadcast. If so, the watch buttons stop working and you can use the buttons on the screen.
- If your watch does not have the broadcast menu, this option is not available.
- Heart rate data is not saved or sent anywhere.
- This app is not for medical use.

## What was tested

| Part | Status |
|---|---|
| Text and buttons on the music card | Tested on a Watch GT 5, works |
| Workout timer and music creation | Tested on a phone, works |
| Selecting the reminder and pressing its button | Tested on a phone and with a locked screen, works |
| Replying **Done** or **Snooze** from the watch | Not yet tested on a Watch GT 5 |
| Taking the tempo from your heart rate | Not yet tested on a Watch GT 5 |

## Permissions and privacy

No new permission was added for these apps. Saat Köprüsü has no internet permission. See the [security report](SECURITY.md).

## If something does not work

| Problem | What to do |
|---|---|
| The watch only shows "Music" and "Songs" | This is the watch's own music app. Go back to the home screen, swipe right and tap the music card |
| There is no music card | Check that the watch is connected and the app is open on the phone, then open the card page again |
| The buttons do nothing | Wrist music works while its screen is open on the phone. Open the app again |
| Reminders do not reach the watch | Check the address you entered and that the phone shows notifications from that site |
| **Done** does not complete the task while the phone is locked | Android only allows this for the app of a watch paired as a companion. Add the watch again from inside Saat Köprüsü |
| **Done** and **Snooze** are not in the reply list | Save the address again while the watch is connected |
| The heart rate broadcast is not found | Check that the broadcast screen is open on the watch and try again |
