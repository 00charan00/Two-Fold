# Floralis integration plan (approved 2026-12-31, step 0 done)

Bring the period/health features of **Floralis** (https://github.com/00charan00/Floralis) into Two Fold.
Read `CLAUDE.md` first (Two Fold rules), then this file. Floralis's own `CLAUDE.md` describes its code.

**Progress: 96% (steps 0-12 done; next is step 13; all rules so far are published).** Update the Status column below in every commit, and report with the usual table.

## Ground rules

- **Do NOT modify the Floralis repo.** A read-only clone may exist at `C:\Users\chara\floralis-readonly\Floralis`; if not, clone it
  into a NEW empty folder outside this project (`git clone https://github.com/00charan00/Floralis.git`). Never run its scripts.
- Reuse Floralis's **domain logic and tests** (pure Kotlin: `domain/cycle`, `domain/health/Bmi`, `domain/Dates`, `domain/insights`,
  and the lock timing `security/LockPolicy`, plus the backup encryption idea). Copy with a package rename to `com.twofold.app...`.
  Rebuild Floralis's storage as Two Fold's pattern (Room + Firestore sync, rules, tests); do not copy its offline-only JSON files.
  Floralis screens use hard-coded text: move every string into `strings.xml`. Adapt to Two Fold's theme (rose, dark mode, large text).
- Keep all existing Two Fold features and data working. Existing users lack the new profile fields: never block them.
- Every step: build + lint + all unit tests + rules tests (+ instrumented tests where relevant), install over the current build on
  BOTH emulators, commit and push with **no co-author line**, update `PROJECT_PLAN.md`, `TEST_STATUS.md`, this file and `CLAUDE.md`,
  then report: what was done, the table below with status and %, what the user must do, and ask to continue.
- Version traps: Two Fold must stay on **Kotlin 2.4.0** (Hilt); Floralis is on 2.5.0 (plain Kotlin is fine). kotlinx-serialization is
  held at 1.7.3 here (Room test helper crashed on it); step 0 must test adding any new library before relying on it.
- Test accounts (never write passwords in the repo): **tests1@mailnesia.com = Sharu = the GIRL (emulator 5554)**,
  **testc1@mailnesia.com = the BOY (emulator 5556)**. Passwords are in the assistant's private memory.
  `connectedDebugAndroidTest` uninstalls the app and signs that emulator out: run it with `ANDROID_SERIAL` on an emulator you can re-sign-in.

## Decisions made by the user

| Topic | Decision |
|---|---|
| Gender | Girl or Boy only. **Locked after signup.** Stored on the shared members record (the users record is private to each person). |
| Signup / first login | Ask gender, birthday, commitment date. Commitment date -> existing "Together since" (pre-filled if already set; confirm). Birthday -> shared special day. Existing users get a "Finish your profile" card and are not blocked. |
| Period data | Shared with the partner, **only the Girl writes**. |
| Weight, height, BMI, medications, "taken" log | A feature for **both** partners: each logs their own, the other can see them, **only the creator edits**. Reminders ring only on the owner's phone. |
| Insights and yearly report | Cycle/period trends only, shown to **both** (calculated, nobody edits). |
| Safe days | Off by default, **her only**, always with the disclaimer "estimate only, not contraception, no STI protection". |
| Push / "Remind her to log" | **Dropped** (no push, no Blaze, no Cloud Functions). |
| Widgets | **Dropped** (all of them). |
| Backup and restore | **App-wide** (all Two Fold data incl. the new health data): automatic backup to a chosen folder (background job), manual backup with optional password encryption, preview before restore. Existing backup files must still restore. |
| Lock (PIN/biometric) | **Nothing locked until the last step**, then ask the user what to lock. |
| Navigation | Explore tab = hub with two cards (Places, Watchlist). Watchlist leaves the bottom bar. New **Health** tab (Period, Weight, Medication) takes its slot. Bottom bar: Home, Planner, Explore, Health, More. |
| Combined calendar | Red drop on period days (outlined for predicted) and each person's Office/Home/Off per day. |
| Home | New card layout (below), with subtle romantic animations that respect the phone's animation setting. |
| NOT brought over | Moods and symptoms (incl. mood widget/reminders, calendar symptom dots, mood/symptom insights), PNG sharing/export, pregnancy and safer-sex page. |

## Who can read and write what (enforce in `firestore.rules`, with rules tests)

| Data | Read | Write |
|---|---|---|
| Periods, daily flow, her usual cycle length | both partners | only her (gender Girl) |
| Weight, height, BMI | both | only its owner |
| Medications and "taken" log | both | only its owner |
| Insights, yearly report, predictions, phases | both (calculated on each phone) | nobody |
| Safe days | only her | n/a |
| Each person's own settings | only that person | only that person |

Honest limits to put in SECURITY.md: Firestore data is encrypted by Google but not end-to-end encrypted; the local Room copy is not
encrypted; anything derived from shared data can be recomputed by whoever can read it.

## Steps and weights (total 100%)

| # | Step | Weight | Status | User does |
|---|---|---|---|---|
| 0 | Foundations: port Floralis logic and tests (no moods/symptoms); test that any new libraries fit | 8% | **Done** (build, lint, 791 unit tests pass; no screens, nothing to see on a phone) | Nothing |
| 1 | Profile at signup: gender (locked), birthday, commitment date; "Finish your profile" for existing users; rules + tests | 8% | **Done in code** (808 unit, 316 rules tests; saving not yet seen on a phone until rules are published) | Publish rules |
| 2 | Data and privacy rules, Room v18: periods, health records, ownership rules, rules tests | 11% | **Done in code** (845 unit, 342 rules, 11 phone tests; syncing not seen until rules are published) | Publish rules |
| 3 | Explore hub (Places + Watchlist cards) and the new Health tab slot | 3% | **Done** (seen on 5556) | Nothing |
| 4 | Period area, girl: Period started/ended, daily flow (none, spotting, light, medium, heavy), editable history | 9% | **Done** (seen on both emulators) | Nothing |
| 5 | Cycle calendar: logged + predicted periods, estimated ovulation, phases; predictions with confidence; safe days (hers, off by default) | 9% | To do | Nothing |
| 6 | Weight, BMI, height, medication for both partners (Mine / Partner's), monthly weigh-in and medication reminders, taken log | 10% | To do | Nothing |
| 7 | Insights and yearly report (cycle/period trends), shown to both | 5% | **Done** (seen on both emulators) | Nothing |
| 8 | Combined calendar: red drop on period days, Office/Home/Off per person per day | 7% | **Done** (seen on both emulators) | Nothing |
| 9 | Boy's view of her cycle (view-only, incl. insights) | 4% | **Done** (seen on his emulator) | Nothing |
| 10 | Home redesign and animations (layout below) | 9% | To do | A quick look |
| 11 | App-wide backup and restore (auto + manual, optional encryption) | 10% | To do | Pick a backup folder once |
| 12 | PIN and biometric lock: ASK the user what to lock, then build exactly that | 3% | To do | Say what to lock |
| 13 | Docs, final full check on both emulators (also the old item-21 leftovers: packing categories, expense notes, template editing, itinerary end time, Places two-phone, Open in Maps, Office week view, dark theme on dialogs/Places/Watchlist/Subscriptions, themed icon on a phone), and the leftover "Sync now" button (old plan item 23) | 4% | To do | Nothing |

## Step 0 notes (what was actually ported, and what later steps must know)

**Where it lives (all pure Kotlin, no Android types, package `com.twofold.app`):**

| Floralis | Two Fold |
|---|---|
| `data/models/Models.kt` (PeriodRecord, DailyFlow, Phase, HeightEntry, WeightEntry, Medication, MedicationLog) | `domain/model/Cycle.kt`: plain data classes, no `@Serializable` (Room/Firestore mapping comes in step 2) |
| `domain/cycle/CycleEngine`, `PeriodDays`, `CycleHistory`, `FertilityEstimator` | `domain/cycle/` (same names) |
| `FloralisRepository.validatePeriod` | `domain/cycle/PeriodValidation.kt` (pure, returns a `PeriodProblem`) |
| `domain/health/Bmi` | `domain/health/Bmi.kt` |
| `Notifier.nextMedicationTime` | `domain/health/MedicationSchedule.kt` |
| `domain/Dates` | `domain/Dates.kt` |
| `domain/insights/Insights`, `YearlyReport` | `domain/insights/` (cycle/period trends only) |
| `security/LockPolicy` | `security/LockPolicy.kt` (nothing uses it yet) |

**Deliberate differences from Floralis (so nobody "fixes" them back):**

- **Moods and symptoms are gone**, including `moodByPhase`, mood/symptom insights and the mood parts of the yearly report. `Insights` and `YearlyReport` now take a plain `List<PeriodRecord>` instead of Floralis's `AppData`, so both partners can run them on the same shared periods.
- **No user-facing English text in the domain.** Floralis put sentences in the logic (enum `label`s, `HistoryIssue.message`, `FertilityAssessment.explanation`, insight summaries, `DayEdit.error`). Two Fold keeps them as data: `HistoryIssue(type, date, otherDate, days)`, `PeriodProblem`, `PeriodDays.DayEditError`, `InsightNote`, `YearlyHighlight`, and enums without labels. **Steps 4, 5 and 7 must write each sentence in `strings.xml`** (with plurals) from those values. The safe-day wording rules in Floralis `CLAUDE.md` still apply: always the disclaimer "estimate only, not contraception, no STI protection", never worded as a diagnosis, and the "period is late" text may mention a pregnancy test but never says "you are pregnant". Floralis tested this on the English text; the step-5 string-resource test must check it again.
- `Bmi` takes a small `BmiProfile(dateOfBirth, heightCm, heightHistory)` instead of Floralis's whole `Profile` (each partner has their own height; the date of birth will come from the step-1 profile).
- `Medication.repeat` and `MedicationLog.status` are enums (`MedicationRepeat`, `MedicationStatus`) instead of strings.
- `Dates` lost `greeting` (Home has its own, and it had a hard-coded emoji); its formatters are functions taking a `Locale`, not fields frozen at start-up.
- `Range` was renamed `InsightRange`.
- Weight, height and medication rules were ported with the same logic; the weekly weight reminder is `Bmi.nextReminder` and the medication one is `MedicationSchedule.next`. Step 6 only has to schedule the alarms.

**Tests:** 113 new JVM tests in `app/src/test/java/com/twofold/app/{domain,security}` (CycleEngine 11, DailyFlow 11, PeriodDayEdit 17 incl. validation, PhaseCoverage 3, SafeDay 3, FertilityEstimator 20, Bmi 20, MedicationSchedule 7, Dates 3, Insights 6, YearlyReport 6, LockPolicy 6). Not ported on purpose: Floralis's repository/file-storage tests (`DailyFlowTest` repository parts, `StorageTest`), the PNG export tests, the Notifier/Settings tests and the widget tests, because those parts are dropped or rebuilt on Room/Firestore. **Backup tests (`BackupTest`, `BackupCompatTest`) are NOT ported yet: they belong to step 11** together with `BackupManager`.

**Libraries checked (2026-12-31) with a throwaway file that used them under Kotlin 2.4.0, then removed so the app does not ship unused code:**

| Library | Needed for | Result |
|---|---|---|
| `androidx.biometric:biometric:1.4.0` | step 12 lock | Compiles, dexes and passes lint. It pulls `androidx.fragment` 1.6.2 and `appcompat`. **`BiometricPrompt` needs a `FragmentActivity`, and Two Fold's `MainActivity` is a `ComponentActivity`: step 12 must change that (Floralis did the same) and re-run the instrumented tests.** |
| `androidx.documentfile:documentfile:1.1.0` | step 11 backup folder (SAF) | Compiles, dexes and passes lint. |
| `kotlinx-serialization` | not needed (the cycle code uses no JSON) | Stays at **1.7.3** with both libraries added (checked with `:app:dependencies`). Do not raise it. |
| Glance, DataStore | Floralis widgets / settings | **Not brought over** (widgets dropped; Two Fold already decided against DataStore). |
| WorkManager 2.12.0 | step 11 automatic backup | Already in Two Fold (same version). |
| AES-256-GCM / PBKDF2 / SHA-256 | step 11 backup encryption | Plain `javax.crypto` and `java.security`, no library. |

To add them in the step that needs them: `biometric = "1.4.0"`, `documentfile = "1.1.0"` in `gradle/libs.versions.toml` and `implementation(...)` in `app/build.gradle.kts`.

## Step 1 notes (profile: gender, birthday, commitment date)

**Stored (all optional, so old accounts keep working):** `users/{uid}.gender` (`GIRL`/`BOY`, write-once), `.birthday`, `.commitmentDate` (`YYYY-MM-DD`); `members/{uid}.gender` (write-once, must equal the profile's). The partner can read only the member copy. See `FIRESTORE_SCHEMA.md` and `SECURITY.md`. 16 new rules tests in `rules-tests/tests/profile.test.js` (lock, invalid values, mismatch between profile and member, partner cannot write, joiner and creator paths).

**Code:** `domain/model/AboutYou.kt` (`Gender`, `AboutYou`, `AboutYouValidation`: gender and birthday required at signup, birthday 13-120 years ago, commitment date not in the future or before the birthday, a saved gender never changes), `AboutYouSharing.kt` (pure plan of what to publish), `UserProfile.about`, `Member.gender`; `FirestoreCoupleRepository` (`createProfile(.., about)`, `saveAbout`, member document gets the gender at create/join); `data/couple/AboutYouApplier.kt` (once paired: publishes the birthday as `importantDates/birthday_<uid>` and the commitment date as `together_since` only if there is none, checking the server first so a partner's record is never overwritten; retried while offline); `ImportantDateRepository.setBirthday`; UI `feature/profile/` (`AboutYouFields`, sign-up screen, `FinishProfileCard` + dialog on Home for anyone without gender and birthday; the dialog pre-fills the couple's existing "Together since" so the person confirms it).

**Decisions I made (change if you disagree):** gender and birthday are required at sign-up, the commitment date is optional; the Home card disappears once gender and birthday are saved; nobody can change their gender afterwards (the server refuses it); the minimum age is 13; the birthday record title is "<name>'s birthday"; anyone paired can already edit the shared birthday record from Special days, but changing it there does not change the private profile birthday.

**Not done / for later:** a place to correct the profile birthday or commitment date after the card is gone (the Special days screen edits the shared records instead); a ViewModel test for `FinishProfileViewModel` (it needs a large fake of the couple repository). Live check still to do after publishing the rules: sign up a new account with gender, birthday and date; join and see the partner's gender arrive; finish the profile of testc1 and Sharu and see the birthdays on both Homes.

## Step 2 notes (periods and health data)

**Collections** (under `couples/{id}`; exact fields and limits in `FIRESTORE_SCHEMA.md`): `periods`, `cycleSettings/{uid}`, `weights`, `heights`, `medications`, `medicationLogs/{medicationId}_{date}`. Both partners read; only the owner writes and deletes; `periods` and `cycleSettings` also need the writer's member record to say GIRL. Rules in `firestore.rules` (section "periods and health records"), 26 tests in `rules-tests/tests/health.test.js`; a mutation check (making the Girl test always true) made exactly the expected 3 tests fail, so the tests do bite.

**Code:** Room v18 (`data/local/CycleEntities.kt`, `CycleDaos.kt`, `MIGRATION_17_18`, checked line by line against `18.json`, and run for real by the new `MigrationTest.upgradingFromVersion17_...`); `data/cycle/` (`CycleMapping` incl. the `date=FLOW;...` codec, `CycleRemote`, `FirestoreCycleSync` (six sync modules), `PeriodRepositoryImpl`, `HealthRepositoryImpl`); domain `model/Health.kt` (`Owned<T>`, `CycleSettings`, `HealthValidation`, `HealthException`) and `repository/CycleRepositories.kt` (`PeriodRepository`, `HealthRepository`, `MedicationDraft`). Backup: six new tables (23 in all), a number reader for kg/cm, restore only brings back the person's own records. All registered through the existing Hilt multibindings (sync modules, pending-change counters).

**Behaviour decisions:** deletes of these records never need the partner's approval (they are personal records); a medication delete removes its taken log first; `PeriodRepository.replaceWith` is what the day-by-day editor (`PeriodDays.setDay`, which can split or join periods) will call in step 4; heights are one per person per day; `ownerUid` of a stored record is never replaced by the editor.

**Honest gaps:** no screen uses any of this yet (steps 3-8). `dailyFlow` keys and values cannot be checked by the rules (only its size), so the app is the only validator there. `PeriodRepositoryImpl.writer()` waits at most 3 s for the session and refuses the write if it is not Paired by then (a friendly "not allowed" error, never a hang). Insights, predictions and safe days are never stored.

## Step 3 notes (navigation)

Bottom bar is now **Home, Planner, Explore, Health, More** (`navigation/TopLevelDestination.kt`; Watchlist is no longer a tab). Explore is a hub (`feature/explore/ExploreScreen.kt`, two `ModuleCard`s like the Planner; `ModuleCard` is now `internal` in `feature/planner`). Routes in `TwoFoldApp.kt`: `explore/hub` (start), `explore/places`, `explore/place?...`, `explore/watchlist`, `explore/watchlist/item?...`; the old `watchlist/*` routes are gone and Home's Watchlist card goes to `explore/watchlist`. Places and Watchlist screens got a back arrow (`onBack`). The Health tab is an honest "being built" page (`feature/health/HealthScreen.kt`): no buttons, no data. Steps 4-9 replace it; for the girl/boy split, `Member.gender` (step 1) is what to branch on. Also fixed a step 2 gap: the backup preview now has friendly names for the six new tables, and `BackupLabelsTest` stops a future table from showing as "Other records".

## Step 4 notes (the period area)

**What it is:** the Health tab now depends on who you are (`feature/health/HealthViewModel`, from the gender on the shared member record): a **Girl** gets the period area (`feature/health/period/`: `PeriodScreen`, `PeriodViewModel`, `PeriodEditDialog`), a **Boy** gets "Her cycle is coming here" (step 9 replaces it), and someone who has not chosen yet is pointed to "Finish your profile". The period area has: a status card (day N of the period in progress, or the last start), "Period started today" / "Period ended today", today's flow chips (None, Spotting, Light, Medium, Heavy) while a period covers today, a History list (newest first, range, length, flow only if one was recorded), "Add a past period", and an edit dialog (first day, last day or "still in progress", notes, the flow of every day with a Not-recorded choice, delete with a confirm).

**Logic reused, not re-invented:** `PeriodDays.setDay` / `endedOn` / `withFlow` / `pruned` (the one period-day rule), `PeriodValidation`, `CycleEngine.isOngoing`. The pure screen state is `buildPeriodState` (tested). Everything goes through `PeriodRepository` (so only a Girl can write and nothing in the future can be saved: a new repository check, because the rules cannot see "today").

**Decisions:** a period still open after 14 days is not treated as running; a warning points to History to give it a last day. A closed period that includes today still shows the flow chips. The headline flow shown in History is only displayed once some day's flow was recorded (otherwise the default "Medium" would look like data). Predictions, phases, fertile or safe days are NOT here: they are step 5.

**Seen (2026-12-31):** Sharu (Medium_Phone AVD) started a period, picked Light then Heavy, ended it, added an overlapping past period (refused inside the dialog), added 1-5 Dec (picked with the date pickers), deleted it with the confirmation, restarted the app (flow remembered), and used it at 200% text size; testc1's phone received the period (checked in his database: owner = Sharu's uid, 31 Dec to 31 Dec, HEAVY, confirmed by the server) and shows his own Health page. NOT seen: the boy actually being refused on a phone (there is no button for him; the rules tests and `PeriodViewModelTest` cover it), a period still open for more than 14 days.

## Step 5 notes (the cycle calendar)

**What it is:** on the Health tab, the girl gets a **Period | Calendar** switch (`feature/health/HealthScreen.kt`). The Calendar (`feature/health/calendar/`: `CycleCalendarScreen`, `CycleCalendarViewModel`, `DayCell`, `CycleCalendarLabels`) is a month grid with month arrows: logged period days are filled (stronger for heavier flow), expected period days are outlined (an estimate), the estimated ovulation day is gold, today has a ring, and each day has a **thin bar** under it for the phase (menstrual, follicular, ovulation, luteal; never a fill). Out-of-month days are dimmed. A legend explains every mark. Below: a "Next period (estimate)" card (date or range, days until, "based on a usual cycle of N days" or on her history, confidence Low/Medium/High, today's phase) and a **Safe days** card. Tapping a day opens a dialog: log that day's flow (None, Spotting, Light, Medium, Heavy) or "Not a period day"; estimated days say so in words.

**Logic:** `domain/cycle/CycleCalendar.kt` (pure, 23 tests) builds the month from the ported `CycleEngine`, `PeriodDays` and `FertilityEstimator`. Predictions are never saved as records. Editing a day goes through `PeriodRepository.recordDay` (`feature/health/period/PeriodDayEditing.kt`, shared with the Period screen), so the one period-day rule and the no-future-dates check apply here too.

**Safe days:** OFF by default, hers only, switched on per account on this phone (`SharedPrefsCycleDisplaySettings`, device-local, not synced, not in the backup). Switching on first shows a confirmation ("Pregnancy is still possible on any day. They are not contraception and give no protection from STIs."). The disclaimer "Estimate only. Not contraception. No protection from STIs." is always on the card. With too little history it shows the reason ("Log at least 3 full cycles to see these estimates.") instead of dots; a late period shows a note that a pregnancy test may help. `SafeDayWordingTest` reads `strings.xml` and fails if the disclaimer changes or a diagnosis or guarantee word appears. No rules change.

**Seen (2026-12-31, Sharu's phone):** month grid, today ring, day dialog (flow chips + "Not a period day"; estimated days explain themselves), next-period card with a single date, ovulation and phase bars, safe-days switch, confirmation dialog, the "log at least 3 cycles" reason, and screen-reader descriptions. Found and fixed: grey bars on out-of-month days (transparent colour dimmed to black), and "28 Jan to 28 Jan" for a one-day period. NOT seen: the safe-day dots with a real 3-cycle history (only unit-tested), 200% text size on this screen, a boy being refused (no button exists for him).

## Step 6 notes (weight, height, BMI, medication)

**What it is:** the Health tab now has the same switch for both partners: the girl gets **Period | Calendar | Body | Meds**, the boy gets **Her cycle | Body | Meds** (`feature/health/HealthScreen.kt`, a generic `Sections` switch). **Body** (`feature/health/body/`): each person logs weight (date + kg, edit, delete) and height (counts from a date; earlier weights keep the height they were measured with, same day replaces); the summary shows latest weight, BMI (one decimal), the WHO international category, the Asian-adult action point **separately**, change since about a month ago and since the first entry, and when the next weigh-in is due; BMI words follow `Bmi.result` (no birthday = flagged as a guess, under 20 = number only). A **Mine | <partner>'s** switch lets each see the other's records **view-only** (no buttons; the rules refuse writes anyway). **Meds** (`feature/health/meds/`): add / edit / delete a medication (name, dose, time, every day / every week / just once, first and last day, notes); each medication due today has **Taken | Skipped** chips (tap the chosen one again to clear), stored through `HealthRepository.setTaken`; the partner sees "Today: taken at 19:42 / skipped / not recorded yet". Birthday for BMI comes from the shared `birthday_<uid>` special day.

**Reminders (owner's phone only):** `domain/HealthReminders.kt` (`HealthReminderPlanner`, pure, 10 tests) + `data/notifications/HealthNotifications.kt` (store, notifier, ONE self-chaining alarm with request code 7004, receiver in the manifest, coordinator started in `TwoFoldApplication`, channel `health`, also rebuilt by `RescheduleReceiver` and `AlarmRepairWorker`). A dose rings at its time on its due days, once, only if that day's answer is not recorded, up to 3 h late; a weigh-in rings at 09:00 a month after the last weight, then weekly until one is logged; nobody who never logged a weight is nagged. The scheduler reads only the signed-in person's own records (`ActiveSpaceStore.current().uid`), so the partner's phone never rings for them. Notifications use private lock-screen visibility. Two per-phone switches (`HealthReminderStore`, SharedPreferences, default on) are on the Body and Meds screens.

**Not done on purpose:** deleting a height (the repository interface has no id for it; adding the same day corrects it), graphs (step 7), an "I took it" button inside the notification, a reminder to the partner. No rules change.

## Step 7 notes (insights and yearly report)

`feature/health/insights/` (`InsightsScreen`, `InsightsViewModel` with pure `buildInsightsState`, 3 tests). A "Stats" section on the Health tab for BOTH partners (it reads the shared period records; nothing can be edited). Two modes: Trends (range chips 1 month to All; notes from `InsightsCalculator`; average/shortest/longest; bar charts for cycle length, period length, periods per month; flow of each period) and Year (year chips, `YearlyReport` highlights, 12-month bar chart). Charts are drawn on a canvas with a text description under each (screen-reader friendly, works at large text). Ties never name a winner (`YearlyReportTieTest`). All sentences are in `strings.xml` (days and periods use plurals). Weight is not charted (Body already shows change since last month). Not seen: charts with 3+ real cycles (only one period is logged on the test account), 200% text on this screen. No rules change.

## Step 8 notes (combined calendar)

`CalendarSource` gained `PERIOD` and `OFFICE` (so two more filter chips). `HomeCalendarLogic.events` takes the periods, who owns them (`periodOwnerIsMe`: true on the Girl's phone, false on the Boy's, null = unknown = nothing drawn), the usual period length, today and the `OfficeBoard`. Period: one entry per day of each logged period (`PeriodDays.bounds`, the same rule as everywhere), an open period stops at today; predictions are NOT drawn. Office: an entry per person per day for Office, Home and a one-day Off; usual days off, holidays and leave are not repeated (holidays and leave already have entries). Month cell: a red drop for a period day and a small letter chip (O, H, dash) in the person's colour; the dots stay for everything else; cells are top-aligned now so rows line up. Day list: "Period day" and "<name>: Office". `HomeCalendarViewModel` now also reads `PeriodRepository` and the session (gender). Tests: `HomeCalendarPeriodOfficeTest` (4). Not seen: the Office line in the day list on a normal working day, 200% text in the cells (chips are fixed 8sp), a predicted-period marker (left out on purpose). No rules change.

## Step 9 notes (his view of her cycle)

His "Her cycle" section is now `CycleCalendarScreen(readOnly = true)`: the same month grid, phase bars, "Next period (estimate)" card and day dialog as hers, but the day dialog has no flow chips or remove button, the safe-days card is not shown, and safe-day marks are forced off (safe days are hers alone, a local per-account setting; `readOnly` overrides it). A view-only line says so. Insights reach him through the Stats section (step 7). The old "coming soon" strings were removed. The "gets better as you log" wording was made neutral because both partners read it. Rules already stop him from writing periods (step 2 tests). Not seen: his phone with a longer history, 200% text. No rules change.

## Step 10 notes (Home redesign)

Home order now: Hero (greeting, names, date, together line, soft floating hearts) / Today strip (both people's office status; her cycle: period day or phase, next period estimate; a pulsing drop on a period day) / Finish-profile card / Love notes / delete requests / Coming up (next 14 days, merged: reminders incl. overdue, special days, trips, renewals, leave; pure `ComingUpLogic`) / This week (7 days: drop, O/H chips, dot for other things; reads `HomeCalendarViewModel`) / For you (own doses not yet answered today, weigh-in due; hidden when empty) / Quick add (Reminder, Place, Log period for her) / collapsible "Planner at a glance" (the old cards: calendar card, special days, reminders, trips, bucket, office, watchlist, subscriptions) / collapsible "Recently added". Both groups start folded and remember their state. New: `feature/home/HomeSections.kt`, `HomeTodayViewModel` (pure `buildHomeToday`), `domain/model/ComingUp.kt`, `ui/components/HomeMotion.kt` (`Entrance` stagger, `FloatingHearts`, `rememberPulse`; all skipped when system animations are off, same check as `CelebrationOverlay`). Differences from the approved layout: the love note and the cycle are NOT side by side (the love-note card has buttons and a long note, so it stayed full width; the cycle sits in the Today strip), and the love-note heart beat was not added (the existing heart shower stays). Tests: `ComingUpLogicTest` (5), `BuildHomeTodayTest` (3). Not seen: a boy's "For you", the Place and Log-period quick buttons (the Reminder one opens the new-reminder form), 200% text, animations switched off. No rules change.

## Step 11 notes (backup and restore)

The health tables were already in the backup since step 2. Added now (all in `BACKUP_FORMAT.md`): a SHA-256 `checksum` of the records in every file (`BackupChecksum`, files without one still open); optional password protection, AES-256-GCM with a PBKDF2-SHA-256 key (`BackupCrypto`, `data/backup/BackupSecurity.kt`), asked when saving ("Save with password" / "Save without a password") and when opening a protected file (wrong password said plainly); automatic backups (`data/backup/AutoBackup.kt`: `AutoBackupStore` per phone, `SecretBox` keeps the auto-backup password encrypted with an Android Keystore key, `AutoBackupRunner` writes `twofold-auto-YYYY-MM-DD[-encrypted].json` through `DocumentsContract` into the folder the person picked, never overwrites, keeps the newest 7 of its own files only, `AutoBackupWorker` daily or weekly via WorkManager, applied at start in `TwoFoldApplication`), and an "Automatic backup" card on More (`feature/more/AutoBackupSection.kt`, `PasswordDialog.kt`). A lost Keystore password makes the job stop with a message instead of writing an unprotected file. The planned documentfile dependency was NOT needed (plain `DocumentsContract`), so no new library. Tests: `BackupSecurityTest` (9).

Fixed on the way (seen live): `RootViewModel` shared the session with `WhileSubscribed(5_000)`, so coming back from any other screen (a file picker) after 5 s restarted the session at Loading, rebuilt the app shell, dropped the person on Home and lost the picker result. It is now `Eagerly`. Also: Home "Today" and the week strip now move on at midnight (minute ticker), "1 days" in the together line is now proper singular/plural, and the restore preview shows the local day a backup was made.

Not seen: saving a manual backup with a password through the save picker (same code path as the automatic one, which was seen), the weekly setting firing, pruning after 7 files (unit-tested), a restore that actually adds records from an encrypted file. No rules change.

## Step 12 notes (app lock)

The user chose: the phone's own PIN or fingerprint, for the whole app. Built as a per-phone switch on More (off by default) using `BiometricPrompt` with `BIOMETRIC_STRONG or DEVICE_CREDENTIAL`, so no separate app PIN exists. `androidx.biometric:biometric:1.4.0` was added (the first new library of the whole integration) and `MainActivity` is now a `FragmentActivity`. Locks at cold start and after more than 60 s away (`LockPolicy`, grace 60 s); a cover (`AppLockGate`) hides the app, keeps its place underneath, swallows touches and is skipped by screen readers; the prompt reappears when the app is brought back while locked, but not right after the person pressed Cancel (an "Unlock" button asks again). Needs the screen lock to turn on or off; if the phone's lock is removed the app lock switches itself off. `FLAG_SECURE` while on (no screenshots, blank recents). Details in `SECURITY.md` "App lock". Not done on purpose: a separate app PIN, locking only parts of the app, protecting the local database file. Not seen: a real fingerprint (the emulators only have a PIN), a lock after the grace time with the final build, 200% text on the lock screen, turning the lock off.

## What each step involves

0. (DONE, see the notes above.) Copy `CycleEngine`, `PeriodDays`, `CycleHistory`, `FertilityEstimator`, `Bmi`, `Dates`, `Insights`, `YearlyReport` (mood/symptom parts removed),
   `LockPolicy` and their tests (`CycleEngineTest`, `DailyFlowTest`, `PeriodDayEditTest`, `FertilityEstimatorTest`, `SafeDayTest`,
   `PhaseCoverageTest`, `BmiTest`, `DatesTest`, `LockPolicyTest`, adjusted `ExportAndInsightsTest`/`YearlyReportTieTest`, backup tests) into
   Two Fold, renamed. Needs only these models: PeriodRecord, DailyFlow, Phase, WeightEntry, HeightEntry, Medication, MedicationLog.
1. (DONE in code, see the notes above.) Users record gets gender/birthday/commitment date; the members record gets gender (so the partner's phone knows which tab to show);
   gender settable once. Signup "About you" step after the name; existing-user card; commitment date written to `together_since` and birthday to a
   shared special day once paired.
2. (DONE in code, see the notes above.) New synced collections with an `ownerUid`; rules per the table above (periods: owner AND gender Girl; health: owner); Room v18 with a real
   migration checked against the exported schema; sync, repositories, backup tables, rules tests that try to break each rule.
3. (DONE, see the notes above.) Explore becomes a two-card hub like the Planner hub; update every route that pointed at the Watchlist tab (Home card, calendar, deep links);
   placeholder Health tab; check five tab names at 200% text size.
4. (DONE, see the notes above.) 5. Girl's Period area and cycle calendar using Floralis's single "period-day rule" (`PeriodDays.bounds`) everywhere; phases as thin bars,
   never cell fills (see Floralis CLAUDE.md invariants); estimates always labelled as estimates; predictions never saved as records.
6. Each person logs own weight/height/medications; "Mine | Partner's" switch; reminders only on the owner's phone (alarm pattern as in
   `data/notifications/`).
7. Charts and the yearly summary; ties never name a winner.
8. Extend `HomeCalendarLogic` (new `CalendarSource` values) with period drops and the Office board status per person per day; keep large text working.
9. Her cycle read-only for the boy.
10. Home layout (approved): Hero (names, date, together counter, soft floating hearts) / Today strip (both people's office status, cycle day and phase,
   next period) / Love note + Cycle card side by side / "Coming up" merged list (reminders, special days, trips, renewals, leave for 14 days) /
   week strip of our calendar with drops and office marks / "For you" (medication due, weigh-in due) / Quick actions (+Reminder, +Place, Log period) /
   Planner at a glance + Recently added (collapsible). Animations: staggered fade/slide in, slow floating hearts, love-note heart beat, drop pulse
   when her period is today; all off when system animations are off. Existing Home content stays reachable.
11. Extend the existing app backup (`data/backup/`, `BACKUP_FORMAT.md`): new tables, automatic backup by WorkManager to a SAF folder, optional
   AES-256-GCM encryption (Floralis `BackupManager` idea), checksum, preview, never overwrite; other people's records skipped on restore.
12. Ask what to lock first. Floralis `LockPolicy`, PIN hashing and biometric prompt are the starting point; remember FLAG_SECURE and the lock grace rules.
13. Update README/ARCHITECTURE/SECURITY/FIRESTORE_SCHEMA/BACKUP_FORMAT/TEST_STATUS, add "Sync now", then the full two-emulator check including a real
   girl/boy privacy check (boy cannot write her data; strangers cannot read).

## Old plan items still open

`PROJECT_PLAN.md` is at 97% with item 21 leftovers and item 23 ("Sync now" + final check) open; they are folded into step 13 above.
