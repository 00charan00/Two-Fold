# Two Fold — Firestore schema

Status: covers **authentication and pairing** (Phase 2). Module collections are added as each module is built.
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
does the rest locally to avoid a composite index.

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
