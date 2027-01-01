# Shape

A simple offline Android app for my 12-month body and posture plan. It shows today's workout, records what I did, runs the timers, gives one line of motivation a day and shows my progress.

- Kotlin, Jetpack Compose and Room. Android 13 (API 33) or newer, portrait only.
- No internet permission, login, ads or tracking. Everything stays in a database on the phone.

## Build

Needs JDK 21 and the Android SDK (platform 36).

```bash
./gradlew :app:testDebugUnitTest   # all tests
./gradlew :app:assembleRelease     # app/build/outputs/apk/release/
```

A signed release needs `keystore.properties` in the project folder (never commit it):

```
storeFile=/path/to/shape-signing-key.jks
storePassword=...
keyAlias=shape
keyPassword=...
```

Always sign with the same key. Android refuses an update signed with a different one.

## Where things are

| File | What it does |
| --- | --- |
| `Plan.kt` | The plan: moves, words from the PDF, phases and week |
| `Motivation.kt` | The 100 lines, and lines made from real progress |
| `Stats.kt` | Starting numbers for each set, suggestions, what got better |
| `Timers.kt` | Timers: saved end time and exact alarm |
| `Reminder.kt` | The daily line, and setting alarms again after a restart |
| `Db.kt`, `Repo.kt`, `Backup.kt` | Saving, and the backup file |
| `ui/` | The screens |
