# Two Fold

A private shared space for exactly two partners: reminders, bucket list, travel planning, office schedule and
leave, places, watchlist and subscriptions. Native Android (Kotlin, Jetpack Compose, Material 3, Hilt, Room,
Firebase Auth + Firestore on the free Spark plan). No images are stored, there is no Google Calendar
integration, and no paid service is required.

> **Status:** work in progress. Done: project foundation, theme, navigation shell, sign-in, couple creation and
> invite-based pairing, security rules, the Room + Firestore offline-first foundation with a sync-status indicator,
> the complete **Reminders** module (personal and shared, repeating, filters, local notifications) and the
> **Bucket List & Wishlist** module (categories, priorities, date-only targets, progress). The **Travel Planner** is
> in progress: trips (dates, destination, notes), the day-by-day itinerary and packing lists with reusable templates
> are done; the budget is still to come.
> Also to come: the other four modules, the dashboard and backup/restore. Sections that are not built yet say so
> on screen.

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
5. Publish the security rules: see [FIRESTORE_SCHEMA.md](FIRESTORE_SCHEMA.md#deploying-the-rules).
   The app cannot create profiles or couples until the rules are published.
6. Do not upgrade to Blaze. Nothing in this project needs it.

## Build and test

```
./gradlew assembleDebug testDebugUnitTest lintDebug
cd rules-tests && npm install && npm test     # Firestore rules on the local emulator (67 tests)
```

## Documentation

- [SECURITY.md](SECURITY.md) — authentication, pairing, rules, known limitations
- [FIRESTORE_SCHEMA.md](FIRESTORE_SCHEMA.md) — collections and fields
- [ARCHITECTURE.md](ARCHITECTURE.md) — layers, offline-first sync strategy, conflict policy
- BACKUP_FORMAT.md will be added with the backup phase.

## Package layout (`com.twofold.app`)

- `core/` — dependency injection, Firestore path definitions
- `domain/` — models, repository interfaces, pure logic (invite codes, validation)
- `data/` — Firebase Auth / Firestore implementations, session assembly
- `feature/` — screens and ViewModels per feature (`auth`, `profile`, `couple`, `more`)
- `navigation/` — session-based root routing and the bottom-navigation shell
- `ui/` — theme and shared components
