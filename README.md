# Paintastic

A small Android app for keeping track of when you have a headache, a stomach ache or feel nauseous –
and for seeing whether there is a pattern. The app has an English and a Norwegian user interface.

![Screenshots](docs/screenshots.png)

*The entries in the screenshots are made up.*

## Features

**Logging**
- Choose what hurts (one or more), which day and from when to when. There are shortcuts for today and yesterday,
  and for night, morning, afternoon and evening.
- Optionally note how strong it was, whether it came before or after a meal, what medicine you took and whether it
  helped, and add a note of your own.
- Medicine taken without being in pain can be logged too. It counts as medicine use, not as a day with pain.
- "Show history" lists your latest entries, ten at first, and lets you edit or delete them. You can
  also do that from a day in the charts.

**Charts and analysis**
- Week and month charts show the number of symptoms per day, how strong the pain was, or only your medicine. Tap a day to see and edit its entries.
- The Analysis tab shows how often you have been in pain, whether it tends to come before or after meals, the time of
  day, the day of the week, strength, medicine, average duration and the longest break. A pattern is only mentioned when there are enough
  entries to back it up.

- Create a PDF report of the period, for example for your doctor, with or without your notes. Open it in your PDF
  reader, save it or share it.

- "Ask AI" writes a question about your entries, such as "find patterns", and hands it to an AI app you already have:
  Claude, Mistral, ChatGPT, Gemini, Copilot, Perplexity or any other app that accepts text.

**Backup**
- Save everything to a file on the phone or in Google Drive, and restore it later, or on another phone. Restoring adds to what is on the phone and
  never deletes anything.
- "Delete all data" in the settings resets the app completely.

**Make it your own**
- Up to five symptoms, with names and colours you choose. Clear a name to hide the symptom; its entries are kept.
- A daily reminder at a time you choose, skipped on days when you have already logged something.
- "Update available" is shown at the top of the first tab when there is a newer release here on GitHub.
- The ? button gives a short introduction to the app.
- Themes: Light pink (default), Dark pink, Dark, Blue, or Automatic, which follows the phone's dark mode.
- Your own background image, and three text sizes.

The app is in Norwegian when Norwegian is the phone's first language, and in English otherwise.

## Privacy

Everything you log stays on your phone. There is no account, no ads and no tracking.

The app uses the internet for one thing only: asking GitHub for the number of the latest version, when it starts and
at most once a day after that. Nothing about you or your entries is sent, but GitHub sees your IP address, as with any
request.

Background images are chosen with Android's own photo picker, so the app only sees the one image you pick.

**Uninstalling the app or losing the phone deletes your entries**, so save a backup now and then: Settings > Backup.
The backup is an ordinary, unencrypted JSON file, and reports are ordinary PDF files. They leave the app only when you
save or share them.

"Ask AI" sends nothing by itself. You see the exact text first, notes are left out unless you turn them on, and it goes
only to the app you choose, which handles it under its own terms. Updating the app keeps your entries.

Paintastic is a diary, not a medical device. The analysis shows what happens at the same time, not what the cause is.
Talk to a doctor if you are worried about your symptoms.

## Installing

1. Download `Paintastic.apk` from the [latest release](https://github.com/Gauteweb/Paintastic/releases/latest).
2. Open the file on your phone, and allow installing from unknown sources for the app you open it with.

Requires Android 9 (API 28) or newer. To update, install the new version on top of the old one.

On Xiaomi phones, and some others, you may have to allow autostart and turn off battery restrictions for Paintastic
for the daily reminder to arrive.

## Building it yourself

You need JDK 17 and the Android SDK (platform 35).

```bash
echo "sdk.dir=/path/to/Android/Sdk" > local.properties
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # also draws screenshots to app/build/screenshots
```

`./gradlew assembleRelease` gives a small, optimised APK. It is unsigned by default; add
`signReleaseWithDebugKey=true` to `local.properties` to sign it with your debug key. An APK can only update an
installation that was signed with the same key.

## Technical

Kotlin and Jetpack Compose (Material 3 with a custom theme shared with
[Feditastic](https://github.com/Gauteweb/Feditastic)). Entries are stored as JSON in the app's private folder. The
source code is in `app/src/main/java/app/paintastic/`:

- `data/` – entries, statistics, analysis and settings
- `ui/` – screens, theme and components
- `data/UpdateChecker.kt` – looks for new releases; only active in release builds
- `Reminder.kt` – the daily reminder

The code comments are in Norwegian.

## License

Copyright © 2026 Gaute Holmin

Paintastic is free software, licensed under the
[GNU General Public License version 3 or later (GPL-3.0-or-later)](https://www.gnu.org/licenses/gpl-3.0.html).
The full text is in [`LICENSE`](LICENSE). The program comes without any warranty.

Third-party libraries (Jetpack Compose, kotlinx.serialization and others) are Apache-2.0 licensed.
