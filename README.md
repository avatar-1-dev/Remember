# Remember

An Android reminder app that calls you.

- **Call reminders**: at the set time the phone rings like an incoming call. Answer and the app speaks the reminder out loud in the caller voice you picked. Then tap **Done** or **Snooze 10 min**.
- **Alarm reminders**: ring with the phone's alarm sound and show **Dismiss** / **Snooze 10 min** straight away.
- **Snooze** rings the same reminder again 10 minutes later. A repeating reminder then goes back to its normal schedule; a one-time reminder is done after the snooze.
- **Today** tab: countdown to your next reminder and the reminders left later today.
- **All** tab: every reminder grouped by day. Tap a reminder to edit it, use the switch to turn it on or off, long-press for Star / Delete.
- **Settings** tab: alert permissions (full-screen call popup, notifications), caller voice with a test button, theme (Auto / Light / Dark), dynamic colour on Android 12+, and app version.

## Build the APK from GitHub (no Android Studio)

1. Open the **Actions** tab.
2. Open the latest **Build APK** run.
3. Download the artifact **remember-debug-apk**.
4. Unzip it and copy `app-debug.apk` to your phone.
5. Install it. Allow install from unknown sources if asked.

A new build starts on every push to `main`.

## First run on the phone

Allow notifications when asked. Allow exact alarms when asked, so reminders fire on time.
On Android 14 and later, allow full-screen notifications (Settings tab → Alerts) to see the call screen on the lock screen.

## Tech

- Language: Kotlin
- Min Android: 8.0 (API 26)
- Uses: AlarmManager, full-screen intent notification, TextToSpeech, Ringtone, Material 3
