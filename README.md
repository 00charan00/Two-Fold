# Two Fold

A private shared space for exactly two partners. Native Android (Kotlin, Jetpack Compose, Material 3, Hilt, Room,
Firebase Auth + Firestore on the free Spark plan). No images are stored, there is no Google Calendar or other external
calendar integration, no analytics or ads, and no paid service is required.

## What is in the app

| Area | What it does |
|---|---|
| **Home** | Greeting with "together for ..." counter, love notes, special days, a colour-coded calendar of every module, upcoming reminders/trips/subscriptions, shared schedule, recent activity, pending delete requests |
| **Reminders** | Personal ("Just me", visible to the partner but only changeable by its owner) or shared; repeating; local alarms |
| **Bucket list & wishlist** | Categories, priorities, date-only targets, progress |
| **Travel planner** | Trips, day-by-day itinerary (reorderable), packing lists with templates and categories, budget and shared expenses with a who-owes-whom balance |
| **Office schedule & leave** | Schedules with a start and an end date that repeat over 1 to 4 weeks (for example 3 office days then 2; days no schedule covers stay blank), one-day changes, each person's own holidays (you work at different offices), leave types Annual, Casual, Sick, Bereavement and Earned with a typed yearly allowance, half-day leave, both balances visible to both, month/week/agenda views, notifications. Old office data is tidied away automatically (schedules and one-day changes a quarter later, holidays and leave after their year and the next). Fully manual |
| **Places** | Want to go / been there, ratings, favourites, filters, optional Google Maps link |
| **Watchlist** | Movies, series and more with filters, ordering, random picker |
| **Subscriptions** | Amounts, billing cycles, who pays, upcoming renewals, renewal reminders (amounts are in rupees) |
| **Special days** | "Together since", anniversaries, birthdays, custom days with countdowns and optional reminders |
| **Love notes** | One short note per partner on the other's Home, with a heart to send back |
| **Backup & restore** | Save everything you can see to a JSON file and add missing records back ([BACKUP_FORMAT.md](BACKUP_FORMAT.md)) |

Deleting a shared item needs the other partner's approval, and every delete icon asks "Are you sure?" first. Everything
works offline and syncs when the connection returns; a small indicator at the top right shows the state (green dot =
synced, blinking orange dot = syncing, blinking red hexagon = error, Wi-Fi-off icon = offline), and **Sync now** in the
More tab forces a sync. Health (period tracking, body, medication, stats) and a password vault live under the Health and
Explore tabs. Emoji are not accepted in text fields, and dropdowns have a "Custom" choice for your own category.

## Requirements

- Android Studio with JDK 17+ (the project uses AGP 9.5, Kotlin 2.4, `minSdk 31`, `targetSdk 37`)
- A Firebase project on the **Spark** plan
- For the rules tests only: Node.js 20+ and Java 21+

## Firebase setup

1. [Firebase console](https://console.firebase.google.com) → create a project (disable Google Analytics).
2. Add an Android app with package name **`com.twofold.app`**, download `google-services.json` and place it in
   `app/`. It is git-ignored; never commit it.
3. **Authentication** → Sign-in method → enable **Email/Password**.
4. **Firestore Database** → create a Standard database in production mode and choose a region (cannot be changed
   later).
5. Publish the security rules: see [FIRESTORE_SCHEMA.md](FIRESTORE_SCHEMA.md#deploying-the-rules). Rules are **not**
   deployed automatically; publish `firestore.rules` again whenever it changes.
6. Do not upgrade to Blaze. Nothing in this project needs it.

## Build and test

```
./gradlew assembleDebug testDebugUnitTest lintDebug      # build, JVM unit tests, lint
cd rules-tests && npm install && npm test                 # Firestore rules on the local emulator
./gradlew connectedDebugAndroidTest                       # on a phone/emulator: database upgrade test (v1 -> latest)
```

[TEST_STATUS.md](TEST_STATUS.md) lists, per area, what is covered by which kind of test and what has been seen
working on a real emulator, honestly including what has not.

## Documentation

- [ARCHITECTURE.md](ARCHITECTURE.md) — layers, offline-first sync, conflict policy, notifications, deliberate decisions
- [SECURITY.md](SECURITY.md) — authentication, pairing, rules, known limitations
- [FIRESTORE_SCHEMA.md](FIRESTORE_SCHEMA.md) — collections and fields
- [BACKUP_FORMAT.md](BACKUP_FORMAT.md) — the backup file
- [PROJECT_PLAN.md](PROJECT_PLAN.md), [SPEC_CHECKLIST.md](SPEC_CHECKLIST.md), [CLAUDE.md](CLAUDE.md) — plan, original
  requirements and working notes for whoever continues the project

## Package layout (`com.twofold.app`)

- `core/` — dependency injection, Firestore path definitions, the shared sync plumbing
- `domain/` — models, repository interfaces, pure logic and validation (the most heavily unit-tested layer)
- `data/` — Room entities/DAOs, Firestore remotes and sync listeners, repositories, notifications, backup
- `feature/` — screens and ViewModels per feature
- `navigation/` — session-based root routing and the bottom-navigation shell
- `ui/` — theme and shared components
