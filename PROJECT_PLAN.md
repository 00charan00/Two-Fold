# Two Fold: the single master plan (done and to do, with weights)

Saved 2026-12-31 (commit after `ea4fb06`). This is the one table to look at to see where the project stands. The weights are a
rough estimate of effort that add up to 100%, not exact measurements. **Update the Status column in the same commit as any change.**
Details of each requirement live in `SPEC_CHECKLIST.md` (what was asked), `TEST_STATUS.md` (what is proven on a phone),
`CLAUDE.md` (where we stopped and how to work).

**Rules status (2026-12-31): everything up to item 26 is published** (the user published the periods and health rules; the "Can't reach the server" banner went away and the log shows no permission errors). Item 27 changed no rules.

"Done" means built, covered by the automatic tests and mostly seen working on an emulator. Item 21 is where the remaining older
checks are proven on two emulators.

| # | Item | Weight | Status |
|---|---|---|---|
| 1 | Foundation: sign-in, pairing, sync engine, rules, tests | 12% | Done |
| 2 | Reminders, with alerts | 4% | Done |
| 3 | Bucket list and wishlist | 3% | Done |
| 4 | Travel planner (trips, itinerary, packing, budget) | 9% | Done |
| 5 | Office schedule and leave | 8% | Done |
| 6 | Places | 3% | Done |
| 7 | Watchlist | 4% | Done |
| 8 | Subscriptions (core) | 4% | Done |
| 9 | Home dashboard | 3% | Done |
| 10 | Backup and restore (`BACKUP_FORMAT.md`) | 3% | Done |
| 11 | Docs, rules tests and unit tests so far | 4% | Done |
| 12 | E3: INR (₹) everywhere, Indian digit grouping, no currency picker | 1% | Done |
| 13 | E1: "Just me" visible to both, only the owner can change it | 3% | Done |
| 14 | **E4: Home calendar**, colour coded, every feature, legend + filters, card on Home opens full screen; shared dates rose, mine blush, partner's lavender | 5% | Done (seen on 5554; two-phone not yet) |
| 15 | **E2: deleting a shared item needs both partners' approval** (Room v15, rules in 11 collections, ask + Approve/Keep it, pending card on Home) | 8% | Done (rules published; seen on both emulators for the watchlist; other kinds covered by rules + unit tests) |
| 16 | **B2b: subscription renewal reminders** (local, configurable days before, per-phone setting) | 1% | Done (real notification seen on 5554) |
| 17 | **R1 romantic look:** rose / blush / gold on warm cream, plum dark mode, rounder cards, gentle heading font, heart icons, splash screen, time-of-day colour wash on the Home header | 2% | Done (seen light + dark on 5554) |
| 18 | **R2 warm words and delight:** loving wording and empty states, celebration moments (confetti, "Well done, together!"), soft animations, gentle haptic taps | 2% | Done (build, lint, unit tests pass; NOT yet seen on a device) |
| 19 | **R3 Together since + Important dates:** anniversary counter on Home; anniversaries, birthdays, custom dates with countdowns on Home and calendar, local reminder | 3% | Done (build, lint, 651 unit tests, 291 rules tests pass; Room v16; NOT yet seen on a device; rules published) |
| 20 | **R4 love notes:** a short private note to the partner shown as a card on their Home | 1% | Done (build, lint, 654 unit tests, 300 rules tests pass; Room v17; NOT yet seen on a device; **user must publish rules**) |
| | **Done so far** | **97%** (includes 5% of item 21) | |
| 21 | **Older live checks** on both emulators: Travel itinerary end time/reorder + template editing; Office filters, casual/custom leave, notifications, partner alerts; Places ratings/favourites/filters; Watchlist sorts, genre/language filters, search; Reminders + Bucket two-phone; Subscriptions sync two-phone; Home + Backup two-phone; reboot / time-zone / offline; **also the new R2 celebration, R3 special days + reminders, R4 love notes (two-phone), install over v15** | 6% | **MOSTLY DONE** (counted as 5% of 6%): DONE = install over the old build, love notes, special days + reminder + approved delete, celebration, Reminders two-phone + Just me, offline/reconnect, Watchlist filters/search/order, Places filters/rating/favourite, Subscriptions two-phone + mark renewed, Backup save + restore preview, Office filter + casual/custom leave + partner alerts, Travel plan reorder, time-zone change, restart (3 small bugs found and fixed). NOT TRIED = packing categories, expense notes, template editing, itinerary end time, Places on two phones, Open in Maps, Office week view (dark theme was checked in item 22). These are re-checked in item 23's final full check |
| 22 | **Group C final polish:** WorkManager + DataStore, pagination, ViewModel/UI/Room tests, dark theme + accessibility pass, themed icon, README/ARCHITECTURE refresh | 9% | **Done** (build, lint, 678 unit tests, 10 emulator tests pass; seen on both emulators). Done: dark theme and large-text pass (3 layout bugs found and fixed), themed icon, tap-size + label review, WorkManager alarm-repair job, tests for special days and love notes (repository, ViewModel, Compose screen) and a database upgrade test v1 to v17, README and ARCHITECTURE rewritten. **Deliberately not done, with reasons in ARCHITECTURE.md:** pagination (would break delete detection; data is tiny) and DataStore (the few per-phone switches stay in SharedPreferences; the unused DataStore dependency was removed) |
| 23 | **E5: Sync button** and last full check: **moved into item 37** (weight counted there) | 0 | Moved to item 37 |
| | **Old plan (items 1-23) total** | **98 points** | **97 done, 1 to do** (the 1 is item 21's unchecked leftovers, also re-checked in item 37) |
| 24 | **Floralis step 0: foundations**, port cycle/BMI/dates/insights/lock-timing logic + tests, check libraries | 8 | **Done** (791 unit + 300 rules tests pass) |
| 25 | **Step 1: signup profile** (gender locked, birthday, commitment date; "Finish your profile" for existing users) | 8 | **Done** (808 unit + 316 rules tests, lint clean; card, dialog and a shared birthday seen on 5556; a brand-new sign-up not yet tried) |
| 26 | **Step 2: data and privacy rules**, Room v18, periods + health records, ownership rules, rules tests | 11 | **Done in code** (845 unit, 342 rules, 11 phone tests pass, lint clean; v17 to v18 upgrade seen on 5556; **syncing not seen: you must publish rules**) |
| 27 | **Step 3: Explore hub** (Places + Watchlist) and the new Health tab | 3 | **Done** (seen on 5556: hub, Places, Watchlist, add form, Home card, Health tab, 200% text; no rules change) |
| 28 | **Step 4: period area for her** (started/ended, daily flow, editable history) | 9 | **Done** (867 unit tests; seen on both emulators: start, flow, end, add past, overlap refused, delete, restart, 200% text; her period reached his phone and the server accepted it; no rules change) |
| 29 | **Step 5: cycle calendar**, predictions, phases, safe days (hers, off by default) | 9 | **Done** (901 unit tests, lint 0 errors; seen on 5556: month grid, day dialog, predictions, ovulation, phase bars, safe-days switch + confirmation + disclaimer, his phone unaffected; no rules change) |
| 30 | **Step 6: weight, BMI, height, medication** for both, reminders, taken log | 10 | **Done** (923 unit tests, lint 0 errors; seen on both emulators: height, weight, BMI, her records on his phone view-only, medication + taken log on both, dose alarm armed only on the owner's phone; no rules change) |
| 31 | **Step 7: insights and yearly report** (cycle trends, both see) | 5 | **Done** (926 unit tests; seen on both emulators: Stats tab with trends, ranges, charts, yearly report; same numbers on his phone; no rules change) |
| 32 | **Step 8: combined calendar** (period drops + office status per person) | 7 | **Done** (929 unit tests; seen on both emulators: drop on period days, O/H/Off chips per person, filters, day list, colours swap on his phone; no rules change) |
| 33 | **Step 9: his view-only view** of her cycle | 4 | **Done** (929 unit tests; seen on his emulator: calendar, expected next period, phase today, day dialog with no editing, no safe-days card; no rules change) |
| 34 | **Step 10: Home redesign and animations** | 9 | **Done** (938 unit tests, lint 0 errors; seen on both emulators: hero with floating hearts, Today strip, Coming up, week strip, For you, quick add, collapsible old cards; love note and cycle are stacked, not side by side) |
| 35 | **Step 11: app-wide backup and restore** (automatic + manual, optional encryption) | 10 | **Done** (seen on Sharu's phone: password set, folder picked, automatic encrypted backup written, second one got its own name, restore asked for the password, wrong one refused, right one opened the preview; also fixed: app jumped back to Home after a file picker; no rules change) |
| 36 | **Step 12: PIN and biometric lock** (whole app, uses the phone's own screen lock) | 3 | **Done** (947 unit tests, lint 0 errors; seen on Sharu's phone with a PIN: turn on/off needs the PIN, locks on start and after 60 s away, prompt returns when you come back, Cancel does not nag; no rules change) |
| 37 | **Step 13: docs, "Sync now" button, final two-emulator check** (includes old item 21 leftovers and old item 23) | 4 | To do |
| | **New Floralis plan (items 24-37) total** | **100 points** | **96 done, 4 to do** |
| | **WHOLE PROJECT** | **198 points** | **194 done (98%), 4 to do (2%)** |

## The Floralis period/health integration is part of this plan

Items 24-37 above are steps 0-13 of **`CYCLE_INTEGRATION_PLAN.md`**, which keeps the details (decisions, privacy table, what each step involves, step 0 notes). The weights are points, not percentages: the old plan is 98 points and the new one 100, so the whole project is 198 points. **Items 24 to 36 (steps 0-12) are done; the next is item 37 (step 13), docs, the Sync now button and the final two-emulator check. All rules so far are published.** Update both files in the same commit as any change.

## Order to follow

Items 1-22 are done (21 mostly). Then 24 → 25 → … → 37 in order (item 23 now lives inside 37).

## Rules for the work

- **After finishing each item, report: what was done, the full table above with the new status and % totals, and what the user must do (for example publish rules). Then ask to start the next item.**

- The user is a beginner: explain simply, step by step.
- Test on emulators 5554 (Sharu) and 5556 (testc1) without asking; one command at a time per emulator.
- Commit and push after each step with no co-author lines; record results in `TEST_STATUS.md` in the same commit.
- Hard constraints never change: Firebase Spark only, no images stored, no paid services, no calendar integration, no analytics.
- After items 19 and 20 tell the user to republish `firestore.rules` (Firebase console, Firestore, Rules, Publish).

## Assumptions the user may still change

- Partner's "Just me" reminders never ring on your phone, only the owner's.
- INR only: no per-trip or per-subscription currency choice (old USD test data still shows dollars).
- The calendar is a card on Home that opens a full screen, not a new bottom tab.
- Ideas not chosen from the romantic menu: 4 themed launcher icon (it is in item 22 anyway), 8, 9, 13-15, 17-20.
