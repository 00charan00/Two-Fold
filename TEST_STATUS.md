# Two Fold: what has been tested, and what has not

Written so a new session (or the user) can see at a glance how far each part has been **proven**, not just built.
Update this file in the same commit as any change. Be honest: "built" is not "tested", and "unit-tested" is not "seen
working on a phone".

## Levels used below

| Level | Meaning |
|---|---|
| **Rules** | Firestore security rules checked by emulator tests in `rules-tests/` (`npm.cmd test`). |
| **Unit** | JVM unit tests (domain logic, validation, repositories against fakes). `.\gradlew.bat testDebugUnitTest`. |
| **Build/Lint** | `assembleDebug` + `lintDebug` succeed. |
| **Migration** | The Room migration SQL was compared with the exported schema JSON. NOT the same as running it on a phone. |
| **Live** | Seen working on an emulator (one phone) by a person or the agent. |
| **Two-phone** | Seen working across two emulators/phones signed into the same space. |
| **None** | Not tested at all. |

## What exists for tests at all

- Firestore rules: 266 emulator tests, all passing (last run with the subscription rules).
- Unit tests: all passing at the last run, no failures or errors.
- Instrumented tests (Room DAO, real migrations on a device, Firestore error mapping): **none exist**.
- Compose UI tests and ViewModel tests: **none exist** (the screens and view-models are only exercised by hand).
- The `adb` tool hung while two emulators ran, so nothing built after Module 4 stage 3 has been seen on a device.

## Per area

| Area | Rules | Unit | Build/Lint | Migration | Live | Two-phone |
|---|---|---|---|---|---|---|
| Auth, pairing, invites | yes | partly | yes | n/a | yes | yes |
| Sync engine (offline queue, status bar) | yes | yes | yes | yes | yes | partly |
| Module 1 Reminders (incl. notifications) | yes | yes | yes | yes | yes (notification delivered) | **no** |
| Module 2 Bucket list and wishlist | yes | yes | yes | yes (installed over v1) | yes (create, complete, delete) | **no**; editing and "Just me" not exercised |
| Module 3 Travel: trips, itinerary, packing, budget | yes | yes | yes | yes | yes (before the Group A additions) | partly (trip, expense, delete) |
| Module 3 Group A additions (trip status, itinerary end time + reorder, packing categories, expense notes + breakdown, template editing, uncheck all) | yes | yes | yes | SQL checked only; build installed over existing data and started | **partly (2026-12-30)**: trip status, packing categories, uncheck all, expense notes + breakdown seen. Itinerary end time + reorder and template editing not seen | **no** |
| Module 4 Office: calendar, patterns, holidays, leave (month view) | yes | yes | yes | yes | yes, one emulator | **no**; partner row never seen with real data |
| Module 4 Group A additions (week + agenda views, filters, casual + custom leave, holiday and partner-leave notices, partner-change alerts) | yes | yes | yes | SQL checked only | **partly (2026-12-30)**: month, week and agenda views show real data (partner's annual leave appears in both); filter controls render. Not exercised: applying filters, casual/custom leave, notices and alerts | **no** |
| Module 4 notifications (leave tomorrow, morning note, alarms) | n/a | yes (planner, change detector, codec) | yes | n/a | **no** | **no** |
| Module 5 Places (scope, planned date, categories, filters, map link) | yes | yes | yes | build installed over existing data (v12 to v13) and started; older steps SQL-checked only | **partly (2026-12-30)**: add with a map link, "Open in Maps" launched the Google Maps app with the saved link, mark visited + Undo; planned date, ratings, favourites and filters not exercised | **partly**: place synced to the partner and was marked visited and deleted from there |
| Module 6 Watchlist | yes (21 tests) | yes (40 tests) | yes | SQL compared with `13.json`; the new build also installed over existing data on both emulators and started normally | **yes, 2026-12-30 (see below)** | **yes** for add, status change, sync and "Just me" privacy |
| Module 7 Subscriptions (B2, core; renewal reminders B2b not built) | yes (18 tests; **rules not published yet**) | yes (17 tests: anchor/month-end, equivalents, overview, ordering, upcoming, validation) | yes | SQL compared with `14.json`; build installed over existing data (v13 to v14) and started | **partly (2026-12-30, 5554 only)**: add form with calculated hint, list card, overview, mark renewed + Undo (31 Jan to 28 Feb), delete. The server refused every write because the rules are unpublished, so sync was NOT seen | **no** |
| Home dashboard (B3) | n/a (reads local data only) | yes (greeting, recent, bucket progress: 4 tests) | yes | n/a (no schema change) | **partly (2026-12-31, 5554 only)**: greeting, both names, date, overdue reminder with quick complete + Undo, trip countdown, schedule card ("You today: Office"), empty states for bucket, watchlist and subscriptions. Not seen: bucket progress with data, watchlist and subscription data, recent list, free-day line with real data, cards opening their modules | **no** |
| Backup / Restore (B4) | n/a | yes (17 tests: file format, every entity round trip, restore planner rules) | yes | n/a | **partly (2026-12-31, 5554)**: Save a backup opened the system file picker and wrote a valid 4.8 KB JSON file with real data and no secrets. Restore **seen working**: a test file with 1 new and 1 existing trip showed "add 1, already here 1, skipped 0", confirming added it as "Added by you", it appeared on Home and in the trip list with no refused write, and it was deleted again. A bug found only on the phone (Android lists a class's fields in a different order from the JVM, which broke building records by position) was fixed by reading columns by name | **no** |

## Live test log
### 2027-01-01 (later still): App visits (user's extra request, More tab; Room v21): BUILT, UNIT- AND RULES-TESTED, NOT YET SEEN LIVE
- `appVisits` collection (owner, server time; never edited, owner-only delete, no partner approval); `AppVisitCoordinator` logs on every app foreground and self-purges this phone's own entries once they are outside the retention window (kept through the end of the next calendar day). Shown to both partners in the More tab ("`<partner>`'s app activity"), always on, no setting to disable.
- Automatic: `AppVisitLogicTest` (6 tests, incl. a time-zone case); 373 rules tests pass (`appVisits.test.js`, 6 new: create/read/delete ownership, no client time, no edits, non-members refused); build, full unit suite (1004 tests) and lint all pass.
- **NOT seen live** (needs the user to publish `firestore.rules` first): today's timestamps appearing on both phones, the count updating live, an entry disappearing on the day it expires.
### 2027-01-01 (later): item 21 leftovers and the new period form: SEEN ON SHARU'S PHONE (5556)
- Office week, agenda and month views; packing list groups by category; template save, edit, delete (partner approved on the other phone); itinerary start and end time; expense notes in the list; Open in Maps opens Google Maps. The new "Add past period" form (one day plus Add next day) is built and unit/lint-clean but was not opened on a phone.
### 2027-01-01: Tasks 39-53 (full two-emulator test, fixes): SEEN ON BOTH PHONES, details in `bugs logged.txt`
- Seen: Home layout, tab navigation resets, 8 icons on one calendar day, safe days shown on both phones, period delete, Custom category syncing, approved delete and "Keep it", vault (login shared, wrong PIN refused, right PIN reveals), app lock, Sync now ("Done"), green dot and Wi-Fi-off icon, dark theme, long titles, empty-form errors.
- Fixed after the test: Calendar tab label, hidden summary cards, one-day period wording, dark-theme drops, backup folder name, slimmer sync strip. Later: a new past period starts as one day with "Add next day" in the form; the history card has no add button.
- NOT seen: emoji typed on a phone (adb cannot type it; unit-tested), orange and red sync indicators, vault passphrase change and restore, real fingerprint, notification timing. Unit tests and lint pass; rules tests 367 pass (not re-run since).
### 2027-01-01: Password vault (an extra, not a plan item; Room v19): BUILT, RULES-TESTED, ONLY THE SET-UP SCREEN SEEN
- Automatic: 361 rules tests pass (new `vault.test.js`: meta create-once/keyId-immutable/no delete, entries owner-only and shape, delete only with the partner's request, alone-in-space, missing doc); 970+ unit tests (new `VaultCryptoTest`: round trip, wrong passphrase, wrong entry id, tampering, validation; backup now 24 tables); lint 0 errors.
- Seen on Sharu's emulator (5554): Explore shows the "Password vault" card, it opens on "Set up your vault" (two passphrase fields, the no-recovery warning). Screenshots of that screen are black on purpose (FLAG_SECURE works).
- **NOT seen** (needs the user to publish `firestore.rules` first, otherwise the server refuses the vault): creating the vault, unlocking on the second phone, add/edit/copy/reveal with the phone PIN, delete approval flow, backup + restore of the vault table, change passphrase.
### 2027-01-01: Every calendar legend is folded by default: SEEN ON SHARU'S PHONE
- A `LegendBar` (ui/components/CalendarMarkers.kt) sits under each calendar: the (i) icon, the word "Legend", a small icon preview and an arrow. It starts CLOSED; a tap opens the full key and the arrow flips. State lasts while the screen is shown (`rememberSaveable`), so it is closed again next time. Used by: Home > Our calendar and Home > This week (`CalendarKey`), the Office calendar (its "Top row: you" line stays visible, the icon key folds), and the period calendar (its own legend, also shown on his Her cycle view, previewed with the four swatches and the phase bars). Build, lint (0 errors) and all unit tests pass (no new tests: a screen-only change).
- Seen: This week folded and opened (Home); the period calendar folded. Not seen: the Office calendar and the full-month calendar folded (same component), his phone, 200% text (the preview is clipped to the free width).
### 2027-01-01: Calendar markers are icons (his blue, hers pink, shared half and half) with a key under every calendar: SEEN ON BOTH PHONES
- Replaced the dots and letter chips with icons: office building, house, sofa (day off), beach umbrella (leave), party popper (holiday), a drawn capsule (medication; Material has only a pill bottle), aeroplane (trip), event (trip plan), bell (reminder), flag (bucket list), pin (place), clapper (watched), card (renewal), cake (birthday), heart (special day), red drop (period, unchanged). Colour = whose: his blue, hers pink, shared things half pink / half blue; it follows who holds the phone (Girl/Boy), so pink is hers on both phones. Someone who has not chosen yet keeps the old rose and lavender. A key (icon + word, no colour explanation) sits under: Home > Our calendar, Home > This week, and the Office calendar. The period calendar was left as it was (it has its own key).
- New: medication on the calendar (one capsule per person on every day a dose is due, a small green tick when every dose that day was recorded as taken), birthdays take their person's colour, the day list shows each entry's icon (and Taken / Skipped for doses). A cell shows up to 6 icons, then "+N".
- Pure rules in `domain/model/CalendarMarkers.kt` (one icon per kind and person, order, tick), tests `CalendarMarkersTest` (6). Build, lint (0 errors), 958 unit tests, 0 failures. No rules change.
- Seen: Sharu's phone: full January calendar, week strip and Office calendar; testc1's phone: the same calendar with the colours swapped to his point of view (his capsule blue, his bell blue). Not seen: dark theme, 200% text, a cell with more than 6 icons, a skipped dose, the half-and-half dot on the filter chip.
### 2027-01-01: Love notes last one day + his read-only period history: SEEN ON BOTH PHONES
- **Love notes expire.** A note lasts for the day it was written or last rewritten (by the viewing phone's clock) and is gone when that day ends. Each phone deletes its OWN note (`LoveNoteExpiry`, `LoveNoteRepository.deleteMineIfFromEarlierDay`): at app start and again just after every midnight while the app runs. Only the writer can delete (server rules), and there is no server job on the free plan, so a phone that is never opened keeps its old note on the server until it is opened; both phones HIDE any note from an earlier day meanwhile (`LoveNoteLogic.current`). The card says "A note lasts for one day and disappears when the day ends." No rules change. Build, lint (0 errors) and all 952 unit tests pass. Tests: `LoveNoteDayTest` (3), two new repository tests (earlier day deleted / today kept / partner's never touched). Seen: after installing, Sharu's old "Dinner tonight?" (written on 31 Dec) vanished from her card and from his phone, and his phone's local database holds only his own note from today (so the server delete reached it). Not seen: the midnight run while the app stays open (the logic is unit-tested), a note written at 23:59.
- **His Her cycle screen now lists her past periods** as the same week-style cards (drops per day), with no delete button and not tappable; empty state "No periods have been logged yet.". Seen on testc1's phone (1 Jan and 31 Dec periods with three drops each).
### 2027-01-01: Period history shows each day as drops (user's design) + past-period end-date fix: SEEN ON SHARU'S PHONE
- Health > Period > History: every past period lists "Day 1, Day 2 ..." with the flow as drops (light 1, medium 2, heavy 3, spotting one small outlined drop, "None" written out, a dash when nothing was recorded; a period with no flow at all says so). Seen with the 1-5 Oct period (1, 3, 3, 2 drops, then None) and two one-day heavy periods. Spotting was not seen on a real day. Screen-reader text is "Day 2, Heavy". Build passed; the full unit tests were not rerun for this screen-only change (earlier run: 947, 0 failures).
- "Add a past period": picking the first day now moves the last day to 5 days later (never past today) until the last day is chosen by hand (seen: 10 Nov gave 14 Nov). Before, the last day stayed on today.
### 2027-01-01: Floralis integration, step 12 (app lock with the phone's own screen lock): SEEN ON SHARU'S PHONE (5554, PIN only)
- Automatic: build, lint (0 errors), 947 JVM unit tests, 0 failures (the lock timing rules were already covered by the 6 `LockPolicyTest` tests). No rules or schema change. New library: `androidx.biometric:biometric:1.4.0`.
- Setup: both emulators got the screen PIN 1234 (`adb shell locksettings set-pin 1234`; an emulator only has a PIN, no fingerprint sensor).
- Live: More > App lock > switch: the system prompt "Turn on the app lock" appeared, the PIN turned it on and the app stayed unlocked on More. Leaving for 70 s and returning showed the lock cover. Cold start (fresh install) showed the prompt at once. Cancel left the lock screen quiet (no repeated prompt); leaving and returning asked again. The PIN unlocked back to the same More screen. Turning the lock off asked for the PIN, and the switch ended off. No screenshot of the locked state exists on purpose: `FLAG_SECURE` is on while locked (checked through `uiautomator` text instead).
- Found and fixed live: after returning to a locked app the prompt did not come back by itself (only the Unlock button); now it asks again on return unless the person just pressed Cancel.
- NOT seen: a real fingerprint, a phone without a screen lock (the lock would switch itself off), the 60 s boundary exactly, his phone, 200% text on the lock screen, a file picker longer than 60 s.
- Test data left: the screen PIN 1234 on both emulators; the app lock is OFF on Sharu's phone.
### 2027-01-01: Floralis integration, step 11 (backup and restore): SEEN ON SHARU'S PHONE (now emulator-5554; ports swapped again)
- Automatic: build, lint (0 errors), 947 JVM unit tests, 0 failures (`BackupSecurityTest` 9 new: checksum survives write/read, changed value refused, old file without checksum opens, encrypt/decrypt round trip, two encryptions differ, wrong password, changed ciphertext refused, pruning only touches `twofold-auto-*`, file names). No rules or schema change.
- Live: More > Automatic backup: set a password (two fields, buttons stay above the keyboard), chose Documents in the system folder picker (Allow), the job ran by itself and wrote `twofold-auto-2027-01-01-encrypted.json` (only the encrypted envelope, no readable data); "Back up now" wrote `... (1).json` instead of overwriting. Restore from a backup > that file: asked for the password, "wrongpw" gave "That is not the right password, or the file was changed.", "secret1" opened the preview (everything "already here", nothing added), cancelled.
- Bug found and fixed live: returning from the file picker after more than 5 s dropped the app on Home and lost the result (session restarted at Loading). After the fix the password dialog appeared after waiting 8 s in the picker.
- Test data left: two encrypted auto backups in Sharu's Documents folder, automatic backup ON (daily) with the password set on her phone.
- NOT seen: manual save with a password, the weekly job, pruning on a phone, adding records from an encrypted file, his phone.
### 2026-12-31: Floralis integration, step 10 (Home redesign): SEEN ON TWO EMULATORS
- Automatic: build + lint (0 errors) + 938 JVM unit tests, 0 failures (`ComingUpLogicTest` 5, `BuildHomeTodayTest` 3 new). No rules or schema change.
- Her phone (5556): hero with floating hearts, Today (leave today, period day 1 with a drop, next period in 28 days estimate), love notes, Coming up (birthday, leave today, Wedding leave 4 Jan), This week (drop on today, O/H chips, dots), For you (Vitamin DD dose), Quick add (+Reminder opened the new-reminder form), Planner at a glance expanded: every old card still there. His phone (5554): same screens, "Her cycle" label, partner leave shown as "Sharu: Casual", no Log period button.
- NOT seen: Place and Log period buttons, the boy's For you, 200% text, system animations off, the stagger animation as motion (only the end result).
### 2026-12-31: Floralis integration, step 9 (his view of her cycle): SEEN ON HIS EMULATOR
- Automatic: build + lint + 929 JVM unit tests (no new unit tests: the change is a read-only switch in the UI). No rules or schema change.
- His phone (5554): Health > Her cycle shows her calendar (31 Dec period day, expected 28 Jan 2027, low confidence, phase today), a "View only" line, no safe-days card; the day dialog says "Period day, Heavy flow." with no flow buttons. Her phone unchanged.
- NOT seen: longer history, 200% text, her phone after the wording change.
### 2026-12-31: Floralis integration, step 8 (combined calendar): SEEN ON TWO EMULATORS
- Automatic: build + lint + 929 JVM unit tests (`HomeCalendarPeriodOfficeTest` 4 new). No rules or schema change.
- Sharu's phone (5556): Home > Our calendar, December 2026: O/H chips per working day (mine pink, his lavender), a one-day Off dash on the 26th, a red drop on 31 Dec (her period), day list "Period day, Period, Mine". His phone (5554): same cells with colours swapped, "Period day, Period, Sharu's". After the first look the cells were top-aligned (rows were uneven).
- NOT seen: Office line in the day list on a normal working day, 200% text, new filter chips toggled.
### 2026-12-31: Floralis integration, step 7 (insights and yearly report): SEEN ON TWO EMULATORS (thin data)
- Automatic: build + lint + 926 JVM unit tests (`BuildInsightsStateTest` 3 new). No rules or schema change.
- Sharu's phone (5556): Health > Stats > Trends (range chips, "Log at least 3 periods" note, empty cycle chart, period-length bar) and Year (2026 chip, "1 period logged", 12-month bar chart). His phone (5554): same Stats section, same numbers. Fixed after the first look: "1 days" now "1 day" (plurals), tab label "Insights" was cut off so it is "Stats".
- NOT seen: charts with 3+ real cycles, 200% text on Stats.
### 2026-12-31: Floralis integration, step 6 (weight, height, BMI, medication, reminders): SEEN ON TWO EMULATORS
- Automatic: build, lint (0 errors), **923 JVM unit tests** (901 + 22: `BuildPersonBodyTest` 6, `BuildPersonMedsTest` 5, `HealthReminderPlannerTest` 10, one more in the due-day rule tests). No rules or schema change.
- Sharu's phone (5556): Health > Body: set height 160 (saved), logged 58.5 kg, got BMI 22.9, Normal range, the Asian-adult point shown separately, next weigh-in due 31 Jan 2027. Health > Meds: added a medication, marked Taken (chip selected), changed its time with the time picker, un-marked Taken; the alarm moved to today's new time. **A real notification arrived** ("Time for Vitamin DD / Planned for 19:55. Open Health, then Meds, to record it."), after granting the notification permission with `adb shell pm grant` (the reinstall had reset it).
- testc1's phone (5554): his Body tab shows his own empty page and, under "Sharu's", her 58.5 kg and BMI 22.9 with "Only Sharu can change this" and no buttons; his Meds tab shows her medication with "Today: taken at 19:42". `dumpsys alarm` shows a health alarm on Sharu's phone only: his phone has none (he has no medication), so reminders do not cross over.
- Found while testing: the soft keyboard covers a dialog's Save button (same as other dialogs; hide it with the Back key first). The dose alarm is the inexact kind on this emulator (exact alarms are not allowed), so it fired about 3 minutes after 19:55, as for the other reminders.
- NOT seen: the weigh-in notification itself (planner unit-tested; alarm armed), editing or deleting a weight on a phone, a medication ending or being weekly, 200% text size on Body and Meds, a boy saving his own weight (his screen is the same code, his phone only viewed).
### 2026-12-31: Floralis integration, step 5 (cycle calendar, predictions, safe days): SEEN ON ONE EMULATOR (Sharu, 5556)
- Automatic: build, lint (0 errors), **901 JVM unit tests** (867 + 34: `CycleCalendarTest` 23, `CycleCalendarViewModelTest` 6, `SafeDayWordingTest` 5). No rules or schema change.
- Seen: Health > Calendar month grid; today ring; tapping a day opens the dialog (logged day with flow chips and "Not a period day"; estimated ovulation and expected-period days say "estimate"); next-period card; ovulation day and phase bars in the next month; safe-days switch off by default, confirmation dialog, then the reason "Log at least 3 full cycles" (no dots, correct for one logged period); switching it off again; testc1's phone still shows the boy note.
- Found and fixed: grey phase bars on out-of-month days (a transparent colour dimmed turns black), and "28 Jan 2027 to 28 Jan 2027" for a one-day period (now one date).
- NOT seen: safe-day dots with 3+ real cycles (unit-tested only), 200% text on this screen, tapping a day to actually change the flow (the dialog was opened, not saved).
### 2026-12-31: Floralis integration, step 4 (the period area for her): SEEN ON TWO EMULATORS
- Automatic: build, lint (0 errors), **867 JVM unit tests** (849 + 18 new: `PeriodViewModelTest` 17, one more in `PeriodRepositoryImplTest` for "no dates in the future"). No rules or schema change.
- Phones: the emulator ports swapped during a pause (AVD `Medium_Phone_API_37.0` = Sharu, now on 5556; AVD `Partner_Phone` = testc1, now on 5554). Identify a phone by `adb -s <id> shell getprop ro.boot.qemu.avd_name` or by the Home greeting, never by the port number.
- Seen on Sharu's phone: Health tab shows the period area; "Period started today" gives "Period in progress, day 1"; flow chips (Light, then Heavy; selection remembered after restarting the app); "Period ended today" turns it into a closed one-day period ("1 day, Heavy"); "Add a past period" that overlaps is refused inside the dialog ("This overlaps with a period you have already logged."); a valid 1-5 Dec period chosen with the date pickers saved ("5 days"); delete asks for confirmation and removes it; everything ended with "All changes synced" (the server accepted every write). At 200% text size the screen lays out cleanly.
- Seen on testc1's phone: his Health tab shows "Her cycle is coming here" (no buttons). Her period reached his phone: his local database held her period (owner = Sharu's uid, 2026-12-31 to 2026-12-31, flow HEAVY, `pendingSync` 0), read by copying `twofold.db` out with `adb exec-out run-as ... cat` and opening it with Python's sqlite3 (the emulator has no sqlite3 command).
- Found and fixed while testing: the history card showed "Medium" for a period with no recorded flow (it was only the default); the "Heavy" chip was cut off (now wraps); the dialog's error message was hidden below the list of days (now at the top).
- NOT seen: the boy being refused on a phone (he has no button; covered by rules tests and `PeriodViewModelTest`), a period left open for more than 14 days, a new sign-up. Not instrumented-tested: the new screens have no Compose test of their own.
### 2026-12-31: Floralis integration, step 3 (Explore hub and Health tab): SEEN ON ONE EMULATOR (5556)
- After the user published the rules: 5556 shows "All changes synced" and the log has no PERMISSION_DENIED (so the step 2 collections are accepted by the server; still no screen writes to them).
- Automatic: build, lint (0 errors), unit tests (new: `TopLevelDestinationTest` 3, `BackupLabelsTest` 1). No rules or schema change.
- Seen on 5556 (testc1, installed over the old build): bottom bar reads Home, Planner, Explore, Health, More; Explore shows the two cards; Places opens with a back arrow and its data (Marina Beach) and the arrow returns to the hub; Watchlist opens with its data and returns; the Watchlist card on Home opens the Watchlist; the add form opens from its button and system back goes form to list to Home; the Health tab shows the honest "being built" card with no button. At 200% text size all five tab names fit without breaking and the hub cards wrap cleanly; font scale reset to 1.0 afterwards.
- NOT done: 5554 (Sharu) has the new build but is signed out, so nothing was checked there; the tab bar is local navigation so a two-phone check adds nothing for this step.
- Tool note: long multi-step adb scripts time out in one call; keep each call to a few actions. The title bar of a sub-screen sits below the sync bar (back arrow at about y=232 on a 1080x2400 screen), so a tap at y=130 hits the sync bar instead.
### 2026-12-31: Floralis integration, step 2 (periods and health data, Room v18): BUILT, UPGRADE SEEN, SYNC NOT SEEN
- Automatic: build, lint (0 errors), **845 JVM unit tests** (808 + 37 new: `CycleMappingTest` 7, `HealthRepositoryImplTest` 17, `PeriodRepositoryImplTest` 13; `BackupTest` extended to 23 tables incl. decimals), **342 rules tests** (316 + 26 in `health.test.js`), **11 instrumented tests on emulator 5554** (`MigrationTest` now 4 incl. a real v17 to v18 upgrade that writes and reads periods through Room; `LoveNotesCardTest` 6; `ExampleInstrumentedTest` 1). All pass.
- Mutation check of the rules: turning the "is a Girl" test into `true` made exactly the 3 tests about the boy / a member without a gender / the boy's cycle length fail; reverted.
- Seen on emulator 5556 (testc1, real data): the new build installed over the old one; the database upgraded 17 to 18 and Home showed everything as before (love note, Pondicherry trip, Sharu's birthday from step 1). The banner "Can't reach the server. Retrying..." is shown because the rules are not published yet: the six new listeners get PERMISSION_DENIED.
- NOT seen: anything syncing (needs the rules published and, for periods, Sharu to have a gender saved on the shared record), because no screen uses these records yet.
- Glitch seen once: right after the install, `screencap` returned a blank cream page for a minute while the UI dump showed the full Home; a force-stop and relaunch rendered normally. Not reproduced; treat a blank screenshot after an install as the emulator, but relaunch before trusting it.
- Side effect: the instrumented tests uninstalled the app from 5554 again; it was reinstalled (Sharu is still signed out there).
### 2026-12-31: Floralis integration, step 1 (profile: gender, birthday, commitment date): BUILT, PARTLY SEEN
- Automatic: build, lint (0 errors), **808 JVM unit tests** (791 + 17 new: `AboutYouTest` 10, `AboutYouSharingTest` 7), **316 rules tests** (300 + 16 new in `profile.test.js`), all pass. Rules NOT published yet.
- Seen on emulator 5556 (testc1, an existing account, new build installed over the old one): the "Finish your profile" card shows on Home; its dialog opens with the gender chips, birthday, and the day-you-got-together field pre-filled with the couple's existing "Together since" (31 Dec 2023) and a note to confirm it; Save with nothing chosen shows "Choose Girl or Boy."; Cancel closes it; no crash in the error log. 5554 got the same build (Sharu is signed out there).
- NOT seen: the new sign-up fields on a brand-new account, saving (refused by the old server rules until published), the gender reaching the partner, the shared birthday record appearing on both Homes. The transaction code (`saveAbout`) has no automatic test (it needs Firestore).
### 2026-12-31: Floralis integration, step 0 (foundations): UNIT-TESTED ONLY, nothing on a device
- Pure Kotlin ports only (`domain/cycle`, `domain/health`, `domain/insights`, `domain/Dates`, `security/LockPolicy`); no screens, no storage, no rules, no schema change, so nothing for a phone to show yet.
- Automatic: `assembleDebug`, `testDebugUnitTest`, `lintDebug` pass: **791 JVM unit tests (678 before + 113 new), 0 failures**, lint 0 errors (55 warnings, none from the new files; the same Compose BOM / org.json notes as before). 300 rules tests re-run and all pass (no rules change).
- New test classes: `CycleEngineTest` 11, `DailyFlowTest` 11, `PeriodDayEditTest` 17, `PhaseCoverageTest` 3, `SafeDayTest` 3, `FertilityEstimatorTest` 20, `BmiTest` 20, `MedicationScheduleTest` 7, `DatesTest` 3, `InsightsTest` 6, `YearlyReportTieTest` 6, `LockPolicyTest` 6.
- Installed over the existing app on both emulators (`adb install -r`, 5554 and 5556): both started, process alive after 8 s, no FATAL or app errors in the error log. Nothing new is reachable from the screens, so nothing else could be seen.
- Libraries (biometric 1.4.0, documentfile 1.1.0) were compiled, dexed and linted with Kotlin 2.4.0 using a throwaway file, then removed again. kotlinx-serialization stayed at 1.7.3. Details in `CYCLE_INTEGRATION_PLAN.md`.
- Lesson: two Gradle runs writing the same log file at once block each other (the second cannot open it) and make you read the first run's stale result. Wait for the first run, and use a new log file name for a fresh run. An edit made through the IDE tools may not be on disk for a few seconds; a build started straight after can use the old file.
### 2026-12-31: item 22 (final polish), 5554 + 5556
- Automatic: build, lint, **678 JVM unit tests** (new: `ImportantDateRepositoryImplTest`, `LoveNoteRepositoryImplTest`, `ImportantDatesViewModelTest`), **10 instrumented tests on emulator 5554** (`gradlew connectedDebugAndroidTest`): `MigrationTest` x3 (builds a v1 database from `1.json`, opens it with all 16 migrations, Room validates the schema, a v1 reminder survives, the chain has no gap) and `LoveNotesCardTest` x6 (Compose screen test). 300 rules tests unchanged.
- Dark theme (5554): Home, calendar and Office month screens readable, colours distinct. Not checked in dark: dialogs, Places, Watchlist, Subscriptions.
- Large text, 200% (5554/5556): FOUND + FIXED three bugs (seen fixed on 5556): tab names broke mid-word ("Plann-er"), calendar days 10-31 lost their second digit, the "Bucket list" segmented button overflowed. Left as is: the "Priority: Any" filter chip wraps to two lines.
- Tap sizes: scanned Home, Explore, Watchlist, More: nothing under 48 dp except chips clipped at the edge of a scrolling row. Icon labels reviewed in code: every unlabelled icon is decorative next to visible text.
- Themed icon: drawn (crescent moon, sun with rays, heart) and rendered in the preview in light and dark; NOT seen on the emulator launcher (its themed-icon switch did not respond to my command), so check it on a real phone with Settings > Wallpaper & style > Themed icons.
- WorkManager `AlarmRepairWorker`: scheduled (12 h, unique, KEEP); NOT seen running (the first run is hours away). Its code path is the same as the restart/time-zone re-plan that was seen working.
- SIDE EFFECT: running the instrumented tests uninstalls the app from the emulator they run on, which signed Sharu out of 5554 and removed its local copy (the server data is untouched). The app was reinstalled, but Sharu must sign in again on 5554. Always run them against an emulator you do not mind wiping (`$env:ANDROID_SERIAL`).
### 2026-12-31: item 21 part 1, items 18-20 on TWO emulators (5554 Sharu, 5556 testc1): PASSED
- Upgrade: installed the new build over the older one on both phones (database v15 -> v17 by way of v16); both started, old data (Pondicherry trip) intact, no crash in logcat.
- Love notes (R4): wrote a note on 5554 (35/280 counter), it appeared on 5556 as "From Sharu, for you"; hearted it on 5556 (heart shower seen mid-animation, heart filled, synced); 5554 showed "testc1 sent you a heart for this"; changed the note on 5554 -> new text on 5556 and the heart cleared on both. Not tried: Remove.
- Special days (R3): set Together since = 31 Dec 2023 by typing in the date picker -> "3 years, 0 months, 0 days", "1096 days together" (correct, 2024 is a leap year); 5556's Home greeting showed "Happy anniversary! 3 years of us."; added "Birthday of testc1" on 2 Jan 1998 -> "Birthday · Jan 2, 2027", "29 years", "In 2 days", shown on 5556's Home card and in 5556's calendar on 2 Jan ("Special days · Shared"); reminder set to "14 days before" on 5554 -> real notification "Birthday of testc1 is in 2 days" / "That is 29 years. Make it a lovely one, together." on channel Special days; `dumpsys alarm` shows one DATE_FIRE alarm. Not tried: editing or deleting a special day (approval), Other/one-off dates.
- Celebration (R2): ticking a bucket item showed the heart shower and "A dream ticked off! ... is done." with Undo. The Reminders screen uses the same overlay but was not ticked live.
- Bugs found and FIXED (seen fixed on 5554): "Anniversary" was cut off to "Anniversa" in the add dialog (now wrapping chips); after ticking the last bucket item the To do list said "Nothing matches these filters" (now "Everything is done! ...").
- Approved delete of a special day (new `importantDates` kind, published rules): Delete on 5554 -> "Asked your partner to approve deleting ..."; 5556 Home showed "Waiting for a yes / Sharu wants to delete special day ..." with Delete it / Keep it; Delete it -> gone on both phones, request card gone, no refusal.
- Offline then reconnect: 5554 lost its connection to Firestore (ECONNREFUSED in logcat, "Syncing 1 change…" stayed); after airplane mode on/off the queued delete request was delivered and the bar went back to "All changes synced".
- Reminders two-phone + "Just me": created shared "Buy flowers" and Just me "Plan the surprise" on 5554 (Just me hint text correct); both appeared on 5556's Home; the Just me one's tick box is disabled on 5556, the shared one enabled; ticking "Buy flowers" on 5556 removed it from 5554's upcoming list within ~10 s.
- Item 21 part 2 (5554 + 5556, 2026-12-31):
  - Watchlist: added 3 titles, search "incep" -> only Inception; Genre filter (Sci-Fi -> Arrival + Inception), Language filter (Hindi -> only Zindagi Na Milegi Dobara), Order A to Z all work. (Genre and Language are only offered once titles have them.)
  - Places: added "Paradise Biryani" (been there, 4 stars, favourite) and "Marina Beach" (want to go); stats line "To visit: 1 · Been: 1 · Favourites: 1"; Favourites, Want to go, Been there filters and search "marina" all correct. Not tried: Open in Maps, planned date, two-phone for Places.
  - Subscriptions: added Netflix ₹649 monthly paid by testc1 on 5554 -> 5556 showed it as "Paid by you" with the overview "You: ₹649.00"; Mark renewed on 5556 moved the next billing from Jan 31 to Feb 28, 2027 (month-end anchor kept) and 5554 followed within ~10 s.
  - Backup: saved a backup (10.6 kB, 17 tables incl. important_dates 1, love_notes 1); the restore preview read it and offered to add 0 (everything already there). BUG FOUND + FIXED: the preview labelled the new kinds "Leave"; now "Special days" and "Love notes" (any future unlabelled kind shows "Other records").
  - Office: agenda filter "Home" listed only the Wednesdays; added Casual leave and an Other leave named "Wedding" -> leave screen shows both with the right names/dates; 5556 got the notifications "Sharu updated the schedule: Leave added: Wedding, Jan 4, 2027". Not tried: week view, holiday reminders.
  - Travel: two plans on Day 1, moved one up -> same order on both phones. Not tried: itinerary end time, packing categories, expense notes, template editing.
  - Reminders: ticking "Plan the surprise" showed the heart shower and "Well done, together!".
  - Time-zone change (Calcutta -> Tokyo -> back): alarms re-armed. Restart: with the app NOT opened, the office, renewal and special-day alarms were back after boot (the special-day alarm only exists while a yearly special day is in the future, so test it with one that is).
- Test-tool notes: `input keycombination 113 29` (select all) does not work in these text fields; use `input keyevent 123` (end of line) and FORWARD_DEL (112) / DEL (67). In the Material date picker, tap the pencil to type the date (MM/DD/YYYY on these emulators).
### 2026-12-31: love notes R4 (item 20): BUILT ONLY
Automatic checks pass: build, lint, 654 unit tests (new `LoveNoteLogicTest`; backup now 17 tables), 300 rules tests (new `loveNotes.test.js`, 9 tests). Room v16 -> v17 migration SQL matches the exported `17.json`; not installed over an older build on a device. NOTHING of item 20 has been seen on a device; it cannot sync until the user publishes `firestore.rules`. To check on two phones: write a note on A, see it on B's Home, heart it on B (heart shower), see "sent you a heart" on A, change the note on A (heart cleared), remove it.
The user published the item 19 rules (special days) on 2026-12-31.
### 2026-12-31: Together since + Important dates R3 (item 19): BUILT ONLY
Automatic checks pass: build, lint, 651 unit tests (new: `ImportantDatesTest`, `DateReminderPlannerTest`, backup now 16 tables), 291 rules tests (new: `importantDates.test.js`, 11 tests). Room v15 -> v16 migration SQL matches the exported `16.json`, but installing over v15 was NOT tried on a device. NOTHING of item 19 has been seen on a device, and it cannot sync until the user publishes `firestore.rules`. To check: set "Together since", add a birthday and an anniversary, see the Home line + card + calendar entry, set the reminder to "On the day" for a day that is today, delete (partner approval), two-phone sync.
### 2026-12-31: warm words and delight R2 (item 18): BUILT ONLY
Build, lint and unit tests pass. Celebration overlay (hearts, haptic) on Reminders and Bucket completion and the warmer wording have NOT been seen on a device yet; check on an emulator (tick a reminder and a bucket item, confirm the shower plays once and the snackbar reads "Well done, together!").
### 2026-12-31: romantic look R1 (item 17), emulator 5554
Unit: `ThemeContrastTest` (4 tests) checks the WCAG 4.5 ratio for the main text pairs in both schemes and for the rose heading on every time-of-day wash; it caught the evening wash being too dark for the heading, which was lightened. LIVE: the system start-up screen is a rose heart on cream; Home light shows the peach-to-blush "Good morning" wash with the cursive heading, "Sharu (red heart) testc1", blush rounded cards, heart on the Home tab; dark mode shows the plum background, soft-rose headings, gold labels and the dusk-tinted wash; the Planner heading is cursive. NOT seen: the afternoon and evening washes on a phone (only the morning one, the time was 8:47), the dark start-up screen, every other screen in the new theme (forms, dialogs, Office calendar, Watchlist), TalkBack/large-font checks of the cursive headings.

### 2026-12-31: subscription renewal reminders (item 16), emulator 5554 (+ 5556 for the delete test)
Unit: 10 planner tests (before/at/after the reminder time, missed-then-late, shown-once keys, changing the days, only active subscriptions, off, earliest wake-up, 0 days, range). Build, lint and all unit tests pass. LIVE on 5554: the bell on the Subscriptions screen opens "Renewal reminders" (switch + On the day / 1, 2, 3, 7, 14 days before; the first layout squeezed the chips and was fixed with a wrapping row); a subscription renewing on 2 Jan with the default 3 days showed a REAL notification at once: "RenewalTest renews in 2 days - Rs 649.00 will be charged on Jan 2, 2027." Also seen: "Keep it" (decline) removed the request and kept the subscription, and a second ask + "Delete it" on 5556 deleted the subscription (second kind of approved delete seen live). One "A change was refused" banner appeared on 5554 during a lossy network: the request had reached the server, the phone resent it, and the resend counted as an edit, which requests do not allow; harmless (the request still arrived) and the same thing can happen to older modules. NOT seen: the notification arriving by itself at 09:00 in the background, the setting on the partner's phone (5556 still ran the previous build), reboot / time-zone rebuild of the alarm, "On the day" / other day choices on a phone.

### 2026-12-31: approved deletes (item 15), both emulators, rules published
Rules: 280 emulator tests pass (every shared kind refused without a request, allowed for the other partner once the request exists, refused for the asker, children of a trip allowed while the trip's request exists, alone-in-space and "just me" need no approval). Unit: 7 gate tests (ask, ask twice, just me, no partner, approval deletes then removes the request, other kind with same id, remove) + repository tests pass through a fake gate; 623 unit tests in total, build and lint clean. Room v15 installed over existing data on both emulators and started. LIVE (Watchlist title): Sharu tapped Delete, the title stayed and the snackbar said it asked; Home showed "You asked to delete ... Waiting for testc1" with Cancel; testc1's Home showed "Sharu wants to delete title ..." with Delete it / Keep it; Delete it removed the title on both phones and the card disappeared, no refused write. A first run found a real bug (the gate read the app's Loading state as "no partner" and deleted locally while the server refused it); fixed and unit-tested. The emulators' network was slow and lossy, so the partner's card took about a minute to arrive. NOT seen live: Keep it (decline), Cancel my request, a trip with its plans/packing/expenses approved as one, the other eight kinds, approving while the item was already deleted. Backup does not include requests (they are transient).

### 2026-12-31: Home calendar (step 3 of the master plan, item 14), emulator 5554
Seen: the "Our calendar" card on Home with the three colour dots opens the full screen; month grid with today ringed, a lavender dot on 30 Dec for the partner's annual leave; tapping that day lists "Annual, Leave, testc1's" with a lavender bar; switching the partner's chip off removed the dot and showed "Nothing on this day with these filters" plus "Show everything again". Unit tests (6): colours by owner, done reminders skipped, trips clipped to the window, cancelled trips left out, leave and holidays, filters. NOT seen: rose (shared) and blush (mine) entries with real data, other months (the Pondicherry trip in January), dark theme, the second emulator, trip plans, places, watchlist and renewal entries. Not included on purpose: trip expenses and packing (not dated plans). The Home tab is not highlighted while the calendar is open (the calendar is its own route).

### 2026-12-31: visible Just me (step 2), two emulators, rules published
Seen: the partner (5556) saved a Just me reminder; it appeared on Sharu's phone (5554) labelled "testc1's Just me item. Only they can change it.", with its checkbox disabled (enabled=false), and tapping the row did not open it; the owner could still open it and delete it, and the deletion reached the other phone. Unit test: the partner's Just me reminders never ring. Rules tests (266) cover partner read allowed, partner edit/delete refused. NOT seen: the same for bucket list, places and watchlist rows (same code pattern), Home's disabled checkbox, the partner trying a refused write from a modified app. The "Just me" filter chip now shows both partners' private items, each labelled with its owner.

### 2026-12-31: INR (step 1 of the master plan)
Seen on 5554: the add-subscription form has no currency field, shows a rupee prefix and the calculated line reads "about ?1,23,456.50 a month and about ?14,81,478.00 a year" (lakh grouping). Unit tests cover the format (?1,23,456.50, ?1,00,00,000.00) and that every new record starts in INR. NOT seen: the trip budget dialog and expense form (code changed the same way). Old test data saved in USD (the Pondicherry budget and expense) still shows dollars, because changing a stored currency would silently change what the amounts mean.


### 2026-12-30: Watchlist on two emulators (5554 and 5556, same space, rules published)
Seen working: tab opens; add a title (all fields, TV series type); it appears on the other phone as "Added by <name>" with the
same details; status change from the list (Watched gets today's date, snackbar with Undo) reaches the other phone; stats card
counts; "Start watching" from the picker; status and type filters; rating (stars) and review saved from the edit screen; the
random picker chose only from "Want to watch" and showed the count; a "Just me" title synced for its owner and was NOT visible
or counted on the partner's phone; delete (with confirm) of shared and personal titles, single or after an edit.
Odd things seen: (1) after a dropped connection a status change took about 30 s to confirm and to reach the other phone;
(2) once a write was refused with PERMISSION_DENIED during a fast run of edits followed by deletes. I could not reproduce it
in 4 follow-up runs (add, status, rating and review, delete, Just-me add and delete: all clean). Most likely a delete reaching
the server out of step after the dropped connection, so `watchItems` and `places` deletes now allow a missing document (like
Office does). That rule change is unproven live. (3) The red "A change was refused ... Tap to dismiss" banner can stay on
screen until tapped, so a script that waits for "All changes synced" can be fooled by it.
### 2026-12-30 (later session): Travel Group A additions on emulator 5554
Seen working: trip status (Status dropdown with Planning / Upcoming / Ongoing / Completed / Cancelled; changed Upcoming to Planning, the trip page then read
"Planning · Starts in 21 days"); packing categories (category dropdown with 7 choices, list grouped by category with "0 of 1 packed" per group, item
added under Clothing); "Uncheck everything" (confirm dialog, then "1 item is back on the to-pack list"); expense notes (note shown under the title)
and the "Where the money went" breakdown card (Other: $30.00, 100% of the total); "testc1 owes you $15.00" for a $30 equal split.
NOT exercised this time: itinerary end time and reorder, template editing, the partner's phone for any of these.

### 2026-12-30: Places and Office (same two emulators)
Places: add (name, area, map link) saved and synced; "Open in Maps" opened the Google Maps app with the saved link; the partner's
phone received the place within about 10 s; "mark as visited" showed "Been there on <date>" and a snackbar with Undo; the partner
deleted it (confirm dialog) with no errors. Office: Planner > Office schedule opens; Month / Week / Agenda switch works and shows
both people's status for real days. Test-tooling lesson: never fire several background shell scripts at one emulator (their taps
and typing interleave and scramble forms); run one at a time.

NOT checked (Watchlist): sort orders A to Z / watch history on screen, genre / language / platform / added-by filters on screen, search,
the "Just me"/"Shared" filter, picker narrowing by genre/language, Undo on the snackbar, portrait only (no rotation), TalkBack.

## Things nobody has verified yet (do these before calling a module "done")

1. **Every Group A feature and the map link on a phone.** Open each screen, add/edit/delete, restart the app.
2. **Room migrations on a device.** Install the new build over an older one that has data (v8 to v13), confirm the app
   starts and old rows still show. Only the SQL text has been compared, never executed.
3. **Two-phone checks** for Reminders, Bucket list, Places, Watchlist, itinerary, packing and Office (the partner row,
   free days together, partner-change alerts).
4. **Office notifications** (morning note, "leave tomorrow", "holiday tomorrow", partner changed schedule) arriving in
   the background, plus reboot / time-zone rebuild of alarms.
5. **Edge cases around offline**: edit while offline, then reconnect; delete on one phone while the other is editing.
6. **Dark theme and accessibility** (TalkBack, large fonts) across every screen.
7. **The random picker** and every Watchlist filter/sort with real data on a phone.
8. **Rules published?** The user publishes `firestore.rules` by hand in the Firebase console. After each rules change
   they must publish again; unpublished rules show up as "sync failed" on the phone. Watchlist rules are NEW and not yet
   published as of this file's last edit.

## Test commands

```
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug --console=plain *> gradle-out.log; "exit=$LASTEXITCODE"
cd rules-tests; npm.cmd test *> rt.log
```

Check `gradle-out.log` for `BUILD SUCCESSFUL` and the XML in `app/build/test-results/testDebugUnitTest` for
`failures="[1-9]"` / `errors="[1-9]"`. Check `rules-tests/rt.log` for `# fail 0`.
