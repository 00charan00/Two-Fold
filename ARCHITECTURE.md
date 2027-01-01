# Two Fold — Architecture

Native Android, Kotlin, Jetpack Compose (Material 3), MVVM, Hilt, Room, Firebase Auth + Firestore (Spark plan).
Status: foundation, authentication/pairing and the **Reminders module** (data, screens, notifications) are
implemented. Other modules follow the same pattern.

## Layers and packages (`com.twofold.app`)

| Package | Responsibility |
|---|---|
| `ui/` | Theme and shared Compose components (no business logic) |
| `navigation/` | `RootScreen` (routes by session state), bottom-navigation shell |
| `feature/<name>/` | Screens + ViewModels (immutable UI state exposed as `StateFlow`) |
| `domain/` | Models, repository **interfaces**, pure rules (validation, invite codes, sync summary) |
| `data/` | Implementations: Firebase Auth, Firestore, Room, session assembly |
| `core/` | DI modules, Firestore path definitions, sync infrastructure |

Composables never touch Firestore. ViewModels depend on repository interfaces. All Firestore paths are defined in
`core/firestore/FirestorePaths.kt`.

## Session and routing

`DefaultSessionRepository` combines the auth user, the `users/{uid}` profile and the couple space into one
`SessionState` (`Loading`, `SignedOut`, `NeedsProfile`, `NeedsCouple`, `AwaitingPartner`, `Paired`, `Error`).
`RootScreen` renders the matching screen; only `Paired` shows the app. See SECURITY.md for the pairing flow.

## Offline-first data and synchronisation

Two stores cooperate, with Firestore as the source of truth:

- **Room** is what the UI reads: queryable, instant, works with no connection. It is a cache and is wiped on sign-out
  or when the couple space changes (`SyncCoordinator`).
- **Firestore's SDK** provides the durable write queue, retries and live listeners. Its on-device cache is
  left enabled.

### Read path
`SyncCoordinator` observes the session. The local database is kept across app restarts and wiped only when it stops
belonging to the signed-in user/space (`ActiveSpaceStore` remembers who it belongs to). When the user becomes `Paired` it
sets the `ActiveSpace` and runs
`FirestoreReminderSync`, which keeps two live queries open and writes every change into Room:

- `scope == "shared"`
- `scope == "personal" && ownerUid == me` (the rules reject any query that could return the partner's personal data)

Each document is stored with `pendingSync = metadata.hasPendingWrites`. A record that disappears from a
**server-confirmed** snapshot (not a cache snapshot) and has nothing pending is deleted locally.
Transient session states (`Loading`, `Error`) never restart sync or wipe data.

### Write path
`ReminderRepositoryImpl` (1) writes Room with `pendingSync = true`, (2) hands the change to Firestore
(`set` for create, `update` of **only the changed fields** for edit, `delete`), and (3) watches the returned task in
an application-scoped coroutine. Firestore applies the write locally at once, persists it, and retries until the
server answers. `pendingSync` is cleared only by the listener when the server confirms; the repository never clears it.
A no-op edit performs no write.

### Conflict policy (deliberate)
| Situation | Result |
|---|---|
| Partners edit **different fields** of one record | Both edits survive (field-level merge) |
| Both edit the **same field** | Last write wins on the server (applies to titles, dates, notes) |
| One edits a record the other **deleted** | Delete wins; the edit is refused and reported ("Your partner deleted something you edited") |
| One deletes, other completes offline | Same as above |
| Server rejects a write (rules/validation) | Firestore rolls the local view back, the listener restores server state in Room, and "Sync failed" is shown |
| Same record created twice (retry) | Impossible to duplicate: IDs are client-generated UUIDs and the create is idempotent |

Documented limitation: for the same field, last-writer-wins can overwrite a partner's concurrent change to that field.
For free-text fields this is accepted; no module stores data where that loses unrecoverable information.

### Sync status
`SyncStatusRepository` combines connectivity (`ConnectivityMonitor`), the number of records with
`pendingSync = 1`, and the latest failure into `OFFLINE`, `SYNCING`, `SYNCED` or `FAILED`
(`SyncSummaries.of`). "Synced" is only shown when online and nothing awaits server confirmation. Offline is never a
failure; changes simply wait. A failure is always shown until dismissed.

## Adding a synchronised module (shared plumbing)
Each module (reminders, bucket items, ...) plugs into the same infrastructure, using Hilt multibindings so nothing
can be forgotten:

- `SyncModule` — one per Firestore collection (`@Binds @IntoSet`). `SyncCoordinator` runs every registered module for the
  active space and cancels them together.
- `PendingChangeSource` — one per Room table (`@Provides @IntoSet`). `SyncStatusRepository` sums them, so the status
  bar can never say "Synced" while any module still has unconfirmed changes.
- `core/sync/RemoteWrite.kt` holds the shared helpers: `Query.snapshotFlow()`, `retryWithBackoff`, `WriteTracker`.
- `MemberDirectory` maps uid to display name for "Added by ..." labels.
- Per-module code lives in `domain/` (model, validation, queries, repository interface), `data/<module>/` (mapping,
  remote, sync, repository) and `feature/<module>/` (ViewModels and screens).

The database is versioned with explicit migrations in `data/local/Migrations.kt` (v1 reminders, v2 + bucket_items, v3 + trips, v4 + itinerary_items, v5 + packing_items + packing_templates, v6 + expenses + trip_budgets, v7 + office_patterns + office_exceptions + holidays + leaves, ... v22 + leave part and `leave_allowances` (leave amounts are whole hundredths of a day, the balance is never stored but computed from the leave records), v23 + `office_schedules` (a schedule: start date, 1 to 4 weeks, anchor week), v24 = `office_schedules.endDate` and the usual-week table `office_patterns` dropped (a date is covered by the schedule whose start and end dates include it, otherwise it stays blank; `OfficeRetention` + `OfficeRetentionCleanup` delete each person's own old records, and `LegacyOfficePatternCleanup` removes the old usual-week document from Firestore once). A holiday's owner is its `createdBy`).
Money is always an integer number of minor units (`domain/model/Expenses.kt`, `Money`); there is no floating point
anywhere in the money code.
Every "always shared" collection (trips, itinerary, packing, templates) syncs through the one generic
`core/sync/mirrorCollection` helper; modules with a personal/shared split (reminders, bucket) keep their own listeners.
Data a trip owns registers a `TripCascade` (Hilt `@IntoSet`); `TripRepositoryImpl` runs every cascade before deleting
the trip, because Firestore does not delete sub-data and Room has no foreign key to `trips` (sync can deliver a child
before its parent).
Each migration's SQL is copied from the exported schema so Room's validation passes, and existing rows are kept.

## Dependency injection
Hilt. `AppModule` provides the Room database, DAOs, an application `CoroutineScope` and `Clock`;
`FirebaseModule` provides Auth/Firestore/`FirestorePaths`; `RepositoryModule` binds interfaces to implementations.

## Room
`TwoFoldDatabase` (version 17). Schemas are exported to `app/schemas/`. Destructive migration is **not** enabled:
every schema change needs a version bump and an explicit migration. `MigrationTest` (instrumented, `androidTest`) opens a
version-1 database, runs the whole chain to the latest version, checks the result against the exported schema and
checks that the chain has no gap.

## Notifications
Local, per-device, no push and no Cloud Functions: each phone builds its own alarms from its own Room copy, so a
shared reminder notifies both partners independently. One layer serves every module (`data/notifications/`).

- **Planning is a pure function** (`ReminderAlarmPlanner`): given a reminder, the time, the zone and what this device
  already notified, it returns `None`, `ArmAt(time)` or `FireNow`. It is safe to re-run at any moment.
- **No duplicates:** exactly one alarm per reminder (the PendingIntent is keyed by the reminder ID and replaced on
  re-arm), plus a per-reminder "last notified trigger" marker (`NotifiedStore`).
- **Repeating reminders** keep notifying each future occurrence even if the user never ticks the current one off.
- **Missed notifications** (phone was off) are shown once, now, if the time passed within the last 12 hours.
- **When it re-syncs:** whenever the local database changes (`ReminderNotificationCoordinator`, debounced), when an
  alarm fires, and after boot, app update, time change and time-zone change (`RescheduleReceiver`). Signing out wipes
  the database, which cancels every alarm.
- **Permissions:** `POST_NOTIFICATIONS` is requested in context (a card on the Reminders screen explains it and, if
  Android no longer shows the dialog, opens the system settings). `SCHEDULE_EXACT_ALARM` is optional: with it reminders
  fire at the exact minute; without it the app falls back to inexact alarms that can be a few minutes late, and the
  card says so. `RECEIVE_BOOT_COMPLETED` rebuilds alarms after a reboot.
- **Channels:** created at start-up in `NotificationChannels`: `reminders`, `office_schedule`, `subscription_renewals`,
  `special_days`.
- **Other alarm types follow the same pattern** (a pure planner, ONE self-chaining alarm, a per-phone setting, shown-once
  keys): office notes (`OfficeAlarmScheduler`), subscription renewals (`RenewalAlarmScheduler`) and special days
  (`DateAlarmScheduler`, in `DateNotifications.kt`). Each has its own request code and receiver.
- **Safety net:** `AlarmRepairWorker` (WorkManager, every 12 hours) re-plans every alarm from the local database, so an
  alarm dropped by a phone maker's battery saver comes back within hours. Alarms stay the thing that fires on the
  minute; WorkManager cannot be exact, so it only repairs them.

Time zones: repeating reminders repeat on the calendar in the device's current zone (09:00 stays 09:00 across daylight
saving), always computed from the original anchor so month-ends do not drift. Limitation: if you travel across zones,
the series keeps the wall-clock time it had when it was last advanced.

## UI conventions added in tasks 39-53

- **No emoji anywhere.** `domain/text/EmojiGuard` detects and strips emoji. Every screen imports the wrapper
  `ui/components/EmojiFreeTextField.kt` (an `OutlinedTextField`) instead of the Material one, and backup restore strips emoji
  in `RowReader.str`. Unit-tested only; adb cannot type emoji.
- **Custom category.** `CategoryDropdown` (`ui/components/FormFields.kt`) offers the built-in keys plus "Custom"; the value is
  stored as `other|text` (`domain/text/CustomCategory`).
- **Tab navigation.** `navigation/TabNavigation.kt` decides what a tap on a bottom tab does (open its default view, scroll Home to
  the top, or return to the tab's first screen).
- **Delete icons.** `ui/components/DeleteIconButton.kt` asks "Are you sure?"; shared items then go through the partner-approval gate.
- **Sync indicator.** `ui/components/SyncStatusBar.kt`: a green dot (synced), blinking orange dot (syncing), blinking red hexagon
  with a white ! (error) or a Wi-Fi-off icon (offline), each with an accessible description. **Sync now** (More tab,
  `core/sync/SyncNow.kt`) restarts the connection, waits for the server and shows the last synced time.
- **Period entry.** A new past period starts as one day; "Add next day" in the form adds one day at a time, each with its
  own flow. History cards have no add button. `CycleDisplaySettings` / `SharedPrefsCycleDisplaySettings` are unused (kept).

## Testing
- JVM unit tests: domain rules, mapping/diff logic, repository behaviour against fakes, ViewModel logic with a test
  dispatcher, session assembly, notification planners, backup file handling.
- Firestore rules tests against the local emulator (`rules-tests/`), run serially (they share one emulator database).
- Instrumented test (`androidTest`): the Room migration chain, see above.
- Live checks on two emulators with two accounts; results are recorded in `TEST_STATUS.md`.

## Accessibility and appearance
Light and dark themes (checked on the main screens), content descriptions on every icon that acts as a button
(decorative icons next to text are left silent on purpose), tap targets of at least 48 dp, and a layout that survives the
largest system text size: the bottom tabs cap their own text scale, segmented-button labels stay on one line
(`ui/components/LargeTextSupport.kt`) and the calendar's day cells grow instead of wrapping digits. A themed
(monochrome) launcher icon is provided.

## Deliberate decisions
- **No pagination.** Each collection is mirrored whole into Room by one live listener. That is how a deletion on the other
  phone is noticed ("confirmed by the server and no longer in the list"), so limiting a query would make old items look
  deleted. For two people the data is small (the free plan allows 50,000 reads a day), and the lists already render
  lazily (`LazyColumn`).
- **SharedPreferences, not DataStore, for the few per-phone switches** (reminder on/off, how many days before). They are
  read synchronously from alarm receivers and schedulers; moving them would mean rewriting that code for no visible
  benefit, and SharedPreferences is not deprecated for small flags. DataStore can be added later if the settings grow.
- **Exact alarms, not WorkManager, show the reminders** (see Notifications).
