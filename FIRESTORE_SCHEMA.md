# Two Fold — Firestore schema

Status: covers **authentication, pairing, reminders and the bucket list**. Module collections are added as each module is built.
Paths are defined once in `core/firestore/FirestorePaths.kt`. All timestamps are Firestore server timestamps (UTC).

## `users/{uid}`

| Field | Type | Notes |
|---|---|---|
| `displayName` | string | 1–40 characters |
| `coupleId` | string \| null | `null` until the user creates/joins a space; set once |
| `createdAt` | timestamp | server time |

Readable/writable only by `uid`. Never deletable.

## `couples/{coupleId}`

| Field | Type | Notes |
|---|---|---|
| `createdBy` | string | uid of the creator |
| `memberIds` | array<string> | 1 or 2 uids; creator first |
| `memberCount` | number | 1 or 2; equals `memberIds.size()` |
| `createdAt` | timestamp | server time |

Readable by members. After creation the only allowed change is the join (`memberIds` + `memberCount` 1 → 2).

## `couples/{coupleId}/members/{uid}`

| Field | Type | Notes |
|---|---|---|
| `displayName` | string | 1–40 characters; the member may rename themselves |
| `joinedAt` | timestamp | server time |
| `inviteCode` | string | only on the joiner's document; the code consumed to join |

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

## `invites/{code}`

Document ID: 10 characters from `ABCDEFGHJKMNPQRSTUVWXYZ23456789`.

| Field | Type | Notes |
|---|---|---|
| `coupleId` | string | target space |
| `createdBy` | string | uid |
| `createdAt` | timestamp | server time |
| `expiresAt` | timestamp | ≤ 25 h after creation (client uses 24 h) |
| `used` | boolean | flips `false → true` once |
| `usedBy` | string \| null | uid of the joiner |

`get` by ID: any signed-in user. `list`: only queries filtered on `createdBy == auth.uid`.

## Indexes

None required yet (`firestore.indexes.json` is empty). The "active invite" lookup filters on `createdBy` only and
does the rest locally to avoid a composite index. The two reminder queries and the two bucket-item queries
use only equality filters, which Firestore serves from automatic single-field indexes.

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
