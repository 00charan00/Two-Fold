# Two Fold: the single master plan (whole project, from the start)

Rewritten 2027-01-01 after the password vault; **revised 2027-01-01 (later) with the user's new change list (emoji, custom values, navigation, period
fixes, sync indicator, delete icons, logo, and more). AWAITING THE USER'S APPROVAL: nothing in tasks 39 to 54 is started.**
This is the one table to look at to see where the project stands. Weights are points (a rough effort estimate, not exact). **Total 256 points** (238 original plan + 3 for task 55 + 15 for the new Office tasks 56 to 59).

**NEW (2027-01-01, later): Office schedule changes, tasks 56 to 59 (holidays per person, leave balance per year with half days and Earned leave, a usual week that changes every quarter and can alternate). PLANNED, ALL QUESTIONS ANSWERED, WAITING FOR THE USER TO SAY START: nothing in 56 to 59 is started.**
Update the Status column in the same commit as any change.
Details: `SPEC_CHECKLIST.md` (what was asked), `TEST_STATUS.md` (what is proven on a phone), `CLAUDE.md` (where we stopped,
how to work), `CYCLE_INTEGRATION_PLAN.md` (Floralis details).

**Rules status (2027-01-01): ALL rules are published, including the vault (`vaultMeta`, `vaultEntries`).** The user confirmed.

**Renumbering note:** the old items 37a to 37e are now tasks 39 (Home declutter), 50 (Sync now), 52 (full test pass), 53 (fix findings), 54 (docs).
Items 1 to 38 are unchanged.

## The table

| # | Item | Depends on | Pts | Done % | Status |
|---|---|---|---|---|---|
| 1 | Foundation: sign-in, pairing (invite code), sync engine, Firestore rules, tests | - | 12 | 100% | Done |
| 2 | Reminders with local alerts, repeats, Undo | 1 | 4 | 100% | Done |
| 3 | Bucket list and wishlist | 1 | 3 | 100% | Done |
| 4 | Travel planner: trips, itinerary, packing, budget and expenses | 1 | 9 | 100% | Done |
| 5 | Office schedule and leave (manual, no calendar integration) | 1 | 8 | 100% | Done |
| 6 | Places | 1 | 3 | 100% | Done |
| 7 | Watchlist and random picker | 1 | 4 | 100% | Done |
| 8 | Subscriptions (core) | 1 | 4 | 100% | Done |
| 9 | Home dashboard (first version) | 2-8 | 3 | 100% | Done |
| 10 | Backup and restore (first version) | 2-8 | 3 | 100% | Done |
| 11 | Docs, rules tests, unit tests so far | 1-10 | 4 | 100% | Done |
| 12 | INR (rupee) everywhere | 1-10 | 1 | 100% | Done |
| 13 | "Just me" visible to both, only the owner changes it | 1-10 | 3 | 100% | Done |
| 14 | Home calendar, colour coded | 1-10 | 5 | 100% | Done |
| 15 | Approved deletes (partner must say yes) | 1-10 | 8 | 100% | Done |
| 16 | Subscription renewal reminders | 8 | 1 | 100% | Done |
| 17 | Romantic look (rose/blush/gold, splash, heading font) | - | 2 | 100% | Done |
| 18 | Warm words and delight (celebrations, haptics) | 17 | 2 | 100% | Done |
| 19 | Together since + important dates with reminders | 14 | 3 | 100% | Done |
| 20 | Love notes (now last one day) | 1 | 1 | 100% | Done |
| 21 | Older live checks on both emulators | 1-10 | 6 | 100% | Done. The last six were seen on phone 5556 on 2027-01-01: Office week, agenda and month views, packing groups by category, saving, editing and deleting a template (delete needed the partner's yes), itinerary start and end time (12:00 PM - 1:00 PM), expense notes shown in the list, Open in Maps launched Google Maps |
| 22 | Final polish: dark theme, themed icon, WorkManager alarm repair, tests, README/ARCHITECTURE | 1-21 | 9 | 100% | Done |
| 23 | Sync button and last check | - | 0 | - | Moved into tasks 50 and 52 |
| 24 | Floralis step 0: foundations and ported logic | - | 8 | 100% | Done |
| 25 | Step 1: profile (gender, birthday, commitment date) | 24 | 8 | 100% | Done |
| 26 | Step 2: health data, Room v18, privacy rules | 25 | 11 | 100% | Done |
| 27 | Step 3: Explore hub and Health tab | 26 | 3 | 100% | Done |
| 28 | Step 4: period area for her | 27 | 9 | 100% | Done |
| 29 | Step 5: cycle calendar, predictions, safe days | 28 | 9 | 100% | Done |
| 30 | Step 6: weight, height, BMI, medication + reminders | 27 | 10 | 100% | Done |
| 31 | Step 7: insights and yearly report | 28-30 | 5 | 100% | Done |
| 32 | Step 8: combined calendar (periods + office), later icons and folded legends | 14, 29 | 7 | 100% | Done |
| 33 | Step 9: his read-only view of her cycle and history | 28, 29 | 4 | 100% | Done |
| 34 | Step 10: Home redesign and animations | 32 | 9 | 100% | Done |
| 35 | Step 11: backup with checksum, password encryption, automatic backups | 10 | 10 | 100% | Done |
| 36 | Step 12: app lock with the phone's PIN or fingerprint | 35 | 3 | 100% | Done |
| 38 | Password vault under Explore (AES-256-GCM, shared passphrase, owner-only edits, approved deletes, phone PIN to reveal/copy, backup table, Room v19) | 15, 36 | 3 | 100% | Built, rules published, 367 rules tests pass. Live-tested on two phones in task 52 (add, partner sees it, wrong PIN refused, right PIN shows the password). Passphrase change and backup restore of the vault were not tried live |
| **39** | **Declutter Home** (was 37a, approved earlier) | 34 | 1 | 100% | Done, seen on emulator 5554 |
| **40** | **Reject emoji input** in every free-text and category field | - | 1 | 100% | Done: one shared `EmojiGuard` + emoji-free text field used by all 26 screens, restore strips emoji; unit tested, typing emoji on a phone not tried (adb cannot type emoji), checked in task 52 |
| **41** | **Custom value option** in every dropdown/category (text field, not saved to the list) | 40 | 2 | 100% | Done for all category dropdowns (Bucket, Places, Expenses, Subscriptions, Packing items); stored as `other|text` on the item only, rules changed (re-publish needed), 365 rules tests pass. Not offered where a fixed choice is the point (repeat, status, frequency, units, flow, trip status, packing template rows). Seen on a phone in task 52 |
| **42** | **Navigation rules:** tab tap opens the section's default view; Home re-tap scrolls to top | 39 | 4 | 100% | Done, seen on emulator 5554 (Home scroll-to-top, Planner from Reminders) |
| **43** | **Fix calendar with more than 6 icons in a day** | - | 2 | 100% | Done: a day now shows up to 18 icons (was 5 + "+N"), seen with 8 icons on emulator 5554 |
| **44** | **Period cards:** hide date when flow is None, "Add next day" replaces "5 days / average" | - | 2 | 100% | Done: a day recorded as None is not shown on the card, the "N days" line is replaced by an "Add next day" button that asks for the flow (no None offered); unit tested, seen on a phone in task 52 |
| **45** | **Remove the safe-days disclaimer text** (and update its guarding test) | - | 1 | 100% | Done: the one-line text and its string are gone, the test now checks it is absent; the "Before you turn this on" confirmation is kept |
| **46** | **Safe days shown to both when she turns the switch on (synced setting), Health tab calendar only, never on Home** | 39, 45 | 3 | 100% | Built and unit/rules tested (Room v20, `safeDays` field); NEEDS YOUR RULES RE-PUBLISH before it works on phones, then seen on both emulators |
| **47** | **Delete icons with confirmation (and partner approval for shared items) on cards and every relevant place** | 15 | 5 | 100% | Done: delete icon + "Are you sure?" on reminders, bucket, trips, places, watchlist, subscriptions, expenses, itinerary items, special days, holidays, leave, medications, weights (shared ones also ask the partner; packing, periods and the vault already had icons). Seen on Sharu's emulator (Reminders) |
| **48** | **Redesign Health statistics** (clear labels, values, units, meanings) | 44 | 4 | 100% | Done: the Stats tab groups numbers into Cycle / Period cards; every number has a name, a value with its unit ("28 days") and one sentence saying what it means; every chart says what a bar is and its text carries units. Seen on a phone in task 52 |
| **49** | **Global sync-status indicator** (top right dot/hexagon/Wi-Fi-off, accessible text) replacing "All changes synced" | - | 3 | 100% | Done: green dot / orange blinking dot / red blinking hexagon with white ! / Wi-Fi-off icon at the top right of every screen, tap for details, spoken description, blink stops when system animations are off. Seen: green and Wi-Fi-off on emulator 5556 (orange and red not seen yet, task 52) |
| **50** | **"Sync now" button in the More tab** (was 37b) | 49 | 1 | 100% | Done: restarts the server connection, waits for the server to confirm, honest messages; seen "Done" on emulator 5556 |
| **51** | **App logo change** (the new sun and moon artwork) | - | 2 | 100% | Done: your sun and moon image is the launcher icon (adaptive, on night-sky navy) and the start-up screen; the themed (one-colour) icon keeps the crescent-sun shape. Seen in the app drawer on emulator 5556 |
| **52** | **FINAL full end-to-end test pass** on both emulators (see below) | 39-51 | 6 | 100% | Done 2027-01-01 on both emulators; results and bugs are in `bugs logged.txt` (8 bugs: 5 fixed, 1 improved, 1 not fixed on purpose, 1 not an app bug) |
| **53** | **Fix everything task 52 finds** (was 37d) | 52 | 3 | 100% | Done: Calendar tab label, hidden summary cards (Bucket, Places, Watchlist, Packing), one-day period wording, dark-theme drops, backup folder name |
| **54** | **Docs:** README, ARCHITECTURE, SECURITY, FIRESTORE_SCHEMA, BACKUP_FORMAT, TEST_STATUS, this plan (was 37e) | 53 | 1 | 100% | Done |
| **55** | **App visits (user's extra request, More tab):** both partners see when the other opened the app today and a count, always on, no setting to disable. `appVisits` (Room v21), rules + 6 tests, `AppVisitCoordinator` (logs on foreground, self-purges after the retention window) | - | 3 | 100% | Done and seen live on both emulators (rules published 2027-01-01): a cold start, and a brief background/foreground, both logged and synced to the partner's "X's app activity" card within seconds, counts and times matched on both sides. Found and fixed one bug first: a cold start raced the session restoring, so the very first open after launching the app was silently dropped; `logVisit()` now waits briefly for the session before giving up. Not yet seen: an entry actually expiring (would need a day to pass) |
| **56** | **Holidays per person** (we work at different offices): each holiday belongs to one person; you add, change and delete only your own; both see both lists; calendar, leave counting, free days together and office notifications use each person's own holidays. Rules + tests, backup | - | 2 | 100% | Done in code (2027-01-01): no database change was needed (a holiday's owner is its existing `createdBy`, so Room stays v21 and the versions for 57 and 58 become v22 and v23). 1008 unit tests and 376 rules tests pass. **Rules not yet published; not yet seen on a phone (done in task 59)** |
| **57** | **Leave types, yearly allowance and balance:** Annual, Casual, Sick, Bereavement, Earned (each person switches types on or off for their office); allowance typed per calendar year per type; half-day leave; Earned: the person enters the days earned for each month (decimals ok; only when Earned is switched on; no opening balance); balance = allowed minus used, goes down when leave is applied and back up when it is edited or deleted; over balance = warning, still saved, red negative; **both people's balances are shown to both**. Room v22, new `leaveAllowances` collection, rules + tests, backup | 56 | 6 | 100% | Done in code (2027-01-01): the Leave screen has a year switcher, both people's balances, a leave-days dialog with a switch per type, a month-by-month Earned dialog, half-day leave and the over-balance warning. 1045 unit tests, 386 rules tests, lint clean. **Rules not yet published; not yet seen on a phone (task 59)** |
| **58** | **Usual week that changes every quarter and can alternate:** a usual week starts from a date, repeats over 1 to 4 weeks (for example one week 3 office days, next week 2), and a new one is added each quarter; older dates keep their old pattern; used by the calendar, free days together, leave counting and notifications. Room v23, rules + tests, backup | 56 | 4 | 100% | Done in code (2027-01-01): the usual-week screen now has a "Quarter schedules" section (add, edit, delete; start date, repeat over 1 to 4 weeks, each week's days, which week the start date is; "In use now" marked; the partner's are shown read-only). The calendar, free days, leave counting, reminders and partner-change alerts all follow it. 1068 unit tests, 394 rules tests, lint clean. **Rules not yet published; not yet seen on a phone (task 59)** |
| **59** | **Test on both emulators, fix what it finds, docs** for tasks 56 to 58 (different holidays per person, both balances visible, half day, Earned on and off, 3-day and 2-day alternating weeks across a week and a quarter boundary, leave across a year end, negative balance, upgrade over the old database) | 56-58 | 3 | 100% | Done (2027-01-02): rules published; installed over the old v21 database on both phones (data kept); holidays, balances, half day, Earned, quarter schedule and over-balance warning all seen on both phones. One small bug found and fixed ("1 days" wording, BUG-09). Details in `bugs logged.txt` |
| **60** | **Schedules become the only weekly plan, with a typed end date** (user request 2027-01-02): a schedule has a start date AND an end date you choose; the start must be on or before the end; two of your schedules may not overlap; the cards show "Jan 1 - Mar 31, 2027". Overlapping schedules are refused with a clear message. Also decided 2027-01-02: each schedule card has a clearly labelled **Delete** button (with "Are you sure?"), and the add dialog has **"Copy my last schedule"** (fills the days from the latest schedule so a new quarter is quick). Room v24 (`endDate` column, existing schedules get an end date from the next schedule or 90 days), rules + tests, backup | 58 | 5 | 100% | Done in code (2027-01-02): end date field, overlap and length checks, labelled Delete with "Are you sure?", "Copy my last schedule" (starts the day after the last one and carries the rotation on). The title of the screen is now "My schedule" and it is still reached from the Office screen. **Rules not yet published; not yet seen on a phone (task 63)** |
| **61** | **Remove the usual week feature** (user request 2027-01-02, replaces the one-month usual week idea): the "My usual week" screen and button, the `officePatterns` collection, its Room table, sync, rules, backup table and the partner's usual-week card are removed; a day's status then comes only from (in order) a one-day change, a holiday, leave, a schedule, else "not set"; existing usual weeks are simply DELETED, not converted (user's answer); days with no schedule show "not set" (explained to the user, to be confirmed). **The "Free days together" section is removed too** (user request 2027-01-02): the card on the Office screen and its calculation (`sharedFreeDays` and the stretches logic) are deleted; the calendar still shows both people's days. Every other place that used the usual week (calendar, leave counting, reminders, partner-change alerts, Home) is updated. The Room table is dropped in the same v24 step | 60 | 5 | 100% | Done in code (2027-01-02): the usual week screen, table, sync and backup table are gone (an old backup that holds one is simply not restored from), the Free days together card and the Home "next free day" are gone, days no schedule covers stay blank (a leave over such days still skips Saturdays and Sundays). Each phone deletes its own old `officePatterns` document once. **Rules not yet published; not yet seen on a phone (task 63)** |
| **62** | **Automatic cleanup of old office data** (user request): after each quarter, each phone deletes its own old office documents from Firestore and Room so old months are not stored for ever (same method as the app-visits cleanup); decided by the user (2027-01-02): quarter schedules and one-day changes are deleted one calendar quarter after their quarter ends; holidays, leave records and leave allowances are kept for their calendar year and the next one, then deleted (1 January two years later), so the leave balance never changes by itself; there is no usual week any more (task 61) | 60, 61 | 4 | 100% | Done in code (2027-01-02): `OfficeRetention` (pure dates, tested) and `OfficeRepository.purgeExpired`, run 30 s after the app opens and every 6 hours after; each phone deletes only its own records, locally and on the server. 1080 unit tests pass. Not seen on a phone (it needs a quarter to pass; the dates are unit tested) |
| **63** | **Test on both emulators, fixes, docs** for tasks 60 to 62 | 60-62 | 3 | 100% | Done (2027-01-02): rules published; upgrade over the old database, Copy my last schedule, save and sync to the partner, overlap refusal, Delete with confirmation, blank days and the removed Free days card all seen on both phones. One bug found and fixed (refusal message hidden behind the dialog, BUG-10). Not seen: the cleanup actually deleting (needs time to pass; unit tested) |
| | **WHOLE PROJECT** | | **273** | **100%** | **273 done (100%), 0 to do**. Not seen on a phone: emoji typed in a field, the orange and red sync indicators, real fingerprint, notification timing, an app-visit entry expiring after a day |

Order of work: 39 to 55 are done. Next: 56, 57, 58, 59. One task at a time. Each task is one commit (pushed, no co-author lines). **Rules:** tasks 56, 57 and 58 each change `firestore.rules`; to keep it simple for the user, all three are built and tested first and the user publishes the rules **once**, after 58 and before the live test in 59.
Tasks 39 to 51 are all implementation; **no end-to-end testing is left for the end of those tasks except their own quick checks; the full test is 52.**

## Tasks in detail (what, acceptance criteria)

### 39 Declutter Home (approved earlier)
- **Keep:** Welcome header, Today strip, Love note, Coming up, Quick actions (one slim row). **Conditional:** "Waiting for a yes", "Finish your profile".
- **Merge:** "For you" into the Today strip; Week strip into the top of Coming up. **Remove:** the "Planner at a glance" section. **Move:** "Recent activity" to More.
- Acceptance: Home has 4 to 5 blocks; every removed card's content is still reachable from Planner / Explore / calendar screen; Recent activity is in More; build + tests pass.

### 40 Reject emoji input
- One shared validator (pure Kotlin, unit tested) used by every text field that is stored: titles, notes, names, places, categories, custom values, love notes, profile name, etc.
- Detect emoji and pictograph code points (including skin-tone modifiers, ZWJ sequences, flags, keycaps, variation selector 16). Normal letters, digits, punctuation, Indian scripts and the rupee sign are allowed.
- Rejection shows a clear inline message ("Emoji are not supported here") and disables Save; pasted text is checked too.
- **Decided by the user (2027-01-01): NO emoji anywhere, no exceptions.** This includes the vault fields (site, username, password, notes, and the shared passphrase), love notes, profile name, and every custom value. A restored backup that contains emoji is also not accepted as is: the restore preview lists the affected entries and the emoji are removed on import (the user sees how many were changed). Existing saved data is not changed automatically; when an old item with emoji is edited, Save stays disabled until the emoji is removed.
- Note: a vault passphrase/password that already contains emoji from before keeps unlocking (it is never re-checked on unlock), only new or changed ones are checked.
- Acceptance: unit tests for the validator (emoji, flags, ZWJ, plain text, Tamil/Hindi text, currency); every screen with a text field uses it (checked with a grep list in the commit message); Firestore rules unchanged.
- Depends on: none.

### 41 Custom value option in dropdowns
- Every category/value dropdown (bucket category, place category, expense category, subscription category/payer, watch genre/language/platform, leave kind, medication type, etc.) gets a last option **Custom**.
- Choosing Custom shows a text field (uses the emoji validator from 40, length limit as today). The typed value is saved on that item only. **It is never added to the dropdown options** for other items or later.
- Editing an item whose value is not in the list opens with Custom selected and the text filled in.
- Filters keep working: a custom value shows under an "Other" group (or its own text) without growing the filter chips.
- Acceptance: unit tests for the pure mapping (value in list or custom); works on create, edit, restore from backup; rules tests unchanged or updated if a field has a fixed list in `firestore.rules` (check each one; rules may need loosening and **then the user must re-publish**).
- Depends on: 40.

### 42 Navigation rules
- Tapping any bottom tab opens that section's **default (start) view**, clearing anything stacked above it.
- Tapping the tab you are already on: Home scrolls to the top; other tabs pop back to their start page (for example, tapping Planner while inside Reminders returns to the Planner page; same for Explore, Health, More and all their sub-screens).
- Tab state is not lost on a normal switch between tabs unless the rule above applies (decide: the start view is always shown when you tap a tab that is not already selected, as requested).
- Acceptance: a manual checklist for all 5 tabs (each with one deep screen), plus a unit/UI test for the route logic where possible; back button behaviour still sane.
- Depends on: 39 (final Home layout).

### 43 Calendar: more than 6 icons
- **Finding from reading the code (not yet seen on a phone):** `MarkerGrid` in `ui/components/CalendarMarkers.kt` allows only 6 slots (3 per row, 2 rows). With 7 or more icons it shows 5 icons plus a small "+N" text, so the rest are hidden and only the number tells you. That is most likely what "does not work" means. The user asked me to check it, so the first step of this task is to make a day with 7 to 12 items on the emulator and look at it (icons hidden, cut off, or the day not opening).
- Fix (planned): show every icon (more rows, slightly smaller icons, the cell grows in height) up to a sensible limit, and a "+N" only beyond that; tapping the day always opens the day list with everything. Same fix for the Health and Office calendars if they share the problem.
- Applies to every calendar (Home calendar, Health calendar, Office).
- Acceptance: a unit test with 7 to 12 markers per day (ordering and "+n" count); seen on an emulator with a day having 7+ items; legend still correct.
- Depends on: none.

### 44 Past periods: flow None and "Add next day"
- In the period card, a day whose flow is None does not show its date. Instead of the "5 days / average" text, the card has an **Add next day** action: adds the next date and asks for its flow.
- Period editing keeps its existing rules (no future dates, no overlaps); if the next day is in the future, the action is disabled with a reason. Works for past periods and for the current one; his read-only view has no such button.
- Acceptance: unit tests on the pure state builder (`buildPeriodState`) and the add-next-day logic; seen on Sharu's emulator; no rules change expected (same collections).
- Depends on: none.

### 45 Remove the disclaimer
- Remove the text "Estimate only. Not contraception. No protection from STIs." from the calendar/safe-day UI and from `strings.xml`; update `SafeDayWordingTest` (the test that guarded it) so it no longer requires it. Other wording stays non-promising ("safe day" estimates only).
- Note to the user: this removes the only on-screen warning that safe days are not contraception; the plan follows the request as given.
- Depends on: none.

### 46 Safe days shown to both, when she turns the switch on (Health tab calendar only)
- **Decided by the user:** she owns the switch (in her Health calendar, off by default). When it is ON, safe days show for BOTH of them; when OFF, for nobody.
- Where: only in the Health tab cycle calendar (hers, and his "Her cycle" calendar). Never on Home, Coming up, or the combined calendar.
- **Important finding:** today the switch is stored only on her phone (`SharedPrefsCycleDisplaySettings`), so his phone cannot know it. The switch must become a small synced setting owned by her (one extra field on her health data in Firestore). Only she can change it; he can read it. This **needs a `firestore.rules` change, rules tests, a Room migration, a backup-format note, and the user must re-publish the rules.**
- The dots are still computed on each phone from her period data (he can already read it).
- Acceptance: unit test for the visibility rule (switch on/off, screen, role); rules tests (she can write it, he cannot, stranger cannot read); seen on both emulators: she turns it on, his calendar shows the dots; she turns it off, they disappear; Home never shows them.
- Depends on: 39, 45.

### 47 Delete icons with confirmation and partner approval
- First an audit list (in the commit): every card and screen that shows an item and has no delete, per module (reminders, bucket, trips, itinerary, packing, expenses, offices/holidays/leave, places, watchlist, subscriptions, special days, medication, weight entries, periods, vault entries, templates).
- Add a delete icon (with accessibility label) on cards and on the list rows where an edit screen alone exists; always a confirmation dialog. **Shared items** go through the existing partner approval (`DeleteGate`); **personal / own-health items** need the confirmation only. Approved-delete notices and the "Waiting for a yes" card keep working.
- Acceptance: each listed place has the icon; tests: existing `DeleteApprovalsTest` still passes plus a test per newly gated kind if any; rules tests updated only if a new kind is added (then the user must re-publish).
- Depends on: 15.

### 48 Health statistics redesign
- Every statistic shows a **label, a value with its unit, and a one-line meaning** ("Average cycle: 28 days. How long from one period start to the next"). Group them (cycle, periods, body, medication). Explain empty states ("needs 2 periods").
- All sentences in `strings.xml`; ties never name a winner (keep the existing rule); works for girl and boy views.
- Acceptance: unit tests for the formatting/labels; seen on both emulators; no clipped text.
- Depends on: 44 (period card content final).

### 49 Global sync-status indicator
- Replace the "All changes synced" text with a small indicator at the **top right of every screen** (one shared component in the app scaffold):
  - Green solid dot: saved and synced.
  - Orange blinking dot: syncing.
  - Red blinking warning hexagon with a white exclamation mark: sync error.
  - Wi-Fi-off icon: offline.
- Accessibility: content description for each state ("All changes saved and synced", "Syncing", "Sync problem, tap for details", "Offline"); the blink is skipped when system animations are off; colour is never the only signal (the shapes differ). Tap shows a short explanation sheet.
- Uses the existing `SyncStatus` flow (no new behaviour); the old bar/text is removed; the red "A change was refused" banner keeps working.
- Acceptance: a pure mapper `SyncStatus -> indicator` unit tested for all four states; seen on the emulator for synced, offline (airplane mode) and syncing; TalkBack description checked via `uiautomator dump`.
- Depends on: none.

### 50 "Sync now" button in More (was 37b)
- Button + status line (Synced / Syncing / Offline / Failed), "Last synced <time>", really retries pending changes; honest message when offline. Shares state with task 49.
- Depends on: 49.

### 51 App logo change
- New launcher logo: the supplied sun-and-moon artwork (golden sun man and silver moon woman embracing on a dark starry background).
- **Decided by the user:** use the supplied image as the logo (nothing else to choose). The image already has its own dark navy starry background, so it is used as is, with no extra background colour.
- Work: copy the image (the user's copy is at `C:\Users\chara\AppData\Local\Temp\claude\...\images\1.png`, 1024x1024; if that temp file is gone the user re-saves it into the project folder) into the project as a launcher source (a launcher icon is app artwork, not user image storage, so the "no image storage" rule is not affected), build adaptive icon layers (artwork scaled into the safe zone, the navy edge colour as the background layer so no edge shows), legacy/round icons, the splash icon, and Play-store size.
- Android's "themed icon" feature only accepts a single-colour shape, so a photo-like logo cannot be used there. I will add a simple one-colour sun-and-crescent shape for that one feature only; the normal icon is your image. (This is forced by Android, not a design choice.)
- Acceptance: the icon looks right on the emulator launcher (round, square, themed), splash shows the new logo, no lint errors about icons.
- Depends on: none.

### 52 FINAL full end-to-end test (last but two; both emulators; one command at a time per device)
Setup: clean install over the current build; rules published. Sharu = girl (tests1), testc1 = boy; passwords only in the private memory file. Check emulator ports with
`adb -s <id> shell getprop ro.boot.qemu.avd_name` (they swap). The user said **no 200% text-size test.**
1. Accounts: sign up, create space, invite code, join, sign out/in, wrong password, expired code.
2. **Girl/boy privacy:** he cannot write her period/health, she cannot write his, a stranger reads nothing, "Just me" is view-only for the partner.
3. Every module on two phones: Reminders, Bucket, Travel (itinerary end time + reorder, packing categories, expense notes, template editing), Office (week view), Places (Open in Maps),
   Watchlist, Subscriptions, special days, love notes, Health.
4. **Password vault across two phones:** set up (needs internet), unlock on the second phone, add/edit/copy/reveal with the phone PIN, approved delete, change passphrase, wrong passphrase, backup + restore.
5. **Custom inputs and emoji:** every dropdown's Custom option (saved on the item only, not added to the list), emoji rejected in typed and pasted text, vault password exempt.
6. **Deletion and partner approval:** every delete icon, confirmation dialogs, partner approval flow for shared items, personal items without approval, the "Waiting for a yes" card.
7. **Navigation:** every tab default view, re-tap Home scrolls to top, re-tap Planner/Explore/Health/More from deep screens returns to their start, back button.
8. **Icons and calendars:** days with 7 to 12 markers, legends, Home vs Health calendars, safe days only in his Health calendar.
9. **Period tracking:** add period, flow None hides the date, "Add next day", future-day limits, his read-only view, Health statistics meaning and units.
10. **Sync states:** green synced, orange syncing, red error hexagon, Wi-Fi-off offline (airplane mode), accessibility descriptions, Sync now, offline then reconnect.
11. Cross-cutting: backup/restore (manual + automatic, with/without password), app lock, notifications, reboot and time-zone change, upgrade install over an older database.
12. **Visual quality (user's focus):** clipped text, misalignment, overlapping, cut-off buttons, spacing, responsiveness (small and large phone, landscape), icons, colours, light and dark theme,
    empty/loading/error states, keyboard covering fields, new logo on launcher and splash.
Cannot be proven here: a real fingerprint sensor, notification timing on real phones, other phone brands. Give the user a short checklist for those.
Record every result honestly in `TEST_STATUS.md`.

### 53 Fix findings; 54 Docs
Fix what 52 finds, re-test the fixed parts; then docs; commit and push with no co-author lines.

### 56 Holidays per person
- **Depends on:** nothing (Office module, already built). **Why:** the two of you work at different offices, so holidays are not the same.
- Every holiday gets an owner (`ownerUid`). You add, change and delete only your own; your partner sees them (labelled with the name) but cannot change them. The screen shows two lists: yours and your partner's.
- The calendar, leave-day counting, "free days together" and the office reminders use each person's OWN holidays. A partner's holiday no longer marks a day as a holiday for you.
- Holidays already saved stay with the person who added them (`createdBy`). Room v22 (adds `ownerUid`, filled from `createdBy`); rules: create must set `ownerUid` = the caller, only the owner updates or deletes (deleting a missing document stays harmless); rules tests; backup table `holidays` gains `ownerUid` and a restore brings back only your own.
- **Acceptance:** two people with different holidays each see their own marked on their own row only; the partner cannot edit or delete the other's; free days together use both; old holidays still show under the right person after the upgrade; build, unit tests, rules tests and lint pass.

### 57 Leave types, yearly allowance and balance
- **Depends on:** 56 (holidays decide which days are charged).
- **Types:** Annual, Casual, Sick, Bereavement, Earned. The old custom "Other" is removed from the add form; old "Other" leave stays visible and counts toward no balance. New stored keys `bereavement` and `earned` (rules still accept `other` so old records stay editable).
- **Per person, per office (decided by the user):** every type has a switch (defaults: Annual, Casual, Sick on; Bereavement and Earned off). A type that is off is not shown and has no balance.
- **Allowance:** typed by the person for each calendar year and type (for example Annual 18). Stored as whole hundredths of a day (so 7.5 or 1.25 never drift). New collection `leaveAllowances/{uid}_{year}` (it also holds the 12 monthly Earned numbers). **No carry-over:** to carry days over, type them into that year's number.
- **Earned (when on), decided by the user:** the person **enters the days earned for each month** (decimals allowed) once that month is over. There is NO opening balance and no fixed monthly amount. The Leave screen shows Earned as a 12-month list (Jan to Dec); a month that has not ended yet cannot be filled in, and a gentle card on the Leave screen asks for last month's number while it is missing. **A month's days count from the END of that month**, so after 31 March you can have 3 months of Earned. **No type has an opening balance or carry-over, Earned included:** Earned starts at 0 each 1 January and grows by the number entered for each month; every other type's allowance is typed by hand each year. Decimals are allowed (for example 1.25 earned per month).
- **Balance** = allowed (or earned so far) minus used. It is worked out from the leave records every time, so editing or deleting leave gives the days back and nothing can drift.
- **Half day (decided: option A):** one single day, first half or second half, counts 0.5 of a day. Multi-day blocks stay whole days. The calendar marks a half-day leave; the other half of that day follows the usual week.
- **Over the balance:** the app warns and still saves; the balance shows negative in red.
- **Charged days:** only working days (Office or Home in that person's usual week) that are not that person's holidays; Off days and holidays are not charged; a block that crosses 31 Dec / 1 Jan is split between the two years.
- **Shown to both:** the Leave screen shows your balances and your partner's balances (read-only), with a year switcher.
- Room v23, rules for `leaveAllowances` (owner writes, both read) and the new `kind` values, rules tests, backup table `leave_allowances`, unit tests for the balance maths (half days, year split, Earned growth, negative).
- **Acceptance:** applying 3 Annual days lowers Annual by 3; deleting them restores it; a half day lowers it by 0.5; going over shows a warning, saves, and shows red negative; the partner's balances are visible; Earned appears only when switched on, and the numbers entered for each month add up; build, unit tests, rules tests and lint pass.

### 58 Usual week that changes every quarter and can alternate
- **Depends on:** 56 (leave counting and free days use both).
- A usual week becomes a **schedule period**: a start date, a repeat length of 1 to 4 weeks, and for each of those weeks Office / Home / Off for Monday to Sunday, plus which week of the repeat the start date falls in. Example: 2-week repeat, week 1 = Mon, Tue, Wed at the office, week 2 = Mon, Tue at the office.
- A new period is added each quarter when the office gives the new days. For any date, the latest period that starts on or before it applies, so **past days keep their old pattern**.
- Your current single usual week becomes your first period (1-week repeat, applies from the earliest date), so nothing is lost.
- Weeks count from Monday; the rotation continues by calendar week regardless of holidays or leave.
- The calendar, today's status, "free days together", leave-day counting and office reminders all follow it. The partner can view yours (read-only).
- New collection for the periods (final name decided in the design), Room v24 with a migration that keeps the old week, rules + tests, backup table, unit tests (alternating weeks, a quarter boundary, a year boundary, the migrated week).
- **Acceptance:** with a 2-week repeat of 3 days then 2 days, the calendar shows 3 office days one week and 2 the next, repeating; adding a new quarter's pattern changes only dates from its start date on; free days together and leave counting follow it; build, unit tests, rules tests and lint pass.

### 59 Test, fix, docs (tasks 56 to 58)
- The user publishes `firestore.rules` once (after 58). Then test on both emulators: different holidays per person; both balances visible to both; half day; Earned on and off; an alternating 3-day / 2-day week across a week boundary and a quarter boundary; leave across a year end; negative balance warning; installing over the old (v21) database keeps all data. Log results honestly in `TEST_STATUS.md` (and bugs in `bugs logged.txt`), fix what is found, update README, ARCHITECTURE, SECURITY, FIRESTORE_SCHEMA, BACKUP_FORMAT.

## Decisions from the user's review (2027-01-01)
- **Office changes (tasks 56 to 58), decided by the user:** holidays are per person; leave types are Annual, Casual, Sick, Bereavement and Earned; allowance typed per year with **no carry-over** (carried days are typed into that year's allowance); going over the balance only warns and is still saved (negative in red); the custom "Other" type goes away (old Other leave stays visible, counts toward no balance); **half-day leave is wanted**; **both people see both balances**; **Earned leave adds up every month and some offices have it and some do not**; the usual week comes from the office every quarter and can alternate (one week 3 days, the next 2). **Half day = one single day, first or second half (option A). Earned amounts can be decimals.**
- **Task 40:** no emoji anywhere, vault included, restored backups included. (Written into task 40.)
- **Task 47:** personal items ask "Are you sure?" only; shared items also ask the partner. Confirmed.
- **Task 51:** use the supplied image as the logo. (Written into task 51.)
- **Task 43:** the user asked me to check it; first step of the task is to reproduce it on the emulator. (Written into task 43.)

- **Task 46:** safe days show for both when she turns the switch on; Health tab calendar only. The switch becomes a synced setting (rules re-publish needed). Weight raised from 2 to 3 points.

## Still open
One thing to confirm with the user (the rest is answered): **Earned is a number you enter for each month** (not a fixed amount that adds itself). Proposed: a gentle card on the Leave screen asks for last month's number while it is missing, and there is no notification. Waiting for the user to confirm, then to say start.

## Answers recorded (task 57)
**Decided (2027-01-01):** Earned is credited at the END of each month; no type has an opening balance (Earned starts at 0 each January and grows by the number entered for each month), all other types are typed by hand each year; every leave type has an on/off switch (Annual, Casual, Sick start on; Bereavement and Earned start off).

**Half day, DECIDED: option A.** a half day is ONE single day, first half or second half, counting 0.5 (for example Tuesday afternoon off). A longer leave block stays whole days; if someone needs a half day at the edge of a longer leave (Monday afternoon, all Tuesday, Wednesday morning) they add it as three entries (half, whole, half). The alternative is to let a long block start and/or end on a half day, which is more to build and to use. The user chose option A. **Earned amounts can be decimals** (for example 1.25 a month); every allowance takes up to 2 decimals.

## Reporting rule (user's standing request)
After each task: (1) what was done in plain words; (2) the FULL table above with updated status and done/to-do totals in %; (3) exactly what the user must do next, as beginner-friendly
step-by-step instructions (or "nothing"); (4) ask whether to start the next task. Update `PROJECT_PLAN.md`, `TEST_STATUS.md` and `CLAUDE.md` in the same commit, commit and push. **No co-author lines.**

## Rules for the work
- The user is a beginner: simple, step-by-step instructions.
- Hard constraints: Firebase Spark only (Auth + Firestore), no Cloud Functions, no Storage, no user images, no paid APIs, no analytics/ads, no external calendar. Kotlin stays 2.4.0, kotlinx-serialization stays 1.7.3.
- Never write passwords into the repo, docs, commits or chat. Do not edit files through shell commands (use the IDE tools).
- Test on emulators 5554/5556 without asking. Commit and push after each logical step to `00charan00/Two-Fold` branch `main`.
- Tasks 39 to 55 are done. **Do not start tasks 56 to 59 until the user says start.** Then execute strictly one at a time.
