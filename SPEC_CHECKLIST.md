# Two Fold — spec checklist (the user's original requirements vs. what is built)

This is the user's own initial specification, condensed into a checklist. **CLAUDE.md says where we stopped; this file
says what the user actually asked for.** Update the Status column whenever something changes. Legend: DONE, PARTLY, TODO.
"Live" means seen working on an emulator/device, not only unit-tested.

Hard constraints (never violate): Firebase Spark only (Auth + Firestore); no Cloud Functions, Storage, paid APIs or custom
backend; no images of any kind; NO Google Calendar / external calendar; no analytics/ads SDKs; no fake data or placeholder
buttons; security enforced by Firestore rules; each device schedules its own local notifications; minimise Firestore usage
without losing correctness.
Stack in the spec: Kotlin, Compose, Material 3, MVVM, Coroutines/Flow, Hilt, Navigation Compose, **DataStore**, Room,
**WorkManager** where appropriate, Firebase Auth + Firestore.

## MASTER PLAN (agreed 2026-12-31): do in this order, commit + push after each step, update TEST_STATUS.md each time
State at this point: Group A done, B1-B4 done (Watchlist, Subscriptions core, Home dashboard, Backup/Restore), all rules published up to
and including Subscriptions. Latest commit when this plan was written: `208ffc3`.

| Step | What | Rough size | User action | Status |
|---|---|---|---|---|
| 1 | **E3** INR (₹) everywhere, Indian digit grouping, currency picker removed (INR only unless the user says otherwise) | 4% | none | **DONE (build, 606 unit tests, lint; seen on 5554 in the subscription form)** |
| 2 | **E1** "Just me" visible to both, editable by the creator only (reminders, bucket, places, watchlist); rules + tests rewritten | 12% | **publish rules** | **DONE (266 rules tests, unit tests, lint; seen on two emulators 2026-12-31)** |
| 3 | **E4** Home calendar, colour coded, every feature, legend + filters, card on Home opens full screen; **romantic colour coding (idea 23): shared dates in rose, mine in blush, my partner's in lavender** | 15% | none | TODO |
| 4 | **E2** Deleting shared items needs both partners' approval (Room v15, rules in ~12 collections, "Ask to delete" + Approve/Decline, pending card on Home) | 25% | **publish rules** | TODO |
| 5 | **B2b** Subscription renewal reminders (local, configurable days before, per-phone setting via `data/notifications/`) | 4% | none | TODO |
| 5a | **R1 Romantic look** (ideas 1, 2, 3, 6, 22): rose / blush / gold on warm cream with a deep plum dark mode, rounder softer cards, a gentle script or serif heading font, heart icons (favourites, app bar, Home tab), a splash screen with the logo and a short line, a time-of-day colour wash on the Home header (sunrise, sunset, starry night) | 5% | none | TODO |
| 5b | **R2 Warm words and delight** (ideas 7, 10, 5, 21): loving wording and warmer empty states throughout (greetings use both names), celebration moments (confetti and a "Well done, together!" when a bucket item, trip or packing list is completed), soft animations (floating hearts, fade between calendar months), gentle haptic taps on completion | 5% | none | TODO |
| 5c | **R3 Together since + Important dates** (ideas 11, 12): an anniversary date setting shown on Home as "Together for 3 years, 4 months, 12 days"; an Important dates module (anniversary, birthdays, first date, any custom date) with countdowns, shown on Home and the calendar, with a local reminder; new synced collection, Room migration, rules + tests, **publish rules** | 8% | **publish rules** | TODO |
| 5d | **R4 Love notes** (idea 16): a short private note to the partner that appears as a card on their Home until they dismiss it; new small synced collection, rules + tests, **publish rules** | 3% | **publish rules** | TODO |
| 6 | **Old live checks** on two emulators: Travel itinerary end time/reorder + template editing; Office filters, casual/custom leave, notifications, partner alerts; Places ratings/favourites/filters; Watchlist sorts, genre/language filters, search; Reminders + Bucket two-phone; Subscriptions sync two-phone; Home + Backup two-phone; reboot/time-zone/offline | 15% | none | TODO |
| 7 | **Group C** WorkManager + DataStore, pagination, ViewModel/UI/Room tests, dark theme + accessibility pass, themed icon, README/ARCHITECTURE refresh | 20% | none | TODO |
| 8 | **E5** Sync button ("Sync now"), then a final full check | 5% | none | TODO (last, do not forget) |

User's rules for the work: beginner, explain simply; emulators 5554 + 5556 may be tested without asking (one command at a time per
emulator); commit + push after each step with no co-author lines; user publishes `firestore.rules` by hand when told.

## ENHANCEMENTS requested 2026-12-31 (E1-E5) — TODO, none started
These CHANGE earlier decisions (privacy model, delete rules, currency), so they touch finished modules. Do them after the
Subscriptions renewal reminders (B2b) and before the Group C polish.

| # | Requirement | Effort | Status |
|---|---|---|---|
| E1 | **"Just me" items are visible to both partners but only the creator can edit or delete them.** Applies to reminders, bucket/wishlist, places and watchlist (the modules with a scope). Replaces "the partner cannot even read it". | Medium: rules for 4 collections change (read for both, write for the owner) and their ~40 emulator tests are rewritten; the scope-split sync queries collapse into one; list and edit screens show "Just me, by <name>" and are read-only for the other partner. No Room change. | TODO |
| E2 | **Deleting a shared record needs both partners' approval.** | **Large**: needs a new field on every shared collection (who asked to delete, when), so a Room migration (v15) and a rules change in about 12 collections plus tests; a "Delete" button becomes "Ask to delete"; the other partner sees "<name> wants to delete this" with Approve / Decline (on the item and on a pending-approvals card on Home); only an approved request deletes. Trip deletion approval covers its itinerary, packing and expenses. | TODO |
| E3 | **Currency is INR (₹).** | Small to medium: default and display in INR with Indian digit grouping (₹1,23,456.50); trip budgets, expenses and subscriptions default to INR. Existing test data in other currencies stays as it is. | TODO |
| E4 | **Combined calendar on Home showing everything, colour coded.** | Medium to large: one month grid plus a day list, with a colour and a letter/icon per kind (so colour is never the only signal) and a legend and filters. Sources: reminders, trips and itinerary, both partners' office status, leave and holidays, subscription renewals, places planned, bucket target dates. Tapping an entry opens it. Read-only, no Room or rules change. | TODO |
| E5 | **Sync button (do LAST, do not forget).** A "Sync now" action that retries pending writes and refreshes the listeners. | Small | TODO (last) |

**Scope (confirmed by the user): E1-E4 apply APP-WIDE, to every feature.** E1: every feature that has private items (reminders, bucket/wishlist, places, watchlist; any module added later) shows them to both partners, editable by the creator only; office schedule and leave already work that way. E2: every shared record in every feature (trips and their itinerary, packing, templates, expenses and budgets; places, bucket, watchlist and reminders when shared; holidays; subscriptions) needs both partners' approval to delete. E3: every amount anywhere (budgets, expenses, subscriptions, Home, backup display) is in INR. E4: the calendar includes every feature that has dates.

Decisions I am assuming; tell me if any is wrong (my own choices, not the user's requirements):
- E1: the partner's "Just me" items also show on my Home and calendar, but I get **no notifications** for them. Existing "Just me" items become visible to the partner as soon as the new rules are published.
- E2: applies to shared records only. A "Just me" item is deleted by its creator alone. Your own office schedule and leave are deleted by you alone. A pending request can be withdrawn by whoever made it. Backup restore is unaffected (it only adds).
- E3: one currency (INR) for the whole app; the per-trip and per-subscription currency choice is hidden.
- E4: lives on the Home tab (a calendar card that opens a full-screen calendar), not a new tab.

Recommended order: E3 (quick) then E1, E4, E2 (largest, last of the four), then B2b, then Group C, then E5.

## Foundation
| Requirement | Status |
|---|---|
| Email auth, create space, invite code (random, expiry, single use), exactly two members, rules-enforced | DONE |
| Firestore rules + emulator tests (non-members, third member, ownership, invite reuse) | DONE (194 tests) |
| Room + offline queue, sync states Online/Offline/Syncing/Synced/Failed, conflict policy | DONE |
| Light + dark theme, 5-tab navigation, logo icon | DONE (dark theme checked on Home, calendar, Office; themed monochrome icon added) |
| DataStore and WorkManager used where appropriate | WorkManager DONE (12-hourly alarm-repair job); DataStore deliberately NOT used (see ARCHITECTURE.md: small per-phone flags read synchronously by alarm code; dependency removed) |
| Pagination for growing lists | Deliberately NOT done (see ARCHITECTURE.md: the whole-collection mirror is how deletions are noticed; data is tiny; lists are lazy) |
| Compose UI tests, ViewModel tests, Room instrumented tests | DONE for the newest modules and the database: LoveNotesCard screen test (6), ImportantDatesViewModel test, repository tests for special days and love notes, Room upgrade test v1 to v17 (3). Older screens/ViewModels still have no tests of their own |
| Accessibility + dark theme verification pass | DONE (200% text size found and fixed tab names, segmented buttons and calendar digits; tap sizes and icon labels reviewed; dark theme checked) |

## Module 1 Reminders
DONE: personal/shared, one-time, daily/weekly/monthly/custom (every N units), complete/edit/delete, upcoming + completed,
filters, local notifications, no duplicates, reboot/time/time-zone rebuild, permission guidance.
DONE (was wrongly listed as missing earlier): **configurable notification timing**: each reminder has a "remind me" lead
time (at the time, 5/15/30/60 minutes, 1 day before; stored as `remindBeforeMinutes`).
TODO: live checks (two phones, reboot, time zone).

## Module 2 Bucket List and Wishlist
DONE: bucket + wish, built-in + custom categories, priority, optional date-only target, notes, added by, complete, filters,
progress, personal vs shared. TODO: live check of edit and "Just me".

## Module 3 Travel Planner
DONE: trips (name, destination, dates, description), estimated budget (own screen), itinerary (title, place, date, start
time, notes), packing list + progress + reusable templates (copy never changes the original), expenses (description,
amount, date, category, paid by, split), who-owes-whom.
DONE (A2-A6, Room v10, 221 rules tests): trip **status** Planning/Upcoming/Ongoing/Completed/Cancelled (chosen by the
couple; Ongoing and Completed also follow the dates by themselves, Cancelled never changes; older trips read as Upcoming);
itinerary **end time** (must be after the start); itinerary **reordering** (up/down among items that share a time, e.g. all-day
items; items at different times keep time order); **packing categories** (Clothing, Toiletries, Electronics, Documents,
Medicines, Accessories, Other) with a grouped list and per-category progress; **expense notes**; expense **breakdown by
category** card; **edit a template** (name, items, categories; templates remember categories as `category|name` lines);
**"Uncheck everything"**. All new fields are optional in the rules so older records stay editable.
TODO: live check of all of the above; two-phone check of itinerary and packing; user must re-publish `firestore.rules`.

## Module 4 Office Schedule and Leave
DONE (A7-A9, Room v11, 224 rules tests): per-partner weekly pattern, one-day exceptions, holidays, leave (annual, sick,
**casual**, **other with a custom name**; dates, note, timestamps, edit/cancel), combined calendar in three views: **month,
week and agenda** (the next 30 days, extendable to 365), **filters** by person (both / me / partner) and by kind of day
(office, home, off, leave, holiday: month and week fade the other days, the agenda lists only matching days), shared free days
(WFH is not free), no calendar integration. Notifications on this device: "leave starts tomorrow" (yours and your
partner's), "holiday tomorrow", an optional morning office/home note, and **"your partner changed their schedule"**
(usual week, one-day changes, leave, holidays they add) which appears when the change reaches this phone; the first look
and your own edits are never announced. Each switch is per phone.
TODO: confirm the "indication, not a guarantee" wording on the free-days card (it says WFH is not counted and that it is an
indication, verify the text); live checks (all notifications, partner row, free days with real data, two phones, the
change alert after the partner edits while this app is closed); user must re-publish `firestore.rules`.

## Module 5 Places Explorer
Spec: add place manually; name; address/location description; category; notes; **optional planned visit date**; favourite;
visited; edit/delete. Categories: Restaurants, Cafes, Tourist attractions, Parks, Beaches, Shopping, Adventure,
Entertainment, Other. Filters: category, favourite, visited, not visited, **planned visit**, **added by partner**. History:
visited together, want to visit, favourites, **recently added**. "Personal and shared" module. No paid map API; works offline;
no photos.
DONE (A1, Room v9, 202 rules tests): name, address/area, the spec's 9 categories, notes, favourite, visited + date, rating,
**planned visit date**, **personal + shared scope** (chosen when adding, like the bucket list), search, filters (status, scope,
category, added by me/partner, favourites, planned), order choice (to-visit-first or recently added; visited together = status
Been there + scope Shared), Open in Maps via the phone's maps app.
Also (user request, Room v12): an optional **Google Maps link** on a place (Share, Copy link, paste; the link is picked out of
pasted text; https only, at most 500 characters). "Open in Maps" opens that exact place; without a link it searches by name
and address as before. The user has published the rules up to Group A; **the map-link rules change needs one more publish**.
TODO: live check of Places.

## Module 6 Movie and Entertainment Watchlist — BUILT (B1), NOT seen on a device, rules NOT yet published
DONE (Room v13, 248 rules tests, 40 unit tests; see TEST_STATUS.md): all five content types, all five statuses, title, genre,
language, platform, release year, description, review/notes, rating 0-5 (cleared again while "want to watch"), watched date,
**shared or personal** per entry (the spec said rating "personal or shared"; we chose per-entry scope like places), added by,
add/edit/delete, quick status change from the list with Undo, search, filters (status, type, genre, language, platform,
shared/just me, added by), sorts (recently added, A to Z, watch history), stats card, **random picker** (top-bar shuffle
button; picks only from "Want to watch", narrowed by type, genre, language; "Pick again" never repeats the title just shown;
"Start watching" moves it to Watching). No movie API, no posters.
TODO: live check on a phone; two-phone check; user must publish `firestore.rules` (new `watchItems` block).
Original spec text: Content types: movie, TV series, web series, documentary, other. Fields: title, type, genre, language, platform, release
year, description, added by, status, rating (personal or shared), review/notes. Statuses: Want to Watch, Watching, Watched,
Dropped, On Hold. Add/edit/delete, change status; filter by genre, language, platform, type; sort recently added and
alphabetical; watch history; **random picker** over Want to Watch (filter movie/series, genre, language), local data only.
No movie API, no posters.

## Module 7 Subscription Tracker — core BUILT (B2, Room v14, 266 rules tests), renewal reminders TODO (B2b); rules NOT yet published
Built: name, amount (minor units) + currency per subscription, frequencies weekly/monthly/quarterly/half-yearly/yearly/custom (every N
days/weeks/months/years), billing-day anchor (no month-end drift), next billing date, category, payment method text, paying partner, notes,
status Active/Paused/Cancelled/Expired (cancellation date recorded), add/edit/delete, Mark renewed with Undo, upcoming renewals (30 days),
Current and Cancelled/Expired views, filters by payer and category, last renewed date, overview (monthly, yearly, active count, by payer,
per currency, calculated figures clearly apart from the actual amount). TODO: renewal reminders (local, configurable period), live sync check
after the user publishes the rules, two-phone check.
Original spec:
Fields: name, amount, billing frequency (weekly, monthly, quarterly, half-yearly, yearly, custom interval), next billing
date, category, payment method/account description, paying partner, notes, status (Active, Cancelled, Expired, Paused).
Add/edit/delete, record cancellation, update next renewal, upcoming renewals, active/cancelled views, filter by paying
partner and category, history. **Renewal reminders** (local, configurable period). Overview: total monthly, total yearly,
active count, upcoming renewals, cost by paying partner; equivalents calculated correctly; actual amount clearly separated
from calculated equivalents.

## Home dashboard — BUILT (B3), partly seen live
Built in `feature/home/`: welcome (greeting by hour, both names, full date); upcoming reminders (first 4 open, overdue in red, quick-complete
checkbox with the same roll-forward as the Reminders list and an Undo snackbar); upcoming trips (ongoing/upcoming/planning, countdown);
bucket and wishlist progress bar; shared schedule (my status today, partner's status today, next day you are both free within 60 days,
next leave of either partner); watchlist highlights (how many wait to be watched, what is being watched, how to reach the random picker);
subscription overview (monthly and yearly per currency, renewals in the next 30 days); "Recently added" (the newest 6 things either
partner added, from the creation records already on the phone). Every card opens its module; empty states are written. It only reads the local
database that the sync keeps current, so it fetches no whole collections and updates live (and once a minute for "overdue").
Known limits: "Recently added" lists additions only. There is no activity log of edits or deletions (that would need a new synced
collection and a write in every repository), and the random picker itself lives in the Watchlist tab (the card explains where).
Original spec:
Sections: welcome (both names, greeting, date); upcoming reminders (quick complete); upcoming trips (countdown); bucket
progress; shared schedule (upcoming office days/leave, next common free day); watchlist highlights + random picker link;
subscription overview (renewals + monthly cost); recent activity (needs an activity record). Cards navigate to modules;
empty/loading/offline states; live updates; never fetch whole collections for small summaries.

## Backup and Restore — TODO
Export all relevant data as versioned JSON via the Storage Access Framework (no broad storage permission): schema version,
creation timestamp, couple data, personal data of the exporter, shared records, module configuration, settings. Restore:
pick a file, validate structure/version/required fields/malformed data/duplicate IDs, confirmation step, clearly say
merge/replace/skip, never silently overwrite, migration for older versions, meaningful errors. Write `BACKUP_FORMAT.md`.

## Documentation
README, ARCHITECTURE (add notification architecture), FIRESTORE_SCHEMA, SECURITY, BACKUP_FORMAT (missing). README status
paragraph and test counts are stale.

## Agreed plan (user said "start group A"; groups B, C follow)
Group A, fix finished modules, in this order: (1) Places gaps, (2) Travel trip status, (3) itinerary end time + reorder,
(4) packing categories, (5) expense notes + breakdown, (6) template edit + uncheck all, (7) Office weekly + agenda views and
filters, (8) casual + custom leave types, (9) office reminders for schedule changes and work dates, (10) reminder
"remind me X before".
Group B: Watchlist, Subscriptions, Home dashboard (+ activity log), Backup/Restore.
Group C: WorkManager + DataStore, pagination, UI/ViewModel/Room tests, dark-theme + accessibility pass, docs refresh,
live checks on two emulators.
Optional extras only if the user asks: invite revoke, CSV export, settle-up payments, quick-add.
