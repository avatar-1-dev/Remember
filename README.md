# Remember

An Android todo and reminder app.

- Add a reminder with a title and a time.
- At the set time, the phone rings like an incoming call.
- Answer the call and the app speaks the reminder out loud.
- After it speaks: tap Done, or tap Snooze to call again in 10 minutes.
- Long-press a reminder to delete it.

## Build the APK from GitHub (no Android Studio)

1. Open the **Actions** tab.
2. Open the latest **Build APK** run.
3. Download the artifact **remember-debug-apk**.
4. Unzip it and copy `app-debug.apk` to your phone.
5. Install it. Allow install from unknown sources if asked.

A new build starts on every push to `main`.

## First run on the phone

Allow notifications when asked. Allow exact alarms when asked, so reminders fire on time.
On Android 14 and later, allow full-screen notifications to see the call screen on the lock screen.

## Tech

- Language: Kotlin
- Min Android: 8.0 (API 26)
- Uses: AlarmManager, full-screen intent notification, TextToSpeech, Ringtone
