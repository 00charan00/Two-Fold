# Two Fold — Firestore schema

Status: covers **authentication, pairing, reminders, the bucket list, trips, itineraries, packing lists, trip budgets and expenses, the office schedule, places and the watchlist**. Module collections are added as each module is built.
Paths are defined once in `core/firestore/FirestorePaths.kt`. All timestamps are Firestore server timestamps (UTC).

## `users/{uid}`

| Field | Type | Notes |
|---|---|---|
| `displayName` | string | 1–40 characters |
| `coupleId` | string \| null | `null` until the user creates/joins a space; set once |
| `createdAt` | timestamp | server time |
| `gender` | string, optional | `GIRL` or `BOY`. Written once (at sign-up, or later by "Finish your profile") and then **locked** by the rules. Private to the user; the partner sees it only through `members/{uid}.gender` |
| `birthday` | string, optional | `YYYY-MM-DD`; can be corrected. Private; published to the couple as the yearly birthday record `importantDates/birthday_<uid>` |
| `commitmentDate` | string, optional | `YYYY-MM-DD`, the day the couple got together. Private; becomes `importantDates/together_since` when the couple has none yet |

Readable/writable only by `uid`. Never deletable.

## `couples/{coupleId}`

| Field | Type | Notes |
|---|---|---|
| `createdBy` | string | uid of the creator |
| `memberIds` | array<string> | 1 or 2 uids; creator first |
| `memberCount` | number | 1 or 2; equals `memberIds.size()` |
| `createdAt` | timestamp | server time |
| `gender` | string, optional | `GIRL` or `BOY`. Written once (at sign-up, or later by "Finish your profile") and then **locked** by the rules. Private to the user; the partner sees it only through `members/{uid}.gender` |
| `birthday` | string, optional | `YYYY-MM-DD`; can be corrected. Private; published to the couple as the yearly birthday record `importantDates/birthday_<uid>` |
| `commitmentDate` | string, optional | `YYYY-MM-DD`, the day the couple got together. Private; becomes `importantDates/together_since` when the couple has none yet |

Readable by members. After creation the only allowed change is the join (`memberIds` + `memberCount` 1 → 2).

## `couples/{coupleId}/members/{uid}`

| Field | Type | Notes |
|---|---|---|
| `displayName` | string | 1–40 characters; the member may rename themselves |
| `joinedAt` | timestamp | server time |
| `inviteCode` | string | only on the joiner's document; the code consumed to join |
| `gender` | string, optional | `GIRL` or `BOY`, copied from the member's own `users/{uid}.gender` so the partner's phone knows which Health screens to show. Must equal the profile's value and can be written once; absent for people who have not finished their profile |

## `couples/{coupleId}/reminders/{reminderId}`

Document ID: a client-generated UUID (stable, makes creates idempotent).

| Field | Type | Notes |
|---|---|---|
| `title` | string | 1–120 characters |
| `description` | string | 0–1000 characters |
| `dueAt` | timestamp | UTC instant |
| `anchorAt` | timestamp | first due date; later occurrences are computed from it |
| `recurrenceUnit` | string | `NONE`, `DAY`, `WEEK` or `MONTH` |
| `recurrenceInterval` | int | 1–365 ("every N units"); 1 when `NONE` |
| `remindBeforeMinutes` | int | 0–10080 |
| `completed` | bool | |
| `completedAt` | timestamp \| null | |
| `scope` | string | `shared` or `personal`; immutable |
| `ownerUid` | string | creator's uid; immutable |
| `createdBy` | string | creator's uid; immutable |
| `createdAt` | timestamp | server time; immutable |
| `updatedAt` | timestamp | server time on every write |

Access: `shared` — either partner reads/edits/deletes; `personal` — owner only (the partner cannot read it).
Clients must query `scope == 'shared'` or `scope == 'personal' && ownerUid == me`; unfiltered queries are rejected.

## `couples/{coupleId}/bucketItems/{itemId}`

Bucket-list and wishlist entries. Document ID: a client-generated UUID.

| Field | Type | Notes |
|---|---|---|
| `kind` | string | `bucket` (something to do) or `wish` (something to get) |
| `title` | string | 1–120 characters |
| `description` | string | 0–1000 characters |
| `notes` | string | 0–2000 characters |
| `category` | string | 1–30 characters: a built-in key (`experiences`, `travel`, `food`, `activities`, `purchases`, `personal_goals`, `relationship_milestones`) or a custom name |
| `priority` | string | `low`, `medium` or `high` |
| `targetDate` | string \| null | **date-only** `YYYY-MM-DD` (never a timestamp, so it cannot shift with the time zone) |
| `completed` | bool | |
| `completedAt` | timestamp \| null | |
| `scope` | string | `shared` or `personal`; immutable |
| `ownerUid` | string | creator's uid; immutable |
| `createdBy` | string | creator's uid ("added by"); immutable |
| `createdAt` | timestamp | server time; immutable |
| `updatedAt` | timestamp | server time on every write |

Access and querying are identical to reminders: shared items are visible to both partners, personal items only to
their owner, and clients must query `scope == 'shared'` or `scope == 'personal' && ownerUid == me`.

**Date-only convention (all modules):** a calendar date with no time of day is stored as an ISO `YYYY-MM-DD` string in
Firestore and Room and handled as `LocalDate` in code. Only real moments in time use timestamps.

## `couples/{coupleId}/trips/{tripId}`

Trips the couple is planning (Travel Planner). Always shared. Document ID: a client-generated UUID.

| Field | Type | Notes |
|---|---|---|
| `name` | string | 1–80 characters |
| `destination` | string | 1–80 characters |
| `startDate` | string | **date-only** `YYYY-MM-DD`, month `01`–`12`, day `01`–`31` |
| `endDate` | string | **date-only** `YYYY-MM-DD`; must be on or after `startDate` (rules compare the ISO strings) |
| `notes` | string | 0–2000 characters |
| `createdBy` | string | creator's uid ("added by"); immutable |
| `createdAt` | timestamp | server time; immutable |
| `updatedAt` | timestamp | server time on every write |

Access: any member of the couple may read, create, edit and delete any trip; non-members and signed-out users
nothing. There is no `scope`: trips are never personal, so the app listens to the whole collection with one query.
The 366-day maximum length and "is this a real calendar day" (no 30 February) are enforced in the app only; the
rules cannot do date arithmetic. Everything a trip owns (itinerary now; packing and expenses later) is stored flat
under the couple with a `tripId`, and the app deletes it together with the trip (`TripCascade`), because Firestore
does not cascade deletes.

## `couples/{coupleId}/itineraryItems/{itemId}`

The day-by-day plan of a trip ("Dinner at 8pm", "Visit the castle"). Always shared. Document ID: a client-generated UUID.

| Field | Type | Notes |
|---|---|---|
| `tripId` | string | the trip this belongs to; must exist on create; immutable |
| `date` | string | **date-only** `YYYY-MM-DD`, month `01`-`12`, day `01`-`31` |
| `time` | string \| null | **wall-clock** `HH:mm` (`00:00`-`23:59`, no seconds, no zone), or `null` for an all-day item |
| `title` | string | 1-120 characters |
| `place` | string | 0-120 characters |
| `notes` | string | 0-1000 characters |
| `createdBy` | string | creator's uid; immutable |
| `createdAt` | timestamp | server time; immutable |
| `updatedAt` | timestamp | server time on every write |

Access: any member may read, create, edit and delete; non-members and signed-out users nothing. One whole-collection
listener, no filters. That `date` is one of the trip's days is checked in the app only: the trip's dates can be edited
later, and the app then shows items that fall outside the trip in their own group instead of dropping them.

## `invites/{code}`

Document ID: 10 characters from `ABCDEFGHJKMNPQRSTUVWXYZ23456789`.

| Field | Type | Notes |
|---|---|---|
| `coupleId` | string | target space |
| `createdBy` | string | uid |
| `createdAt` | timestamp | server time |
| `gender` | string, optional | `GIRL` or `BOY`. Written once (at sign-up, or later by "Finish your profile") and then **locked** by the rules. Private to the user; the partner sees it only through `members/{uid}.gender` |
| `birthday` | string, optional | `YYYY-MM-DD`; can be corrected. Private; published to the couple as the yearly birthday record `importantDates/birthday_<uid>` |
| `commitmentDate` | string, optional | `YYYY-MM-DD`, the day the couple got together. Private; becomes `importantDates/together_since` when the couple has none yet |
| `expiresAt` | timestamp | ≤ 25 h after creation (client uses 24 h) |
| `used` | boolean | flips `false → true` once |
| `usedBy` | string \| null | uid of the joiner |

`get` by ID: any signed-in user. `list`: only queries filtered on `createdBy == auth.uid`.

## `couples/{coupleId}/packingItems/{itemId}`

One thing to pack for a trip. Always shared (either partner ticks it off, renames or deletes it). Document ID: a
client-generated UUID.

| Field | Type | Notes |
|---|---|---|
| `tripId` | string | the trip this belongs to; must exist on create; immutable |
| `name` | string | 1-80 characters, one line |
| `packed` | bool | ticked off |
| `createdBy` | string | creator's uid; immutable |
| `createdAt` | timestamp | server time; immutable |
| `updatedAt` | timestamp | server time on every write |

Access: any member reads, creates, edits and deletes; nobody else. One whole-collection listener. The app sends only
the changed field on update, so one partner ticking an item while the other renames it merges.

## `couples/{coupleId}/packingTemplates/{templateId}`

A reusable packing list ("Beach weekend"). Always shared. Document ID: a client-generated UUID.

| Field | Type | Notes |
|---|---|---|
| `name` | string | 1-60 characters |
| `itemsText` | string | the items, **one per line**; 1-8200 characters |
| `createdBy` | string | creator's uid; immutable |
| `createdAt` | timestamp | server time; immutable |
| `updatedAt` | timestamp | server time on every write |

The items are one text, not a list, because Firestore rules cannot look inside a list. The rules therefore limit the
total size (100 items of 80 characters plus line breaks is 8099 characters); that every item is non-empty, at most 80
characters and not a repeat, and that there are at most 100, is enforced by the app only.

## `couples/{coupleId}/expenses/{expenseId}`

Money spent on a trip. Always shared. Document ID: a client-generated UUID.

| Field | Type | Notes |
|---|---|---|
| `tripId` | string | the trip this belongs to; must exist on create; immutable |
| `title` | string | 1-80 characters |
| `amountMinor` | **int** | whole minor units (cents), 1 to 99,999,999,999; never a float. How many decimals the currency has (euro 2, yen 0) comes from the trip's currency |
| `paidBy` | string | uid of the partner who paid; **must be one of the couple's two members** (checked by the rules) |
| `split` | string | `equal` (shared: counts towards who owes whom) or `none` (the payer's own spending) |
| `category` | string | `food`, `transport`, `stay`, `activities`, `shopping` or `other` |
| `date` | string | **date-only** `YYYY-MM-DD` |
| `createdBy` | string | creator's uid; immutable |
| `createdAt` | timestamp | server time; immutable |
| `updatedAt` | timestamp | server time on every write |

Access: any member reads, creates, edits and deletes; nobody else. One whole-collection listener. **Who owes whom**
(computed in the app, never stored): for each `equal` expense the partner who did not pay owes half, rounded down
(`amountMinor / 2`), so an odd cent stays with the payer; `none` expenses are ignored.

## `couples/{coupleId}/tripBudgets/{tripId}`

A trip's currency and optional budget. **The document id is the trip's id**, so a trip has at most one. Always shared.

| Field | Type | Notes |
|---|---|---|
| `currency` | string | three upper-case letters (ISO 4217), e.g. `EUR` |
| `budgetMinor` | int \| null | the most the couple wants to spend, in minor units (1 to 99,999,999,999), or `null` for no budget |
| `createdBy` | string | uid; immutable |
| `createdAt` | timestamp | server time; immutable |
| `updatedAt` | timestamp | server time on every write |

The trip must exist on create. The first save is a create, later saves are updates of only the changed fields. That the
code is a real ISO currency, and that the currency is not changed once the trip has expenses, are enforced by the app
only (the rules cannot look up other documents' counts).

## Office schedule (six collections)

Both partners can **read** all four, and only the owner writes their own records (you work at different offices, so
holidays are per person too). Dates are date-only text `YYYY-MM-DD`, never timestamps.

### `couples/{coupleId}/officePatterns/{uid}` (removed)

The "usual week" no longer exists: schedules (below) replaced it. The rules allow **only the owner's delete** here, and each
phone deletes its own old document once when the app starts, so nothing is left stored. Nothing can be read or written.

### `couples/{coupleId}/officeSchedules/{uid}_{startDate}`

A **schedule**: a week pattern that runs from a start date to an end date and can repeat over up to four weeks (for
example one week of 3 office days, the next of 2). The office gives new days every quarter, so a person adds one each time.
A day is covered by the schedule whose start and end dates include it; a day no schedule covers stays blank. A person's
schedules never share a day (the app refuses overlaps). **The id is `<uid>_<startDate>`** (the rules check it).
Both partners read it; only the owner writes it; `uid` and `startDate` never change. It is deleted automatically one
calendar quarter after the quarter its end date falls in (see `OfficeRetention`).

| Field | Type | Notes |
|---|---|---|
| `uid` | string | the owner |
| `startDate` | string | `YYYY-MM-DD`, the first day it applies |
| `endDate` | string | `YYYY-MM-DD`, the last day it applies, not before `startDate`. Optional in the rules only so a schedule saved before end dates existed stays editable (the app then reads it as start + 89 days) |
| `repeat` | int | 1 to 4, how many weeks the pattern goes round over |
| `anchor` | int | 0 to `repeat - 1`: which week of the repeat the week containing `startDate` is (0 = the first) |
| `w1` `w2` `w3` `w4` | string | each exactly seven letters, Monday first: `o` office, `h` home, `x` off. Weeks after `repeat` are stored as `xxxxxxx` and ignored |
| `updatedAt` | timestamp | server time on every write |

Weeks count from Monday, and the rotation goes on by calendar week whatever holidays or leave fall in it. Room table:
`office_schedules` (v23).

### `couples/{coupleId}/officeExceptions/{uid}_{date}`

A one-off change for one person on one day (beats the weekly pattern). **The id is `<uid>_<date>`** (the rules check
it), so there is at most one per person per day. Only the owner writes it; `uid` and `date` never change.

| Field | Type | Notes |
|---|---|---|
| `uid` | string | the owner |
| `date` | string | `YYYY-MM-DD` |
| `mode` | string | `office`, `home` or `off` |
| `note` | string | up to 200 characters, may be empty |
| `updatedAt` | timestamp | server time on every write |

### `couples/{coupleId}/holidays/{holidayId}`

A public or company holiday. **It belongs to the person who added it (`createdBy`)**: the two of you work at different
offices, so each person has their own holidays. Both read them; only the owner edits or deletes theirs (no partner
approval: it is not shared). Before 2027-01-01 holidays were shared; the ones already saved simply belong to whoever
added them.

| Field | Type | Notes |
|---|---|---|
| `date` | string | `YYYY-MM-DD` |
| `name` | string | 1 to 60 characters |
| `createdBy` | string | uid; immutable |
| `createdAt` | timestamp | server time; immutable |
| `updatedAt` | timestamp | server time on every write |

### `couples/{coupleId}/leaves/{leaveId}`

A block of leave for one person, both end dates inclusive. Only the owner writes it.

| Field | Type | Notes |
|---|---|---|
| `uid` | string | the owner; immutable |
| `startDate`, `endDate` | string | `YYYY-MM-DD`; the rules require `endDate >= startDate` |
| `kind` | string | `annual`, `casual`, `sick`, `bereavement`, `earned` or `other` (`other` is the old custom kind: old records keep it, new leave cannot choose it) |
| `typeName` | string | optional; the person's own name for an `other` leave, up to 30 characters |
| `part` | string | optional: `full` (the default for older leave), `first` or `second`. A half day (`first` or `second`) must have `startDate == endDate` and counts as 0.5 of a day |
| `note` | string | up to 200 characters, may be empty |
| `createdAt` | timestamp | server time; immutable |
| `updatedAt` | timestamp | server time on every write |

App-side only (not security boundaries): the 366-day limit on one block, and refusing a block that overlaps the same
person's other leave (two different halves of the same day do not overlap).

### `couples/{coupleId}/leaveAllowances/{uid}_{year}`

One person's leave entitlement for one calendar year. **The id is `<uid>_<year>`** (the rules check it). Both partners
read it; only the owner writes it; `uid` and `year` never change; the owner (or any member, if it is already gone) may
delete it. **Nothing carries over between years**: each year's numbers are typed in by the person. Amounts are whole
**hundredths of a day** (100 = one day, 50 = a half day, 125 = 1.25 days), so halves and decimals never drift.

| Field | Type | Notes |
|---|---|---|
| `uid` | string | the owner |
| `year` | int | 2000 to 2100 |
| `onAnnual` `onCasual` `onSick` `onBereavement` `onEarned` | bool | which leave types the person's office has (the switches) |
| `annual` `casual` `sick` `bereavement` | int | days allowed, 0 to 99999 (999.99 days) |
| `earned01` to `earned12` | int | Earned leave the person credited for each month (January first), 0 to 99999; Earned starts at 0 every January and is the sum of these |
| `updatedAt` | timestamp | server time on every write |

The balance (allowed minus used) is never stored: it is worked out on each phone from the leave records, so editing or
deleting leave gives the days back and nothing can drift. Used days count only working days that are not the person's
own holidays or days off, and a half day counts 0.5. Room tables: `leaves.part` and `leave_allowances` (v22).

How a day is worked out (in this order): the person's exception for that day, then their own holiday, then full-day
leave, then their weekly pattern; with none of these the day is "not set". A half-day leave is added on top of an
office or home day (the day stays a working day, so it is not "free").

## `couples/{coupleId}/places/{placeId}`

Places the couple wants to go to or has been to (Places Explorer, the Explore tab). Each place is `shared` (both partners)
or `personal` (only its owner), chosen when it is added; the app runs two scope-correct listeners (`scope == 'shared'`, and
`scope == 'personal' && ownerUid == me`). Document ID: a client-generated UUID. Text only: no images, no coordinates.

| Field | Type | Notes |
|---|---|---|
| `scope` | string | `shared` or `personal`; immutable |
| `ownerUid` | string | uid of the creator; immutable |
| `name` | string | 1-80 characters |
| `category` | string | one of `restaurant`, `cafe`, `attraction`, `park`, `beach`, `shopping`, `adventure`, `entertainment`, `other` |
| `area` | string | up to 80 characters, may be empty (city or neighbourhood) |
| `address` | string | up to 200 characters, may be empty (only used as search text for the phone's maps app) |
| `mapLink` | string | optional field; empty, or an `https://` link of at most 500 characters (opened by "Open in Maps") |
| `notes` | string | up to 2000 characters, may be empty |
| `status` | string | `want` or `visited` |
| `plannedOn` | string or null | `YYYY-MM-DD` (date only), or null; must be null while `status` is `visited` |
| `visitedOn` | string or null | `YYYY-MM-DD` (date only), or null; must be null while `status` is `want` |
| `rating` | number (int) | 0 (not rated) to 5; must be 0 while `status` is `want` |
| `favourite` | boolean | |
| `createdBy` | string | uid of the creator; immutable |
| `createdAt` | timestamp | server time; immutable |
| `updatedAt` | timestamp | server time on every write |

Every field is required except `mapLink`, which is optional so places saved before it existed stay editable (the app always
writes it). `plannedOn` and `visitedOn` are written as explicit nulls. The app clears the fields that do not apply when the
status changes, so the rules and the app agree.

## `couples/{coupleId}/watchItems/{itemId}`

Movies, series and other titles (Watchlist tab). Like places, each entry is `shared` or `personal`, with the same two
scope-correct listeners. Document ID: a client-generated UUID. Text only: no posters, no movie database.

| Field | Type | Notes |
|---|---|---|
| `scope` | string | `shared` or `personal`; immutable |
| `ownerUid` | string | uid of the creator; immutable |
| `title` | string | 1-100 characters |
| `type` | string | `movie`, `series`, `web_series`, `documentary` or `other` |
| `genre`, `language`, `platform` | string | free text, up to 40 characters each, may be empty |
| `releaseYear` | number (int) or null | 1888 to 2100, or null |
| `description` | string | up to 500 characters, may be empty |
| `notes` | string | the review; up to 2000 characters, may be empty |
| `status` | string | `want`, `watching`, `watched`, `on_hold` or `dropped` |
| `rating` | number (int) | 0 (not rated) to 5; must be 0 while `status` is `want` |
| `watchedOn` | string or null | `YYYY-MM-DD` (date only), or null; may only be set while `status` is `watched` |
| `createdBy` | string | uid of the creator; immutable |
| `createdAt` | timestamp | server time; immutable |
| `updatedAt` | timestamp | server time on every write |

Every field is required (`releaseYear` and `watchedOn` are written as explicit nulls). Queries must filter on scope, exactly
like places, or the rules refuse them.

## `couples/{coupleId}/subscriptions/{subscriptionId}`

Recurring payments the couple tracks. Always shared (no scope), like trips: both partners read, create, edit and delete; the
listener is one whole-collection query. Document ID: a client-generated UUID.

| Field | Type | Notes |
|---|---|---|
| `name` | string | 1-80 characters |
| `amountMinor` | number (int) | what is paid each time, in minor units (cents), 1 to 99,999,999,999. Never a float |
| `currency` | string | three upper-case letters, per subscription (currencies are never added together) |
| `frequency` | string | `weekly`, `monthly`, `quarterly`, `half_yearly`, `yearly` or `custom` |
| `customEvery` | number (int) | 1 to 365; 1 unless `frequency` is `custom` |
| `customUnit` | string | `day`, `week`, `month` or `year`; `month` unless `frequency` is `custom` |
| `billingAnchor` | string | `YYYY-MM-DD`; every billing date is anchor + N intervals, so month-end dates do not drift |
| `nextBilling` | string | `YYYY-MM-DD` (date only) |
| `category` | string | `entertainment`, `music`, `software`, `utilities`, `health`, `education`, `shopping`, `news` or `other` |
| `paymentMethod` | string | free text such as "Visa ending 4242", up to 80 characters, may be empty; never a card number |
| `paidBy` | string | uid of the paying partner; must be one of the two members |
| `notes` | string | up to 500 characters, may be empty |
| `status` | string | `active`, `paused`, `cancelled` or `expired` |
| `cancelledOn` | string or null | `YYYY-MM-DD`; set when the status becomes cancelled |
| `lastRenewedOn` | string or null | `YYYY-MM-DD`; set by "Mark renewed" |
| `createdBy` | string | uid of the creator; immutable |
| `createdAt` | timestamp | server time; immutable |
| `updatedAt` | timestamp | server time on every write |

Every field is required (`cancelledOn` and `lastRenewedOn` are written as explicit nulls). Monthly and yearly equivalents are
calculated in the app and never stored.

## `couples/{coupleId}/loveNotes/{authorUid}` (love notes, plan item 20)

One current note per partner; the document id is the writer's uid. Only the writer may create, change or delete it
(no approval needed: it is theirs). The other partner may only set `heartedAt` (server time). Rewriting the text clears
the heart.

| Field | Type | Notes |
|---|---|---|
| `text` | string | 1-280 characters. |
| `createdAt`, `updatedAt` | timestamp | Server time; `createdAt` never changes. |
| `heartedAt` | timestamp or null | Set by the partner when they send a heart back; null on create and after every rewrite. |

Room table `love_notes` (v17). Backups include it; on restore only your own note is written back, without the heart.

## `couples/{coupleId}/importantDates/{dateId}` (special days, plan item 19)

Shared by both partners. Either may create or edit; deleting needs the other partner's approval (`importantDates` is a
delete-request kind).

| Field | Type | Notes |
|---|---|---|
| `kind` | string | `together`, `anniversary`, `birthday`, `custom`. Never changes. `together` only with id `together_since` (and that id only for `together`). |
| `title` | string | 1-60 characters. |
| `date` | string | `YYYY-MM-DD`, the original day (never a timestamp). |
| `yearly` | bool | Anniversaries and birthdays are always `true`, `together` is `false`, custom is the person's choice. |
| `createdBy` | string | The creator's uid; never changes. |
| `createdAt`, `updatedAt` | timestamp | Server time. |

Countdowns, "together for" and the yearly occurrences are calculated in the app and never stored. Room table `important_dates` (v16).

## `couples/{coupleId}/deleteRequests/{kind}_{itemId}` (approved deletes)

A shared item is deleted only when both partners agree. `kind` is the collection name (`reminders`, `bucketItems`, `places`,
`watchItems`, `trips`, `subscriptions`, `itineraryItems`, `packingItems`, `packingTemplates`, `expenses`, `holidays`).
Fields: `kind`, `itemId`, `title` (shown to the partner, 1-120 chars), `requestedBy` (uid, must be the signer), `createdAt` (server time).
The item must exist when asking. Requests cannot be updated. Either partner may delete a request (cancel or decline).
Approving = the OTHER partner deletes the item itself, which the rules allow only while the request exists and `requestedBy` is not them;
the approver then deletes the request. The children of a trip (plans, packing items, expenses, budget) may also be deleted while a request
for their trip exists. Not needed: "just me" items, leave, and a person alone in the space (`memberCount` 1).

## Periods and health records (Floralis integration, step 2; Room v18)

Six collections under `couples/{coupleId}`. **Both partners read all of them. Only the owner writes** (`ownerUid` must be the
signer and never changes; only the owner deletes; no delete approval is needed because nothing here is shared work).
Periods and the usual cycle length also need the writer's shared member record to say `gender == 'GIRL'` (see `members`).
Every document has `createdAt`/`updatedAt` = server time, except `cycleSettings` (`updatedAt` only). Dates are `YYYY-MM-DD`.
Unknown fields are refused.

| Collection / document id | Fields (all required unless noted) | Limits |
|---|---|---|
| `periods/{id}` | `ownerUid`, `start`, `end` (date or `null` while the period is in progress), `flow` (`SPOTTING` `LIGHT` `MEDIUM` `HEAVY`), `spotting` (bool), `notes`, `dailyFlow` (map date to `NONE` `SPOTTING` `LIGHT` `MEDIUM` `HEAVY`) | `end >= start`; notes <= 200; `dailyFlow` is a map of at most 14 entries (the rules cannot check its keys or values, the app does) |
| `cycleSettings/{uid}` | `ownerUid` (= the document id), `avgCycleLength`, `avgPeriodLength` | whole numbers, 15 to 60 and 1 to 14 |
| `weights/{id}` | `ownerUid`, `date`, `kg` | 20 to 400 |
| `heights/{id}` | `ownerUid`, `date`, `cm` (applies from `date` onwards) | 100 to 230 |
| `medications/{id}` | `ownerUid`, `name`, `dosage`, `time` (`HH:mm`), `startDate`, `endDate` (date or `null`), `repeat` (`DAILY` `WEEKLY` `ONCE`), `notes` | name 1 to 60; dosage <= 60; notes <= 200; `endDate >= startDate` |
| `medicationLogs/{medicationId}_{date}` | `ownerUid`, `medicationId`, `date`, `status` (`TAKEN` `SKIPPED`), `time` (`HH:mm` or empty) | the id must equal `medicationId_date` (one entry per medication per day); the medication must exist and be the writer's; `medicationId` and `date` never change |

Not stored in Firestore: insights, the yearly report, predictions, phases and the fertile or safe days (all calculated on each
phone from the periods, so nobody can edit them), and each person's own settings (device-local). Room tables: `periods`,
`cycle_settings`, `weights`, `heights`, `medications`, `medication_logs` (v18). The period's day-by-day flow is stored in Room as
`date=FLOW;date=FLOW` text and as a map in Firestore.

## Password vault (Room v19)

`couples/{coupleId}/vaultMeta/main` (one document): `keyId` (immutable), `wrappedKey`, `salt`, `iv` (base64), `iterations`,
`createdBy`, `createdAt`, `updatedAt`. Members read; create only with id `main`; update keeps `keyId`; never deleted.

`couples/{coupleId}/vaultEntries/{entryId}`: `ownerUid`, `keyId`, `cipher` (20 to 3000 characters; base64 of IV + AES-256-GCM
ciphertext of the JSON `{n,u,p,w,c,t}`), `createdAt`, `updatedAt`. Members read; only the owner creates or updates; delete only
when the document is already gone, the person is alone in the space, or the partner's delete request exists
(`deleteRequests/vaultEntries_{id}`). See SECURITY.md "Password vault". Rules tests: `rules-tests/tests/vault.test.js`.

## App visits (Room v21)

`couples/{coupleId}/appVisits/{id}`: one document every time either partner opens the app (even briefly). Fields:
`ownerUid`, `visitedAt` (server time). Both partners read every entry; only the owner may create (with their own uid and the
server time); **entries are never updated**; only the owner deletes their own, and no partner approval is needed (the app
deletes its own old entries automatically, see below). Unknown fields are refused.

This is shown to both partners in the More tab ("`<partner>`'s app activity": today's timestamps and a count) and there is no
setting to turn it off. An entry stays visible through the end of the calendar day *after* the day it was created (so a
Monday visit is still shown on Tuesday night, then gone starting Wednesday); each phone deletes its own expired entries once
a day (`AppVisitCoordinator`), the same way `loveNotes` clean themselves up. Room table: `app_visits` (v21). Rules tests:
`rules-tests/tests/appVisits.test.js`.

## Custom categories and shared safe days (tasks 41 and 46; Room v20)

- **Custom category.** Wherever a category is chosen (bucket items, places, subscriptions, packing items, expenses) the person can pick
  "Custom" and type their own word. It is stored in the same `category` string as `other|My text` (custom text 1-30
  characters, no emoji). The rules accept a listed key, or `other|` followed by 1-30 characters. The custom word is never
  added to the dropdown list. Old documents are unchanged; no Room migration was needed.
- **`cycleSettings/{uid}.safeDays`** (optional bool, default false). Her switch for showing safe-day dots in the Health
  calendar. Only she can write it; her partner reads it and sees the same dots (Health calendar only, never on Home).
  Room v20 added the column `cycle_settings.safeDays` (migration 19 to 20, default 0).

## Indexes

None required yet (`firestore.indexes.json` is empty). The "active invite" lookup filters on `createdBy` only and
does the rest locally to avoid a composite index. The two reminder queries, the two bucket-item queries
and the trips listener (no filter at all) use only equality filters or none, which Firestore serves from automatic single-field indexes.

## Deploying the rules

```
cd <repo root>
firebase login
firebase deploy --only firestore:rules --project <your-firebase-project-id>
```

Or paste `firestore.rules` into Firebase console → Firestore Database → Rules → Publish.
Without published rules, a database created in production mode rejects every request.

## Running the rules tests (local emulator, no cloud usage)

Requires Node.js 20+ and Java 21+.

```
cd rules-tests
npm install
npm test
```
