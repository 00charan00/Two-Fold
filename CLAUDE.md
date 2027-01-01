# Two Fold — handoff for a new session

Read this first. It is the source of truth for **what is done, what is next, and how to work here**.
Design details live in README.md, ARCHITECTURE.md, SECURITY.md, FIRESTORE_SCHEMA.md (keep them in sync with the code).

> **READ `SPEC_CHECKLIST.md` too.** It condenses the user's full original specification into a per-module checklist with
> DONE/TODO status and the agreed order of work (Group A fixes, B new modules, C quality). Earlier sessions called modules
> "complete" while spec items were missing; never do that. Update its Status column with every commit.

## The product (from the original spec)
Native Android app (Kotlin, Compose, Material 3, MVVM, Hilt, Room, Firebase Auth + Firestore) for **exactly two partners**
sharing one private space. Seven modules: Reminders, Bucket List & Wishlist, Travel Planner, Office Schedule & Leave,
Places Explorer, Movie/Entertainment Watchlist, Subscription Tracker, plus a shared Home dashboard and JSON backup/restore.

**Hard constraints (never violate):** Firebase Spark plan only (Auth + Firestore); no Cloud Functions, no Storage,
no image storage of any kind, no paid APIs, no custom backend; **no Google Calendar or any external calendar
integration** (Office Schedule is fully manual); no analytics/ads SDKs; no placeholder buttons or fake data presented as
working; security enforced by Firestore rules, not by hiding UI. Package: `com.twofold.app`. minSdk 31, targetSdk 37.

## How to work with this user (important)
- **AFTER COMPLETING EACH ITEM, ALWAYS REPORT IN THIS FORMAT (user's standing request, 2026-12-31):** (1) what you did, in plain words; (2) the FULL
  table from `PROJECT_PLAN.md` with updated Status and the done / to-do totals in %; (3) exactly what the user should do next (for example "publish
  `firestore.rules`" with the steps, or "nothing"); (4) ask whether to start the next item. Update `PROJECT_PLAN.md`, `TEST_STATUS.md` and this file in
  the same commit, then commit and push.
- The user is a **beginner**: "I don't know anything". Always give **step-by-step instructions** with what they should
  see after each step. Never assume Android Studio / Firebase / terminal knowledge.
- **Commit and push after each logical change** to https://github.com/00charan00/Two-Fold.git (branch `main`).
  **Never add Co-Authored-By lines** (or any co-author/"Generated with" trailer).
- Work **phase by phase**; keep the project building after each step. Report honestly (failures, skipped things,
  what was and was not verified). Do not claim device behaviour you did not observe.
- Do not edit files through shell commands (IDE buffers); use the IDE write/replace tools.
- Test accounts exist in the user's real Firebase project (made-up emails). Do not put credentials in the repo.

## Status

### Where we stopped (read this first)
- **UPDATE (2027-01-02, newest of all): TASKS 60-63 ARE DONE AND SEEN LIVE (273 of 273 points; 1080 unit tests, 393 rules tests, lint clean; Room is v24; the user published the rules).** What changed at the user's request: a schedule (`PatternPeriod`, `office_schedules`, `officeSchedules/{uid}_{startDate}`) now has a typed `endDate` (overlaps and >366 days refused; the refusal shows inside the dialog), each card has a labelled Delete (confirm), and the add dialog has "Copy my last schedule". The usual week is REMOVED (no `WeeklyPattern`, no `officePatterns` table; days no schedule covers stay blank, a leave over such days still skips Sat/Sun; the old Firestore doc is deleted once by `LegacyOfficePatternCleanup`; rules keep `officePatterns` delete-only) and so is "Free days together" (card, `sharedFreeDays`, Home's next free day). `OfficeRetention` + `OfficeRetentionCleanup` (`OfficeRepository.purgeExpired`, 30 s after opening and every 6 h): each phone deletes only its own schedules and one-day changes one calendar quarter after their quarter, and holidays, leave and allowances on 1 January two years after their year. Tests use `TestSchedules.kt` (`weeklyPeriod`) in place of the old usual week. The screen is still reached from the Office screen, now labelled "My schedule". Not seen on a phone: the cleanup deleting something (time must pass).
- **UPDATE (2027-01-01, newest of all): OFFICE TASKS 56, 57 AND 58 ARE ALL BUILT AND TESTED IN CODE (1068 unit tests, 394 rules tests, lint clean; Room is v23). THE USER MUST PUBLISH `firestore.rules` (holidays per person, leave kinds + half days, `leaveAllowances`, `officeSchedules`), then task 59 = live test on both emulators (install over the old v21 database first) + fixes + docs (README, ARCHITECTURE).** Task 58: `PatternPeriod`/`PatternSchedule`/`WeekLetters` in `domain/model/PatternSchedule.kt` (a quarter schedule = start date + 1 to 4 weeks + anchor week; the latest schedule started on or before a date applies, else the plain week); `OfficeBoard.scheduleOf/periodsOf` now drive status, leave counting and free days; `office_schedules` table + `officeSchedules/{uid}_{startDate}` collection (weeks stored as seven letters o/h/x); UI in `PatternScreen.kt` (section + `ScheduleDialog`). Earlier in the same run: Details of 56 and 57: a holiday's owner is its existing `createdBy` (no schema change, rules: only the creator edits/deletes, no partner approval); `leaves.part` (`full`/`first`/`second`, half day = one day = 0.5) and the new `leave_allowances/{uid}_{year}` collection (amounts are hundredths of a day; `LeaveAmount`, `LeaveAllowance`, `LeaveBalances` in `domain/model/LeaveAllowance.kt`; `OfficeBoard.balancesOf/applicableKinds/leaveOverBalance`; `LeaveScreen.kt` rewritten with year switcher, both balances, allowance and Earned-month dialogs); Room is now v22. NOT yet seen on a phone. The original request: Half day = one single day, first or second half (option A); Earned amounts can be decimals (up to 2 decimals). Decided: Earned is credited at the END of each month; NO type has an opening balance (Earned starts at 0 each January and the person enters the days earned for each month (decimals ok), so it grows by those numbers; other types are typed by hand each year); every leave type has an on/off switch (Annual, Casual, Sick start on; Bereavement, Earned start off). What the user asked: holidays per person (they work at different offices); leave types Annual, Casual, Sick, Bereavement, Earned with a typed allowance per calendar year (no carry-over, over-balance only warns, balance goes down when leave is applied, half-day leave allowed, both people's balances shown to both, Earned adds up every month and only some offices have it); a usual week given every quarter that can alternate (one week 3 days, next week 2). Tasks 56 (holidays, Room v22), 57 (leave balance, v23), 58 (rotating quarterly week, v24), 59 (test + fixes + docs); the user publishes `firestore.rules` once after 58.
- **UPDATE (2027-01-01, newest of all): App visits (user's extra request, More tab, task 55 in `PROJECT_PLAN.md`) is DONE and seen live on both emulators; the user published `firestore.rules`.** One bug was found and fixed during the live check: a cold start's very first foreground event raced the session restore, so `holder.space` was still null and the visit was silently dropped (the single most common case). Fixed in `AppVisitRepositoryImpl.logVisit()` (waits up to 8s for the session, `SESSION_WAIT_MS`). Mutual, always-on, no setting to disable: both partners see "`<partner>`'s app activity" (today's timestamps + a count) in the More tab. Every app foreground (even brief) logs a row; each phone purges its own entries once they are outside the retention window (kept through the end of the next calendar day after creation — the Monday example the user gave was the general rule, not a special case). Code: `domain/model/AppVisit.kt` (`AppVisitLogic`), `domain/repository/AppVisitRepository.kt`, `data/local/AppVisitEntity.kt` (Room v21), `data/appvisits/` (mapping, remote, sync via `mirrorCollection`, repository impl, `AppVisitCoordinator` — uses `ProcessLifecycleOwner`, new dependency `androidx.lifecycle:lifecycle-process`), `feature/more/AppVisitSection.kt`. Deliberately excluded from backup/restore (BACKUP_FORMAT.md "Limits"), since it is short-lived by design. 1004 unit tests, 373 rules tests, build + lint clean. Not seen: an entry actually expiring (needs a day to pass).
- **UPDATE (2027-01-01, newest): THE WHOLE PLAN IS DONE (238 of 238 points).** Task 54 (docs) and the item-21 leftovers are finished. Also changed at the user's request: a new past period starts as one day and the form has "Add next day" (`PeriodEditDialog.kt`); the history card no longer has that button; BUG-04 is ignored on purpose. Not seen on a phone: the new period form, emoji typing, orange/red sync indicators, real fingerprint, notification timing. The app has no sounds of its own; notification sounds come from the phone's channel settings.
- **UPDATE (2027-01-01, newest): tasks 52 (full two-emulator test) and 53 (fixes) are DONE. Every bug found and its fix is in `bugs logged.txt` in the repo root (read it). Only task 54 (docs: README, ARCHITECTURE, SECURITY, FIRESTORE_SCHEMA, BACKUP_FORMAT, TEST_STATUS) is left, plus item-21 leftovers (packing categories, expense notes, template editing, itinerary end time, Open in Maps, Office week view) never tried on a phone. Not fixed on purpose: Back button on a form discards typing without asking (BUG-04).** Test tips learned: `adb shell input tap` coordinates come from screenshots (1080x2400); the vault blocks screenshots (use `uiautomator dump` and read the `text=` values); the phone PIN on both emulators is 1234 (`input text 1234` then `input keyevent 66`); do not press BACK to hide a keyboard (it closes the screen).
- **UPDATE (2027-01-01, later still): tasks 47-51 are DONE and pushed (the user published the rules). 47 delete icons (`ui/components/DeleteIconButton.kt`, used by every list), 48 Stats tab redesign (`InsightsScreen.kt`: StatGroup/StatLine, chart hints and units), 49 sync indicator (`ui/components/SyncStatusBar.kt` now holds `SyncIndicatorStrip`, `SyncIndicator`, `syncIndicatorKind`; the old bar is gone), 50 Sync now (`core/sync/SyncNow.kt`, `feature/more/SyncNowSection.kt`, `SyncStatusRepository.lastSyncedAtMs`), 51 logo (`drawable-nodpi/ic_launcher_foreground.png` made from the user's image, `ic_launcher_background` = #12182D, splash uses the same). NEXT: task 52 = the full two-emulator test (see `PROJECT_PLAN.md`), then 53 fixes, 54 docs. Not yet seen on a phone: orange and red sync indicators, safe days syncing to his phone, Custom category fields, typing emoji, Stats tab.** Emulator note: 5554 = testc1 (boy), 5556 = Sharu (girl) this session.
- **START HERE (2027-01-01, later): the user APPROVED the revised plan (`PROJECT_PLAN.md`, tasks 39-54, 239 points) and asked to run 39-46, then (after the user publishes `firestore.rules`) 47-51, then 52 (full test), 53 (fixes), 54 (docs), one task per commit, no co-author lines, table shown after each task.** Done so far (pushed): 39 Home declutter, 40 no emoji anywhere (`domain/text/EmojiGuard`, `ui/components/EmojiFreeTextField.kt`: every screen imports that `OutlinedTextField`, restore strips emoji in `RowReader.str`), 41 "Custom" category option (`CategoryDropdown`, stored as `other|text` via `domain/text/CustomCategory`, no Room change; rules for places/subscriptions/packing/expenses accept it), 42 tab navigation (`navigation/TabNavigation.kt`), 43 calendar shows up to 18 icons (`planMarkerLayout`), 44 period card "Add next day" (`PeriodDays.nextDayToAdd`), 45 safe-days disclaimer removed, 46 safe days shared: her switch is now `CycleSettings.safeDays` (Room v20 column, Firestore field `safeDays` in `cycleSettings/{uid}`, `PeriodRepository.setSafeDays`), shown to both in the Health calendar only. **THE USER MUST PUBLISH `firestore.rules` (task 41 category rules + task 46 `safeDays`) before those work on a phone.** `CycleDisplaySettings`/`SharedPrefsCycleDisplaySettings` are now unused (kept, can be deleted). Emulators: 5554 = testc1 (boy), 5556 = Sharu (girl) at the time of writing; always check with `getprop ro.boot.qemu.avd_name`.
- **START HERE (2027-01-01 end of session): the user PUBLISHED all rules (vault included) and APPROVED the final plan in `PROJECT_PLAN.md` (206 points, 195 done = 95%).** Next, in order: **37a declutter Home** (keep Welcome, Today strip [+ merge "For you"], Love note, Coming up [+ merge Week strip], slim Quick actions; conditional approval + finish-profile cards; REMOVE the "Planner at a glance" section; move Recent activity to More), **37b "Sync now" button in the More tab**, **37c full test pass on both emulators** (all flows, vault on two phones, privacy girl/boy, UI/UX with focus on clipping, alignment and looks; the user said NO 200% text test), **37d fix findings**, **37e docs**. The vault live test and the old item-21 leftovers are inside 37c. Report after each item in the 4-part format (see Reporting rule in `PROJECT_PLAN.md`).
- **PROGRESS (2027-01-01, newest of all): PASSWORD VAULT (user's extra request, under Explore) is BUILT, not a plan item. THE USER MUST PUBLISH `firestore.rules` (new `vaultMeta` + `vaultEntries`) and then test on two phones (user said "we can test the whole app tmrw"). Item 37 / step 13 is still next.** Design: both partners read all entries, only the owner creates/edits, delete needs the partner's approval (`DeletableKind.VAULT_ENTRY`, generic title "Saved login"). Every login is AES-256-GCM encrypted on the phone with a random vault key; the key is wrapped by a shared passphrase (PBKDF2 210k) in `vaultMeta/main`; each phone caches the unwrapped key in `VaultKeyStore` (Keystore-sealed, per uid, NOT cleared on sign-out). Reveal/copy ask for the phone PIN (`DeviceAuth`), clipboard cleared after 30 s, screen is FLAG_SECURE. Code: `domain/vault/` (VaultCrypto, VaultRepository), `data/vault/`, `data/local/VaultEntities.kt` (Room v19), `feature/vault/` (VaultScreen, VaultViewModel), backup table `vault_entries` (24 tables). Docs: SECURITY.md "Password vault", FIRESTORE_SCHEMA.md, BACKUP_FORMAT.md, TEST_STATUS.md. Set-up needs internet (transaction); a lost passphrase cannot be recovered.
- **PROGRESS (2027-01-01, newest of all): Floralis step 12 (master-plan item 36: whole-app lock with the phone's own PIN/pattern/fingerprint) is DONE and seen on Sharu's phone (194 of 198 points = 98%). No rules change. NEXT = item 37 / step 13 (last step: update README/ARCHITECTURE/SECURITY/FIRESTORE_SCHEMA/BACKUP_FORMAT/TEST_STATUS, add the "Sync now" button, then the full two-emulator check including a real girl/boy privacy check (the boy cannot write her data, strangers cannot read) and the old item 21 leftovers).** Code: `security/AppLock.kt`, `AppLockGate.kt`, `DeviceAuth.kt`, `feature/more/AppLockSection.kt`; `MainActivity` is now a `FragmentActivity`; new dependency `androidx.biometric:biometric:1.4.0`. Both emulators now have the screen PIN 1234 (the app lock itself is off). `SECURITY.md` has an "App lock" section.
- **PROGRESS (2027-01-01, newest of all): Floralis step 11 (master-plan item 35: backup with checksum, optional password encryption, automatic backups to a chosen folder) is DONE and seen on Sharu's phone (190 of 198 points = 96%). No rules change. NEXT = item 36 / step 12 (PIN and biometric lock): FIRST ASK THE USER WHAT TO LOCK (whole app, or only Health), then add biometric 1.4.0 and make `MainActivity` a `FragmentActivity`.** Code: `data/backup/BackupSecurity.kt`, `data/backup/AutoBackup.kt`, `feature/more/AutoBackupSection.kt`, `PasswordDialog.kt`; `BACKUP_FORMAT.md` updated. Also fixed: `RootViewModel` now shares the session `Eagerly` (with `WhileSubscribed(5_000)` the app jumped to Home after any file picker). Emulator ports swapped again: Sharu = 5554, testc1 = 5556. Tip: `--tests "*Backup*"` gets expanded by the shell; use `--tests "com.twofold.app.data.backup.*"`.
- **PROGRESS (2026-12-31, newest of all): Floralis step 10 (master-plan item 34: Home redesign + animations) is DONE and seen on both emulators (180 of 198 points = 91%). No rules change. NEXT = item 35 / step 11 (app-wide backup and restore: extend `data/backup/` + `BACKUP_FORMAT.md`, SAF folder, optional AES-256-GCM, adds biometric 1.4.0 / documentfile 1.1.0 deps).** Code: `feature/home/HomeSections.kt`, `HomeTodayViewModel.kt`, `domain/model/ComingUp.kt`, `ui/components/HomeMotion.kt`; the old Home cards live in the collapsible "Planner at a glance". 938 unit tests, lint 0 errors. Tip: if Gradle seems stuck in the test task, `gradlew --stop` and rerun (a stale daemon hung once). Details: "Step 10 notes" in `CYCLE_INTEGRATION_PLAN.md`.
- **PROGRESS (2026-12-31, newest of all): Floralis step 9 (master-plan item 33: his view-only view of her cycle) is DONE and seen on his emulator (171 of 198 points = 86%). No rules change. NEXT = item 34 / step 10 (Home redesign + animations, layout approved in `CYCLE_INTEGRATION_PLAN.md` step 10; existing Home content must stay reachable).** Code: `CycleCalendarScreen(readOnly = true)` is his "Her cycle" section in `HealthScreen`. Details: "Step 9 notes" in the plan.
- **PROGRESS (2026-12-31, newest of all): Floralis step 8 (master-plan item 32: combined calendar with period drops + Office/Home/Off per person) is DONE and seen on both emulators (167 of 198 points = 84%). No rules change. NEXT = item 33 / step 9 (his view-only view of her cycle: replace the boy's "Her cycle" note section in `HealthScreen`).** Code: `CalendarSource.PERIOD/OFFICE` in `domain/model/HomeCalendar.kt`, `HomeCalendarViewModel` (reads periods + session gender), drops/chips in `HomeCalendarScreen.DayCell`. 929 unit tests. Details: `CYCLE_INTEGRATION_PLAN.md` "Step 8 notes".
- **PROGRESS (2026-12-31, newest of all): Floralis step 7 (master-plan item 31: insights and yearly report, shown to BOTH) is DONE and seen on both emulators (160 of 198 points = 81%). No rules change. NEXT = item 32 / step 8 (combined calendar: period drops + Office status per person, extend `HomeCalendarLogic`).** Code: `feature/health/insights/` (screen, VM with pure `buildInsightsState`), a "Stats" section on the Health tab for girl and boy. 926 unit tests. Not seen: charts with 3+ cycles, 200% text. Details: `CYCLE_INTEGRATION_PLAN.md` "Step 7 notes".
- **PROGRESS (2026-12-31, newest of all): Floralis step 6 (master-plan item 30: weight, height, BMI, medication + reminders, for BOTH partners) is DONE and seen on both emulators (155 of 198 points = 78%). No rules change. NEXT = item 31 / step 7 (insights and yearly report, both see; ties never name a winner; every sentence in `strings.xml`).** Code: `feature/health/body/` (screen, VM with pure `buildPersonBody`), `feature/health/meds/` (screen, VM with pure `buildPersonMeds`), `feature/health/ReminderSwitchRow.kt`, `domain/HealthReminders.kt`, `data/notifications/HealthNotifications.kt`, `MedicationSchedule.isDueOn`. `TimePickerDialog` in `ItineraryEditScreen.kt` is now `internal` and reused. Health tab = generic `Sections` switch (girl: Period, Calendar, Body, Meds; boy: Her cycle, Body, Meds). 923 unit tests, lint 0 errors. Details: `CYCLE_INTEGRATION_PLAN.md` "Step 6 notes". Tip: the soft keyboard covers a dialog's Save button, hide it with `adb shell input keyevent 4` first.
- **PROGRESS (2026-12-31, earlier): Floralis step 5 (master-plan item 29: cycle calendar, predictions, optional safe days) is DONE and seen on Sharu's phone (145 of 198 points = 73%). No rules change; all rules are published. NEXT = item 30 / step 6 (weight, BMI, height, medication for BOTH partners, with reminders and a taken log; own records, partner can see; every sentence in `strings.xml`).** Code: `domain/cycle/CycleCalendar.kt`, `feature/health/calendar/` (screen, ViewModel, `DayCell`, labels), `feature/health/period/PeriodDayEditing.kt` (`recordDay`, shared with the Period screen), `data/cycle/SharedPrefsCycleDisplaySettings.kt` (safe-days switch, per account, device-local). `HealthScreen` for her = Period | Calendar switch. Safe days are off by default and always carry "Estimate only. Not contraception. No protection from STIs." (`SafeDayWordingTest` guards it). 901 unit tests, lint 0 errors. Not seen: safe-day dots with 3+ real cycles, saving a flow change from the day dialog on a phone, 200% text on the calendar. Details: `CYCLE_INTEGRATION_PLAN.md` "Step 5 notes".
- **PROGRESS (2026-12-31, earlier): Floralis step 4 (master-plan item 28: the period area for her) is DONE and seen on both emulators (136 of 198 points = 69%). No rules change; all rules are published. NEXT = item 29 / step 5 (cycle calendar, predictions with confidence, phases as thin bars, safe days: hers only, off by default, always with the disclaimer "estimate only, not contraception, no STI protection"; every sentence in `strings.xml`).** Code: `feature/health/` (`HealthScreen` branches on `HealthRole` from `Member.gender`), `feature/health/period/` (`PeriodScreen`, `PeriodViewModel` + pure `buildPeriodState`, `PeriodEditDialog`), repository now refuses period dates in the future. **EMULATOR PORTS CAN SWAP: Sharu = AVD `Medium_Phone_API_37.0` (was 5554, now 5556), testc1 = AVD `Partner_Phone` (was 5556, now 5554). Identify with `adb -s <id> shell getprop ro.boot.qemu.avd_name` or the Home greeting.** To read the other phone's database: `cmd /c adb -s <id> exec-out run-as com.twofold.app cat databases/twofold.db > file` (also `-wal`, `-shm`), then `python -I -c` with sqlite3 (no sqlite3 on the emulator).
- **PROGRESS (2026-12-31, earlier): Floralis step 3 (master-plan item 27: Explore hub + Health tab) is DONE and seen on 5556 (127 of 198 points = 64%). All rules are published (up to item 26). NEXT = item 28 / step 4 (period area for her: the first screens that use the period data, so test them on TWO phones: sign Sharu in on 5554, she must have saved gender Girl). Bottom bar: Home, Planner, Explore, Health, More; Watchlist lives under Explore (`explore/watchlist`).** The user asked: "test as they arrive" (live-test every screen step on the emulators). Passwords come from private memory only.
- **PROGRESS (2026-12-31, earlier): Floralis step 2 (master-plan item 26: periods and health data, Room v18, six collections, rules, backup tables) is DONE IN CODE (124 of 198 points = 63%). THE USER MUST PUBLISH `firestore.rules` again** (until then phones show "Can't reach the server. Retrying..." because the new listeners are refused). NEXT = item 27 / step 3 (Explore hub + Health tab). Details: `CYCLE_INTEGRATION_PLAN.md` "Step 2 notes". Step 1's rules ARE published (Sharu's birthday arrived on testc1). Lesson: `connectedDebugAndroidTest` wipes 5554 (Sharu still signed out there).
- **PROGRESS (2026-12-31, earlier): Floralis step 1 (master-plan item 25, profile with gender/birthday/commitment date) is DONE IN CODE (113 of 198 points = 57%). THE USER MUST PUBLISH `firestore.rules`** (users + members changed) before saving works. NEXT = item 26 / step 2 (health data, Room v18, rules). Details in `CYCLE_INTEGRATION_PLAN.md` "Step 1 notes". `PROJECT_PLAN.md` is now ONE table with both plans (items 1-37, 198 points). Live check of step 1 still to do after the rules are published (new sign-up, partner gender, shared birthdays).
- **NEXT BIG JOB (approved 2026-12-31, step 0 DONE, 8%): integrate the Floralis period/health features. READ `CYCLE_INTEGRATION_PLAN.md` FIRST.** It has the user's decisions, the privacy table, 14 steps with weights (0-13), what each involves, and the "Step 0 notes" (what was ported where and the deliberate differences). **Start at step 1** (signup profile: gender locked, birthday, commitment date; needs the user to publish rules). Do NOT modify the Floralis repo (read-only clone at `C:\Users\chara\floralis-readonly\Floralis`).
  Step 0 result: pure-Kotlin ports in `domain/cycle`, `domain/health`, `domain/insights`, `domain/Dates.kt`, models in `domain/model/Cycle.kt`, `security/LockPolicy.kt`; 113 new tests (791 total, all pass, lint 0 errors). The domain returns data, never English sentences (enums, `PeriodProblem`, `InsightNote`, `YearlyHighlight`, `HistoryIssue`): every sentence must be written in `strings.xml` by the screen. biometric 1.4.0 and documentfile 1.1.0 were verified to fit Kotlin 2.4.0 but are NOT in the build yet (add them in step 11/12; step 12 must make `MainActivity` a `FragmentActivity`). kotlinx-serialization stays 1.7.3. The old plan item 23 ("Sync now" + final check) is folded into its last step. Test accounts: tests1 = Sharu = the girl (emulator 5554), testc1 = the boy (5556); passwords are in the assistant's private memory, never in the repo.
- **PROGRESS (2026-12-31, latest): plan item 22, final polish, is DONE (97% done, 3% to do). NEXT = item 23, the Sync button (E5) and a last full check (which also re-checks the item 21 leftovers: packing categories, expense notes, template editing, itinerary end time, Places two-phone, Open in Maps, Office week view, dark theme on dialogs/Places/Watchlist/Subscriptions, themed icon on a real phone).** USER ACTION: Sharu is signed OUT on emulator 5554 (the instrumented tests uninstalled the app there); sign in again with the Sharu account. 5556 (testc1) is still signed in.
  What item 22 added: `ui/components/LargeTextSupport.kt` (`SegmentLabel`, `CappedFontScale`, used by every segmented button and the tab bar), calendar day cells that grow, `res/drawable/ic_launcher_monochrome.xml` (+ `<monochrome>` in both launcher xmls, preview in `ui/theme/LauncherIconPreview.kt`), `data/notifications/AlarmRepairWorker.kt` (WorkManager 12 h, started in `TwoFoldApplication`, re-plans all four alarm types via a Hilt entry point), tests (see `TEST_STATUS.md`), README + ARCHITECTURE rewritten, DataStore dependency removed. Deliberately not done: pagination, DataStore (reasons in ARCHITECTURE.md "Deliberate decisions"). Lessons: `connectedDebugAndroidTest` uninstalls the app and wipes that emulator's login; Room's `MigrationTestHelper` crashes here (kotlinx.serialization 1.7.3 vs 1.8) and AGP forbids raising the version for tests only, so `MigrationTest` builds the v1 database from `1.json` by hand; use `runCurrent()` (not `advanceUntilIdle()`) after starting a collector in `runTest`.
- **PROGRESS (2026-12-31, earlier): item 21 is MOSTLY DONE (88% overall, 12% to do). NEXT = either finish the few untried item-21 checks (packing categories, expense notes, template editing, itinerary end time, Places two-phone, dark theme) or go to item 22, final polish.** Details in `TEST_STATUS.md` ("Item 21 part 2"). Fixed since: backup restore preview labels (`BackupSection.kt`). Both emulators 5554/5556 were left running and signed in.
- (earlier note) item 21 was about a third done (85% overall). All rules are published (incl. love notes).** Done on both emulators: upgrade install, R2 bucket celebration, R3 special days (counter, birthday, calendar, notification, approved delete), R4 love notes, Reminders two-phone + Just me, offline/reconnect. Fixed: Anniversary chip label, bucket all-done message. NEXT within item 21: Travel, Office, Places, Watchlist, Subscriptions two-phone, Home + Backup, reboot/time-zone. Test data now on the server: Together since 31 Dec 2023, love note "Dinner tonight?", bucket item "Watch the sunrise together" (done), reminder "Plan the surprise" (Just me), "Buy flowers" (done). Emulator tip: if one emulator stays on "Syncing" with ECONNREFUSED in logcat, toggle airplane mode (`cmd connectivity airplane-mode enable/disable`).
- **PROGRESS (2026-12-31): plan item 20, R4 love notes, is DONE (83% done, 17% to do). NEXT = item 21, the older live checks on both emulators (now also covering R2-R4 and installing over an older build). USER MUST PUBLISH `firestore.rules` (new `loveNotes` block); the item 19 rules ARE published.** Built, NOT seen on a device.
  Code: `domain/model/LoveNote.kt` (`LoveNoteLogic`: validate 1-280, split mine/partner's; `LoveNoteLogicTest`), Room v17 `love_notes` (`LoveNoteEntity.kt` = entity + DAO, PK `authorUid`), `data/lovenotes/LoveNoteData.kt` (mapping, remote, sync, repository: create/rewrite clears heart/heart/delete, no delete gate because a note is personal), `feature/home/LoveNotesCard.kt` (partner's note + heart button with a heart shower, my note + write/change/remove dialog; hidden until a partner joins), backup table `love_notes` (owner column `authorUid`, 17 tables). Rules: `loveNotes/{authorUid}` (writer-only, partner may set only `heartedAt` = server time), `loveNotes.test.js`, 300 rules tests. Not done: a notification when the partner leaves a new note.
- **PROGRESS (2026-12-31): plan item 19, R3 Together since + Important dates, is DONE (82% done, 18% to do).** The user published its rules. Built, NOT seen on a device.
  Code: `domain/model/ImportantDate.kt` (`ImportantDates`: next occurrence with 29 Feb -> 28 Feb, upcoming, togetherFor, occurrencesBetween; tests in `ImportantDatesTest`), Room v16 `important_dates` (`ImportantDateEntity.kt` holds entity + DAO), `data/importantdates/` (`ImportantDateData.kt` = mapping + remote + sync; repository; delete goes through the gate as `DeletableKind.IMPORTANT_DATE`), "Together since" is the doc with fixed id `together_since`. UI `feature/dates/` (screen + dialog + `DateRemindersDialog`), route `home/dates`; Home greeting shows "Together since: ..." (or "Happy anniversary!") and a "Special days" card; calendar source `DATE`; backup table `important_dates` (16 tables). Reminders: `domain/ImportantDateReminders.kt` (`DateReminderPlanner`, tests) + `data/notifications/DateNotifications.kt` (store, notifier, ONE alarm request code 7003, receiver in manifest, coordinator started in `TwoFoldApplication`, channel `special_days`, rebuilt by `RescheduleReceiver`). 291 rules tests (`importantDates.test.js`).
  Lesson: the PC restarted once mid-build (2026-12-31); all IDE-written files survived. If a build is interrupted, wait for any old Gradle run to finish before starting another (the log file stays locked).
- **PROGRESS (2026-12-31): plan item 18, R2 warm words and delight, is DONE (79% done, 21% to do).** No rules change. Built, NOT seen on a device.
  Code: `ui/components/Celebration.kt` (`CelebrationOverlay(trigger)`: hearts and dots for ~1.8 s plus a Confirm haptic; skipped when system animations are off), wired into `RemindersScreen` and `BucketScreen` via their completion `event`; warmer strings for done snackbars and empty states in `strings.xml`. Not yet wired: Places visited, Watchlist watched, Subscriptions renewed.
- **PROGRESS (2026-12-31): plan item 17, R1 romantic look, is DONE (77% done, 23% to do).** No rules change.
  Look: palette in `ui/theme/Color.kt` (rose primary, blush containers, gold secondary, mauve tertiary, warm cream / plum backgrounds; `ThemeContrastTest` guards contrast), rounder `Shapes` in `Theme.kt`, `FontFamily.Cursive` for display/headline styles only (`Type.kt`), heart on the Home tab, `ui/theme/TimeOfDay.kt` (wash behind the Home greeting), splash = `windowSplashScreen*` attributes in `values(-night)/themes.xml` + `drawable/ic_splash_heart.xml` (no splash library needed, minSdk 31).
- **PROGRESS (2026-12-31): plan item 16, subscription renewal reminders, is DONE (75% done, 25% to do). NEXT = item 17, R1 romantic look.** No rules change was needed.
  Design: `domain/RenewalReminders.kt` (pure `RenewalReminderPlanner`: due from 09:00 N days before until the end of the billing day, shown once per billing date via keys), `data/notifications/Renewal*` (store in SharedPreferences `renewal_notifications`, ONE self-chaining alarm with request code 7002, channel `subscription_renewals`, receiver registered in the manifest, started from `TwoFoldApplication`, rebuilt by `RescheduleReceiver`). UI: bell on the Subscriptions top bar opens `RenewalRemindersDialog` (per-phone switch + days before).
- **PROGRESS (2026-12-31): plan item 15, approved deletes (E2), is DONE (74% done, 26% to do). NEXT = item 16, subscription renewal reminders.** All rules are published (up to item 15).
  Design: shared items are deleted only through `data/approvals/DeleteApprovals.guard` (interface `DeleteGate`, called by the 11 repositories' `delete`); the first partner creates `couples/{id}/deleteRequests/{collection}_{itemId}`, the other approves by deleting the item (rules allow it only while the other person's request exists), then the request is removed. Room v15 table `delete_requests`. Home shows the "Waiting for a yes" card (`DeleteRequestsCard`); `DeleteNotices` drives the "Asked your partner..." snackbar in `TwoFoldApp`. Tests: `DeleteApprovalsTest`, `rules-tests/tests/deleteRequests.test.js`, helpers `deleteHelpers.js` / `PassThroughGate`. Repository tests pass a `PassThroughGate`.
  Lessons: the session flow starts as `Loading` (never treat it as "no partner"); the emulator network is slow and lossy, so wait a minute before calling a cross-phone sync broken; the image reader caches by path, so save each screenshot under a new file name.
- **PROGRESS (2026-12-31, after `533eb5e`): plan item 14, the Home calendar, is DONE (66% done, 34% to do). NEXT = item 15, approved deletes (E2, Room v15, needs a rules publish).**
  Code: `domain/model/HomeCalendar.kt` (pure logic, 6 tests), `feature/home/HomeCalendarViewModel.kt` + `HomeCalendarScreen.kt` (card + full screen), route `home/calendar` in `TwoFoldApp.kt`.
  Colours: shared rose, mine blush, partner lavender. Seen on 5554 only (see `TEST_STATUS.md`).
- **SINGLE MASTER PLAN: read `PROJECT_PLAN.md` first.** One table with every item, its weight in % and its status (61% done, 39% to do; next is item 14,
  the Home calendar). Update it in every commit.
- **ROMANTIC TOUCH added to the plan (before the old live checks): R1 look (ideas 1,2,3,6,22), R2 warm words + delight (7,10,5,21), R3 Together-since + Important
  dates (11,12), R4 Love notes (16); calendar colour coding (23) goes into step 3.** Details in the MASTER PLAN table in `SPEC_CHECKLIST.md`. Not selected: 4, 8, 9,
  13-15, 17-20. Constraints still apply: no images stored, Spark only, no analytics.
- **PROGRESS (2026-12-31, commit `533eb5e`): master-plan steps 1 and 2 are DONE.** Step 1 INR (rupee sign, Indian digit grouping, no currency pickers).
  Step 2 visible "Just me" (partner can read, only the owner can change; rules published; seen on two emulators for reminders). All rules published up
  to now. **NEXT = step 3, the Home calendar (E4), then step 4 approved deletes (E2, needs a rules publish), 5 renewal reminders, 6 old live checks +
  Group C polish, 7 Sync button.** Notes: the "Just me" filter chip shows both partners' private items (each labelled); alarms for the partner's Just me
  reminders are filtered in `AlarmReminderScheduler`; old USD test data (Pondicherry budget/expense) still shows dollars on purpose.
- **LATEST (2026-12-31): built since the handoff below: B1 Watchlist, B2 Subscriptions core (Room v14), B3 Home dashboard, B4 Backup/Restore
  (see `BACKUP_FORMAT.md`). All rules are published. NEXT = the MASTER PLAN at the top of `SPEC_CHECKLIST.md` (8 steps: INR, visible Just me,
  Home calendar, approved deletes, renewal reminders, old live checks, Group C polish, Sync button). Start at step 1.**
  Lesson: Android lists a class's fields in a different order from the JVM, so never build entities by field position; BACKUP uses explicit
  typed builders by column name.
- **READ `TEST_STATUS.md`**: it says, per area, what is rules-tested, unit-tested, migration-checked, seen live on one phone,
  or seen on two phones. Keep it updated in every commit. Almost everything after Module 4 stage 3 has NOT been seen on a device.
- **SESSION HANDOFF (latest, read this block first).** Last commit `a832899`. The user has PUBLISHED the latest `firestore.rules`
  (Watchlist block, missing-doc delete fix). 249 rules tests pass; build, lint and all unit tests pass.
  - **Developed:** Foundation, Auth/pairing, Modules 1-5 (Reminders, Bucket list, Travel, Office, Places incl. Group A gap fixes and
    the Places map link), and **Module 6 Watchlist (B1, Room v13)**.
  - **Live-tested on two emulators (5554 + 5556, 2026-12-30):** Watchlist (add, edit, rating/review, status change + Undo, filters,
    random picker, "Just me" privacy, two-phone sync, delete), Places (add with map link, Open in Maps launches Google Maps, mark
    visited + Undo, two-phone sync, partner delete), Office month/week/agenda views. Room v12->v13 install-over-existing-data worked.
  - **Still NOT live-tested (do these first next session, one emulator, one command at a time):** Travel Group A additions (trip
    status, itinerary end time + reorder, packing categories, expense notes + breakdown, template editing, uncheck all), Office
    filters/casual+custom leave/all notifications/partner-change alerts, Places ratings/favourites/filters/planned date,
    Watchlist sorts (A-Z, history), genre/language/platform filters, search, Undo; Reminders/Bucket two-phone; reboot/time-zone
    alarms; offline-then-reconnect; dark theme; accessibility. Full table in `TEST_STATUS.md`.
  - **Still to DEVELOP (in order):** B2 Subscriptions (Module 7: shared only, amount in minor units + currency per subscription,
    frequencies weekly/monthly/quarterly/half-yearly/yearly/custom, statuses active/paused/cancelled/expired, billing day anchor so
    month-end does not drift, mark renewed, upcoming renewals, overview monthly/yearly/by payer per currency, then B2b renewal
    reminders via `data/notifications/` with a per-phone setting); B3 Home dashboard (8 sections, activity log, no whole-collection
    fetches); B4 Backup/Restore (SAF, versioned JSON, validation, `BACKUP_FORMAT.md`); Group C (WorkManager/DataStore use, pagination,
    ViewModel/UI/Room tests, dark theme + accessibility pass, README/ARCHITECTURE refresh, themed icon).
  - **Test-tooling lessons (important):** drive the emulator with `uiautomator dump` + tap by label (see TEST_STATUS.md); a soft
    keyboard IS shown, so fixed coordinates break; use TAB (`input keyevent 61`) to move between text fields (but not in the multi-line
    Address field, it inserts a tab); NEVER run several background scripts against one emulator at once (taps/typing interleave and
    scramble forms); pull screenshots with `adb shell screencap` + `adb pull` (PowerShell `>` corrupts PNGs); the red "A change was
    refused ... Tap to dismiss" banner persists until tapped and can fool a wait-for-synced loop; never load `.ps1` files (script
    execution is disabled by policy, do not bypass it), put helper functions inline in the command.
- **Group B code map:** watchlist = `domain/model/Watch.kt`, `data/watch/`, `feature/watch/`, nested graph `WatchRoutes` in
  `TwoFoldApp.kt`; new module = copy this pattern (see the checklist below).
- **Group A of the spec gap plan is built (see `SPEC_CHECKLIST.md`)**: Places gaps (Room v9), Travel gaps (v10: trip statuses,
  itinerary end time + reorder, packing categories, expense notes + breakdown, template editing, uncheck all), Office gaps
  (v11: casual + custom leave, week + agenda views, filters, holiday reminders, partner-change alerts). Rules tests: 224;
  all unit tests, build and lint pass. **NONE of Group A has been seen on a device** (adb hung while two emulators ran;
  close `Partner_Phone` first). **The user must re-publish `firestore.rules`** (Places, Travel and Office all changed; new fields
  are optional in the rules so older records stay editable). Next: Group B (Watchlist, Subscriptions, Home dashboard, Backup), then C.
- The user published the Group A rules, then asked for an optional Google Maps link on places (done, Room v12, 228 rules tests;
  **needs one more rules publish**). The user will give the go-ahead before Group B starts.
- Correction: Reminders already have a "remind me X before" setting, so that was never a gap.
- **Last commit: `930fdc1`** (Module 4 stage 4 notifications; committed locally, push may still be pending - check `git status` / `git log origin/main`). Nothing is half-done in the tree.
- **User action pending:** re-publish `firestore.rules` in the Firebase console (it changed in `67a9e76`: members may delete a
  missing `officeExceptions`/`leaves` doc). The user said they will do this. Until then the earlier published version
  works for everything except that edge case.
- **Module 4 Office Schedule & Leave:** stage 1 domain, stage 2 data layer + rules, stage 3 screens = DONE (items 13-14).
  **Stage 4 notifications = BUILT (item 15), NOT yet seen live on a device.** Still to do: that live check and the
  **two-phone live check** of Module 4 (partner's row, free days together with real
  data, edit holiday/leave, deleting while the other phone is open).
- Latest checks: 337 unit tests, 174 rules tests, build + lint clean. Live on one emulator only for Module 4.
- Test setup: two real test accounts in the user's Firebase project (display names "Sharu" = main emulator, "testc1" =
  partner); ask the user for credentials, never store them. A second emulator image `Partner_Phone` exists
  (`-port 5556`); two emulators at once makes this PC very slow, so close the second one when not needed.
- Test data left in the user's Firebase: the owner account has a saved usual week (Wed = Home) and no holidays/leave
  /exceptions. The partner has no usual week yet.

### Done
1. **Foundation:** package rename, Gradle/version catalog, Hilt, Material 3 theme (light+dark, purple/lavender/blush/cream/gold),
   launcher icon from the user's logo, 5-tab bottom navigation shell (Home, Planner, Explore, Watchlist, More).
2. **Auth + pairing:** email/password, profile name, create space, invite code (10 chars, 24 h, single use), join, session routing
   (`SessionState`), More tab with account + sign-out. Password/name state is cleared between users.
3. **Firestore rules** (`firestore.rules`) for users, couples, members, invites, reminders, with **45 emulator tests**
   (`rules-tests/`, run serially).
4. **Data foundation:** Room DB (v1, schema exported to `app/schemas`) + Firestore offline queue, field-level merge conflict
   policy (delete wins, same-field last-write-wins), `pendingSync` flag cleared only by server confirmation, sync status bar
   (Offline / Syncing / Synced / Failed), `SyncCoordinator` (wipes local DB only when user/space changes), `ActiveSpaceHolder`.
5. **Module 1 Reminders: complete** — personal/shared, recurrence (daily/weekly/monthly/custom, anchor-based so no month-end
   drift, DST-safe), roll-forward on completing a repeating reminder, filters, add/edit/complete/delete screens, local
   notifications (alarm planner, one alarm per reminder, missed-notification grace 12 h, boot/time/timezone reschedule,
   permission guidance card). Verified on the emulator: create, complete (rolls forward), persistence across restart,
   real notification delivered in background.
   UX note (user-reported): ticking a *repeating* reminder only completes that occurrence and rolls it forward, which
   looked like "complete does not work". Fixed with a snackbar after every tick ("marked as done" or "done for now, next
   one is <date>") with **Undo**, plus a "Mark done and stop repeating" button in the edit screen. Non-repeating shared
   reminders complete normally (verified).
6. **Module 2 Bucket List & Wishlist: built** — kind (bucket/wish), built-in + custom categories (stored as one string),
   priority, optional **date-only** target date (`YYYY-MM-DD`, `LocalDate`, never a timestamp), completion, personal vs
   shared, "Added by <name>" (`MemberDirectory`), progress card, filters (kind, scope, status, category, priority),
   add/edit/delete, snackbar + Undo on completion. Room v2 with a real migration (verified: app upgraded over existing
   v1 data and started normally). Rules + 22 emulator tests written.
   **Verified live on the emulator (one device)** after the user published the rules: create, complete (snackbar + Undo,
   moves to Done, progress 100%) and delete (confirm dialog) all synced to "All changes synced". Not seen on a second
   device; editing an existing item and "Just me" privacy were not exercised live.
7. **Shared plumbing is now pluggable:** `SyncModule` and `PendingChangeSource` are Hilt `@IntoSet` multibindings, so a new
   module can no longer forget to start its sync or to count its pending changes. Shared helpers in
   `core/sync/RemoteWrite.kt` (`snapshotFlow`, `retryWithBackoff`, `WriteTracker`); shared form widgets in
   `ui/components/FormFields.kt` (`ClickableField`, `DropdownField`). New modules use `ItemScope`/`ScopeFilter`
   (`domain/model/Scope.kt`); reminders still use their older identical `ReminderScope`.
8. **Quality:** 337 JVM unit tests, 174 rules tests, build + lint clean at last run (after Module 4 stage 3). Docs written for all of the above.
9. **Module 3 Travel Planner, stage 1 (Trips): done and verified live on the emulator.** Trips are **shared only** (no
   `scope`; the user was told this and did not object). Model/validation/status/ordering in `domain/model/Trip.kt`
   (`TripLogic`, date-only `LocalDate`, max 366 days enforced in the app only), Room v3 table `trips` with migration
   2->3 (verified by installing over v2), `data/trips/` (mapping, remote, one whole-collection sync listener,
   repository), rules + 18 emulator tests (`rules-tests/tests/trips.test.js`), screens in `feature/trips/` (grouped list:
   Happening now / Upcoming / Past, add/edit form with date pickers where moving the start past the end drags the end,
   delete with confirm), Planner hub card enabled. Rules are published. Live: create, edit (note persisted), delete and
   the year-crossing date pick all worked; "Starts in 6 days" and "8 days" were correct. Not seen on a second device.
   Gotchas learned: `LocalDate.EPOCH` needs API 34 (minSdk is 31) so use `LocalDate.of(1970, 1, 1)`; deleting a trip
   will NOT cascade on its own, so trip-owned data registers a `TripCascade` (see item 10).
10. **Module 3 Travel Planner, stage 2 (Itinerary): done and verified live on the emulator.** `couples/{id}/itineraryItems`
   (flat, with `tripId`; date-only `YYYY-MM-DD`, optional wall-clock `HH:mm`), Room v4 + migration 3->4 (verified
   against `4.json` and by installing over v3), `ItineraryRepositoryImpl` (also the `TripCascade`), rules + 17 tests
   (published by the user, live-confirmed), screens: tapping a trip now opens `TripDetailScreen` (summary + one section
   per day with "Add to this day", items ordered all-day first then by time, "Outside the trip dates" group for items
   left behind when trip dates shrink); pencil icon opens the trip edit form; `ItineraryEditScreen` (title, place,
   day picker limited to the trip's days, optional time picker with clear, notes, delete). Live on emulator: created a
   timed plan, edited it (cleared the time -> "All day"), shrank the trip so the plan fell outside (shown in its own
   group), deleted the trip (itinerary deleted with it, trip page closed itself, no sync failure reported).
   Lint gotcha: reading `Locale.getDefault()` inside a composable is a lint ERROR (NonObservableLocale); use
   `LocalConfiguration.current.locales[0]`.
11. **Module 3 Travel Planner, stage 3 (Packing lists + templates): done and verified live on the emulator.**
   `couples/{id}/packingItems` (flat, `tripId`, name, packed) and `couples/{id}/packingTemplates` (name + `itemsText`,
   one item per line, because rules cannot inspect lists), Room v5 + migration 4->5 (checked against `5.json`, and
   installed over v4), rules + 21 tests (published by the user, live-confirmed), `core/sync/mirrorCollection` (the one
   generic whole-collection sync used by trips, itinerary, packing and templates), `PackingRepositoryImpl` is also a
   `TripCascade`. UI: a "Packing list" card on the trip page (live "x of y packed") opens `PackingScreen`: add box,
   progress card, checklist (unpacked first in written order, packed struck through at the bottom), tap a name to
   rename/delete, overflow menu with "Add from a template" (picker with per-template delete) and "Save as a template".
   Live on the emulator: added 3 items, ticked one (33%), saved a template, deleted an item and re-applied the
   template ("Added 1 from Beach test (2 were already on the list)"), deleted the template, deleted the trip (list
   removed with it; no write failure in the log). Strings gotcha: a straight `"` in strings.xml is silently dropped by
   Android; use `\"` or curly-quote entities (`&#8220;` `&#8221;`). Not done: editing a template's items or name,
   "uncheck everything" for reusing a list, ViewModel tests, a second-device check.

12. **Module 3 Travel Planner, stage 4 (Budget & expenses): done and verified live on the emulator.** Data layer:
   `domain/model/Expenses.kt` (`Money` parse/format in minor units, never floats; `ExpenseLogic` totals, budget status,
   `balanceFor`), Room v6 + migration 5->6 (checked against `6.json`, installed over v5), `expenses` and `tripBudgets`
   collections (budget doc id IS the trip id; currency locked once the trip has expenses), both repositories are
   `TripCascade`s, rules + 24 tests (published, live-confirmed), 48 unit tests. `NumberFormat.setCurrency` does not
   change the decimals, so `Money.format` sets them explicitly. UI in `feature/trips/`: a "Budget & expenses" card on
   the trip page ("Spent X of Y", red when over), `BudgetScreen` (spent, progress, left/over budget, who-owes-whom card,
   expense list, "Set/Change budget" dialog with the currency locked and explained once expenses exist),
   `ExpenseEditScreen` (title, amount, paid by You/partner, split equally/not shared, category, date, delete). Live: set
   a EUR 200 budget, added 45.50 paid by me (partner owes 22.75), added 10.01 paid by partner (net 17.75, odd cent stays
   with the payer), switched it to "Not shared" (back to 22.75), budget lowered to 40 ("15.51 over budget" in red),
   currency field disabled, deleted the trip (page closed, no PERMISSION_DENIED or sync failure in the log). Not done:
   settle-up payments, multi-currency, expense delete not exercised live (only trip cascade), ViewModel/UI tests.
   **Two-device check done** (two emulators, two real accounts in the same space; second AVD `Partner_Phone` was
   made by copying the first's config.ini, port 5556): a trip created on phone B appeared on phone A without a restart
   ("Added by <name>" correct); an expense paid by B showed "You owe B $15.00" on A and "A owes you $15.00" on B
   (consistent); deleting the trip on A closed B's budget screen and emptied B's list (took under a minute).
   Not covered by the two-device test: itinerary, packing, simultaneous edits of the same item, offline edits.
   Emulator tips: the screenshot tool always captures one device, so for the other use `adb -s <id> shell screencap`
   + `pull` and read the PNG; send taps with `adb -s <id> shell input`; long chained shell commands time out when two
   emulators run (the commands still run, just late), so keep each call short.

14. **Module 4, stage 3 (screens): built and checked live on ONE emulator (as the signed-in owner).** Planner hub card is
   now enabled. `feature/office/`: `OfficeScreen` (month calendar, my status top / partner's bottom with letter marks
   O/H/-/L/star, legend, "Free days together" card for the next 60 days, links), day dialog (both people's status; set my
   one-off Office/Home/Off + note; "Back to my usual"), `PatternScreen` (my usual week, partner's week read-only),
   `HolidaysScreen` and `LeaveScreen` (add/edit/delete in dialogs, per-kind totals for this year, partner's leave
   read-only). `OfficeBoard` (domain) answers "status of X on day D", shared free days and leave used; 8 unit tests.
   `officeBoardFlow` builds it live (partner = the other member name). Live: saved my week (Wed = Home), set a one-day
   Off + note, reopened it, "Back to my usual", added a day then went back, added/deleted a holiday (star shows for
   BOTH rows), added/deleted leave (a leave day that is also a holiday counted 0, as designed), no refused writes in
   the log apart from the one below. NOT seen live: partner's row filled in (partner has no pattern yet), "Free days
   together" with real stretches, editing an existing holiday/leave, second device. One refused write seen once: a
   one-day change created and removed within ~10 s during a dropped connection was refused (PERMISSION_DENIED on
   `officeExceptions`); not reproducible when waiting between the two. Best explanation: delete reached the server
   before the create, and the old owner check failed on a missing document. Fix (unproven): rules now allow members to
   delete a missing exception/leave (+2 emulator tests, 174 total); **user must re-publish `firestore.rules`**.
   Gotchas: `java.time.format.TextStyle` clashes with Compose `TextStyle` (import one with `as`); tiny chip text needs
   `lineHeight` + `LineHeightStyle(Center, Trim.Both)` or it sits low; the debug APK to install is
   `app/build/outputs/apk/debug/app-debug.apk` (the copy under `intermediates` is stale).
13. **Module 4 Office Schedule & Leave, stages 1-2 (domain + data layer): built, NOT yet live.** Domain
   `domain/model/Office.kt`: `WorkMode` (office/home/off), `WeeklyPattern`, `DayException`, `Holiday`, `Leave`/`LeaveKind`
   (annual/sick/other), `DayStatus`/`DayKind`, `OfficeLogic.statusOn` (precedence: one-day exception > holiday > leave >
   weekly pattern > UNSET), `sharedFreeDays` (both people off/leave/holiday; WFH is not free; UNSET is never free),
   `stretches`, `leaveDaysUsed` (weekends and holidays inside a block do not use leave), `overlaps`. Data: four
   collections `officePatterns/{uid}`, `officeExceptions/{uid}_{date}`, `holidays`, `leaves` (see FIRESTORE_SCHEMA.md),
   Room v7 + migration 6->7 (checked against `7.json`), `data/office/` (mapping, `OfficeRemote`, four `mirrorCollection`
   syncs, `OfficeRepositoryImpl`), rules + 25 emulator tests (`rules-tests/tests/office.test.js`). Everyone reads
   everything; patterns/exceptions/leave are writable only by their owner, holidays by either. Tests: 325 unit, 172
   rules, build + lint clean. **The user must publish the rules before any live test.** Still to do for Module 4:
   stage 4 reminders (e.g. "leave starts tomorrow", optional morning office/home reminder) through
   `data/notifications/`, then a live check on two emulators (see item 14 for what stage 3 covered).

15. **Module 4, stage 4 (notifications): built, unit-tested (24 planner tests), build + lint clean; NOT yet verified on a device**
   (the shell tool hung while two emulators ran, so the live check was not done). Pure logic in
   `domain/OfficeReminders.kt` (`OfficeReminderPlanner`: "leave starts tomorrow" at 18:00 the evening before, skipped for
   leave created after that time, started leave or the partner's; optional morning note at a chosen time on OFFICE/HOME
   days only, 3 h grace, includes the partner's status; also returns the next wake-up or a 30-day horizon).
   `data/notifications/`: `OfficeAlarmScheduler` (ONE self-chaining alarm, request code 7001), `OfficeAlarmReceiver`,
   `OfficeNotifier` (channel `office_schedule`), `OfficeReminderStore` (per-phone switches + time, remembered me/partner
   identity for cold starts, shown-markers pruned after 60 days), `OfficeNotificationCoordinator` (re-plans on data,
   switch or identity change; started in `TwoFoldApplication`); `RescheduleReceiver` also re-plans after boot/time
   change. UI: "Notifications" button on the Office screen opens `OfficeNotificationsDialog` (two switches, morning time
   picker, reuses `ReminderPermissionsCard`). Switches are device-local, not synced. Live check to do: turn on the morning
   note with a time 2 min ahead on a working day and see it arrive in the background; add leave starting tomorrow
   (created before 18:00) and set the clock/wait for 18:00; `adb shell dumpsys alarm | findstr twofold` should show one office alarm.

16. **Module 5 Places Explorer (Explore tab): built, NOT yet seen on a device; rules NOT yet published.** Places are **shared
   only** (like trips; the user has not been asked about a personal scope). Text only: name, category (fixed 10-key list),
   area, address, notes, status want/visited, date-only `visitedOn`, rating 0-5, favourite. No images, no maps API: "Open in
   Maps" fires a `geo:` intent (browser fallback) only on tap. Domain `domain/model/Place.kt` (`PlaceValidation`, `PlaceLogic`:
   filter, search, ordering, stats, `mapsSearchText`), Room v8 + migration 7->8 (SQL checked against the exported `8.json`),
   `data/places/` (mapping, remote, `mirrorCollection` sync, repository), rules + 20 emulator tests
   (`rules-tests/tests/places.test.js`, 194 total pass), UI in `feature/places/` (list with search, status, category and
   favourites filters, stats card, quick "mark visited" with Undo, favourite toggle, open in Maps; add/edit form with
   visit date, star rating, delete), Explore tab is now a nested graph (`ExploreRoutes` in `TwoFoldApp.kt`). Tests: 34 new
   unit tests; build + lint clean. **User must re-publish `firestore.rules`** before the live check. Live check to do: add a
   place, mark it visited (Undo), rate it in the edit screen, favourite it, search/filter, Open in Maps, delete; then two phones.
   Not done: ViewModel/UI tests, a personal-scope option, sorting choices.

### Next (in order)
- Module 3 Travel Planner is complete (see item 12). Optional follow-ups: edit a template, "uncheck everything",
  settle-up payments, ViewModel/UI tests, a second-device check of everything in Module 3.
- Module 4 Office Schedule & Leave: live check of the stage 4 notifications (item 15) and a two-device check remain,
  see items 13-15. Manual only, no calendar integration.
- Module 5 Places: live check after the user publishes the rules (see item 16).
- Module 6 Watchlist (+ random picker), Module 7 Subscriptions (cost maths, renewal reminders).
- **Home dashboard** (currently a placeholder tab) driven by real data, no whole-collection fetches.
- **Backup/Restore** (SAF, versioned JSON, validation, write `BACKUP_FORMAT.md`), More tab Settings.
- Final polish/verification phase (dark theme pass, accessibility, offline tests, all navigation, final build).

### Known gaps / TODO (not yet done)
- **Two-phone live test of Reminders sync** and "Just me" privacy not yet seen live; reboot / time-zone alarm rebuild untested on device.
- No instrumented tests yet (Room DAO/migrations, Firestore error-code mapping, Compose UI tests).
- Themed (monochrome) launcher icon missing (needs a single-colour vector silhouette; lint warns).
- Invites cannot be revoked from the UI (rules allow it); "Generate a new code" leaves the old one valid until expiry.
- Home and Watchlist tabs are honest placeholders (Explore is now real, item 16) ("not built yet"). The Office schedule Planner entry is now real.
- Module 4 has no view-model/UI tests of its own (domain, `OfficeBoard`, repository, rules are tested). Its partner-side
  display and "free days together" were only verified by unit tests, not live.
- Trip, trip-page, itinerary and packing screens/view-models have no tests of their own (repositories, mapping, domain logic and
  rules are tested). `ItineraryEditViewModel` has real logic worth a test (date clamping, load/close paths).
- Cascade delete of itinerary items was verified live only indirectly (no write failure was reported and the trip
  page closed); the server-side deletion of the child documents was not inspected in the Firebase console. A child
  created by the partner but not yet synced to this phone when the trip is deleted would be orphaned (invisible).
- Firestore SDK's own on-device cache is not cleared on sign-out (documented in SECURITY.md).

## Checklist for adding a new synced module (follow the Reminders pattern)
1. Domain: model, validation object (mirror rule limits), exceptions, repository interface, pure logic + unit tests.
2. Room: entity + DAO; **bump `TwoFoldDatabase` version and write an explicit migration** in `Migrations.kt` (no
   destructive fallback; build once so Room exports `<version>.json`, then copy its `createSql` into the migration);
   add the migration to `ALL_MIGRATIONS`; commit the new `app/schemas/*.json`. Verify by installing over the old build.
3. Data: mapping (`toDomain`, `toFirestoreCreate`, `<x>Changes` field diff, `DocumentSnapshot.toEntity`), a `Remote` interface
   returning `RemoteWrite`, a sync class with **scope-correct queries**, repository impl, Hilt bindings.
4. **Register with the shared infrastructure** (Hilt multibindings, nothing to edit in the coordinator):
   - `@Binds @IntoSet abstract fun bindXSync(impl: FirestoreXSync): SyncModule` in `RepositoryModule`.
   - `@Provides @IntoSet fun xPendingSource(dao: XDao): PendingChangeSource = PendingChangeSource { dao.observePendingCount() }`
     in `AppModule`, plus the DAO provider.
   - Use `WriteTracker` (provided in `AppModule`) in the repository and `snapshotFlow`/`retryWithBackoff` in the sync class.
   - Notifications (if any) go through `data/notifications/` (one channel layer, one scheduler pattern).
5. `firestore.rules`: members-only, validate every field, immutable identity fields, server timestamps; personal data must
   require filtered queries. Add emulator tests in `rules-tests/tests/`. Update FIRESTORE_SCHEMA.md / SECURITY.md.
6. UI: screens + ViewModels (immutable state), empty/loading/offline states, strings in `strings.xml`, content descriptions.
7. Build + unit tests + lint + rules tests, test on the emulator, commit + push.
8. Tell the user to **re-publish the rules** (copy `firestore.rules` into Firebase console → Firestore → Rules → Publish,
   or `firebase deploy --only firestore:rules --project two-fold-aa1b8`). Rules are NOT deployed automatically.
9. A third synchronised collection now justifies extracting the near-identical scope-split listener code in
   `FirestoreReminderSync` / `FirestoreBucketSync` and the repository save/track logic into generic helpers (rule of three).
10. Date-only values (no time of day) are `LocalDate` in code and `YYYY-MM-DD` strings in Room/Firestore — never timestamps.

## Environment and tooling notes (Windows, Android Studio agent)
- Firebase project id: `two-fold-aa1b8`. `app/google-services.json` is git-ignored; never commit it.
- **Kotlin must stay at 2.4.0**: Firebase Auth needs metadata ≥ 2.4.0 and Hilt 2.61 cannot read 2.5.0. Revisit when Hilt updates.
- Build/test/lint (PowerShell, run from repo root, redirect to a git-ignored log then read it):
  `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug --console=plain *> gradle-out.log; "exit=$LASTEXITCODE"`
  Use `pty=false`, `waitMsBeforeAsync≈5000`, then `interact_shell wait` (the tool times out on long foreground commands).
  Check `BUILD SUCCESSFUL` / failures with grep on the log; exit code alone has been misleading under PowerShell.
- Rules tests: `cd rules-tests; npm.cmd test *> rt.log` (use `npm.cmd`; PowerShell blocks `npm.ps1`). Needs Node 20+ and Java 21+.
  The test files share one emulator DB, so they run with `--test-concurrency=1` (already in package.json).
- `git push` in PowerShell prints a scary `NativeCommandError`; it is harmless. Success shows `main -> main`.
- Emulator: "Medium Phone API 37.0" (`emulator-5554`). Deploy with the deploy tool (module `Two_Fold.app`, default activity).
  The emulator shows **no soft keyboard**, so do not press BACK to "hide" it (it closes the screen). The Android Studio
  project model sometimes shows stale red errors until **File → Sync Project with Gradle Files**; trust the command-line build.
- Device clock on the emulator can run differently from the host clock; poll screenshots rather than trusting `Start-Sleep`.
