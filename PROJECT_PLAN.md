# Two Fold: the single master plan (done and to do, with weights)

Saved 2026-12-31 (commit after `ea4fb06`). This is the one table to look at to see where the project stands. The weights are a
rough estimate of effort that add up to 100%, not exact measurements. **Update the Status column in the same commit as any change.**
Details of each requirement live in `SPEC_CHECKLIST.md` (what was asked), `TEST_STATUS.md` (what is proven on a phone),
`CLAUDE.md` (where we stopped and how to work).

**Rules status (2026-12-31): the user published the item 19 rules (special days). `firestore.rules` CHANGED again in item 20 (new `loveNotes` collection); the user must publish it before love notes can sync.** No further rules changes are planned in items 21-23 so far.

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
| 23 | **E5: Sync button** ("Sync now": retry pending writes, refresh listeners), then a last full check of everything | 2% | **Last, do not forget** |
| | **Still to do** | **3%** | |

## Next big job: the Floralis period/health integration

This table is the original plan (97% done; item 23 is folded into step 13 of the new plan). The new work is tracked in **`CYCLE_INTEGRATION_PLAN.md`** (its own table, steps 0-13). **Step 0 (foundations) is done: 8% of that plan.** Steps 1-13 are to do; the next is step 1, the signup profile (gender, birthday, commitment date), which needs the user to publish rules.

## Order to follow

14 → 15 → 16 → 17 → 18 → 19 → 20 → 21 → 22 → 23.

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
