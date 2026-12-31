# Two Fold: the single master plan (whole project, from the start)

Rewritten 2027-01-01 after the password vault. This is the one table to look at to see where the project stands. Weights are
points (a rough effort estimate, not exact). **Total 206 points.** Update the Status column in the same commit as any change.
Details: `SPEC_CHECKLIST.md` (what was asked), `TEST_STATUS.md` (what is proven on a phone), `CLAUDE.md` (where we stopped,
how to work), `CYCLE_INTEGRATION_PLAN.md` (Floralis details).

**Rules status (2027-01-01): ALL rules are published, including the vault (`vaultMeta`, `vaultEntries`).** The user confirmed.

## The table

| # | Item | Pts | Status |
|---|---|---|---|
| 1 | Foundation: sign-in, pairing (invite code), sync engine, Firestore rules, tests | 12 | Done |
| 2 | Reminders with local alerts, repeats, Undo | 4 | Done |
| 3 | Bucket list and wishlist | 3 | Done |
| 4 | Travel planner: trips, itinerary, packing, budget and expenses | 9 | Done |
| 5 | Office schedule and leave (manual, no calendar integration) | 8 | Done |
| 6 | Places | 3 | Done |
| 7 | Watchlist and random picker | 4 | Done |
| 8 | Subscriptions (core) | 4 | Done |
| 9 | Home dashboard (first version) | 3 | Done |
| 10 | Backup and restore (first version) | 3 | Done |
| 11 | Docs, rules tests, unit tests so far | 4 | Done |
| 12 | INR (rupee) everywhere | 1 | Done |
| 13 | "Just me" visible to both, only the owner changes it | 3 | Done |
| 14 | Home calendar, colour coded | 5 | Done |
| 15 | Approved deletes (partner must say yes) | 8 | Done |
| 16 | Subscription renewal reminders | 1 | Done |
| 17 | Romantic look (rose/blush/gold, splash, heading font) | 2 | Done |
| 18 | Warm words and delight (celebrations, haptics) | 2 | Done |
| 19 | Together since + important dates with reminders | 3 | Done |
| 20 | Love notes (now last one day) | 1 | Done |
| 21 | Older live checks on both emulators | 6 | Mostly done (5 of 6). Left: packing categories, expense notes, template editing, itinerary end time, Places on two phones, Open in Maps, Office week view. Re-checked in 37c |
| 22 | Final polish: dark theme, themed icon, WorkManager alarm repair, tests, README/ARCHITECTURE | 9 | Done |
| 23 | Sync button and last check | 0 | Moved into 37b and 37c |
| 24 | Floralis step 0: foundations and ported logic | 8 | Done |
| 25 | Step 1: profile (gender, birthday, commitment date) | 8 | Done |
| 26 | Step 2: health data, Room v18, privacy rules | 11 | Done |
| 27 | Step 3: Explore hub and Health tab | 3 | Done |
| 28 | Step 4: period area for her | 9 | Done |
| 29 | Step 5: cycle calendar, predictions, safe days | 9 | Done |
| 30 | Step 6: weight, height, BMI, medication + reminders | 10 | Done |
| 31 | Step 7: insights and yearly report | 5 | Done |
| 32 | Step 8: combined calendar (periods + office), later icons and folded legends | 7 | Done |
| 33 | Step 9: his read-only view of her cycle and history | 4 | Done |
| 34 | Step 10: Home redesign and animations | 9 | Done |
| 35 | Step 11: backup with checksum, password encryption, automatic backups | 10 | Done |
| 36 | Step 12: app lock with the phone's PIN or fingerprint | 3 | Done |
| 38 | **Password vault** under Explore (AES-256-GCM, shared passphrase, owner-only edits, approved deletes, phone PIN to reveal/copy, backup table, Room v19) | 3 | **Built, rules published, 361 rules tests pass. Counted 2 of 3. Live test on two phones is in 37c** |
| 37a | **Declutter Home** (see below) | 1 | To do |
| 37b | **"Sync now" button in the More tab** (state, last synced time, retry pending) | 1 | To do |
| 37c | **Full test pass** on both emulators: all flows, UI, UX, clipping, alignment, looks (see below) | 4 | To do |
| 37d | **Fix everything 37c finds** | 2 | To do |
| 37e | **Docs**: README, ARCHITECTURE, SECURITY, FIRESTORE_SCHEMA, BACKUP_FORMAT, TEST_STATUS, this plan | 1 | To do |
| | **WHOLE PROJECT** | **206** | **195 done (95%), 11 to do (5%)** (1 of the 11 is item 21's leftovers, 1 is the vault live test, both done inside 37c) |

## Next work, in order: 37a, 37b, 37c, 37d, 37e

### 37a Home declutter (approved by the user)
- **Keep:** Welcome header, Today strip, Love note, Coming up, Quick actions (as one slim row).
- **Conditional (keep, shown only when needed):** "Waiting for a yes", "Finish your profile".
- **Merge:** "For you" into the Today strip; Week strip into the top of Coming up (one calendar-like card).
- **Remove from Home:** the whole "Planner at a glance" section (calendar, special days, reminders, trips, bucket, office, watchlist,
  subscriptions cards: all have their own screens). Existing content must stay reachable through Planner / Explore / calendar screen.
- **Move:** "Recent activity" to the More tab.
- Result: 4 to 5 blocks on Home.

### 37b Sync now (More tab)
Button plus status line: Synced / Syncing / Offline / Failed, "Last synced <time>", retries pending changes. No placeholder behaviour:
it must really trigger the retry. Honest messages when offline.

### 37c Full test pass (both emulators; one command at a time per device)
Setup: clean install over the current build, rules published. Sharu = girl (tests1), testc1 = boy; passwords only in the private memory
file `reference_twofold_test_accounts.md`. Check emulator ports with `adb -s <id> shell getprop ro.boot.qemu.avd_name` (they swap).
1. Accounts: sign up, create space, invite code, join, sign out/in, wrong password, expired code.
2. Privacy (girl/boy): he cannot write her period/health, she cannot write his, a stranger reads nothing, "Just me" is view-only for the partner.
3. Every module on two phones: Reminders, Bucket, Travel (itinerary end time + reorder, packing categories, expense notes, template editing), Office (week view),
   Places (two phones, Open in Maps), Watchlist, Subscriptions, special days, love notes, Health (period, calendar, body, medication, insights).
4. Vault: set up (needs internet), unlock on the second phone, add/edit/copy/reveal with the phone PIN, approved delete, change passphrase, backup + restore.
5. Cross-cutting: approved deletes for every kind, backup/restore (manual + automatic, with/without password), app lock, Sync now,
   notifications, reboot and time-zone change, offline then reconnect.
6. **Looks (user's focus): clipped text, misaligned items, overlapping, cut-off buttons, spacing, icons, colours, light and dark theme, empty/loading/error states,
   keyboard covering fields, back-button behaviour, content descriptions.** The user said **no need to test 200% text size.**
7. Upgrade: install over an older database version.
Cannot be proven here: a real fingerprint sensor, notification timing on real phones, other phone brands. Give the user a short checklist for those.
Record every result honestly in `TEST_STATUS.md`.

### 37d fix findings; 37e docs
Then commit and push with no co-author lines.

## Reporting rule (user's standing request)
After each item: (1) what was done in plain words; (2) the FULL table above with updated status and done/to-do totals in %; (3) exactly what the user must do next
(or "nothing"); (4) ask whether to start the next item. Update `PROJECT_PLAN.md`, `TEST_STATUS.md` and `CLAUDE.md` in the same commit, commit and push.

## Rules for the work
- The user is a beginner: simple, step-by-step instructions.
- Hard constraints: Firebase Spark only (Auth + Firestore), no Cloud Functions, no Storage, no images, no paid APIs, no analytics/ads, no external calendar. Kotlin stays 2.4.0, kotlinx-serialization stays 1.7.3.
- Never write passwords into the repo, docs, commits or chat. Do not edit files through shell commands (use the IDE tools).
- Test on emulators 5554/5556 without asking. Commit and push after each logical step to `00charan00/Two-Fold` branch `main`.
