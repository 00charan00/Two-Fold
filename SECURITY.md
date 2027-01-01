# Two Fold — Security

Two Fold has **no backend server** (Firebase Spark plan, no Cloud Functions). All access control is enforced by
Firestore Security Rules in [`firestore.rules`](firestore.rules); the app's UI checks are for usability only.
The rules are tested against the Firebase Emulator in [`rules-tests/`](rules-tests/).

## Authentication

- Firebase Authentication, **email + password**. Each partner has their own account.
- Passwords are handled entirely by Firebase Auth; the app never stores them.
- Sign-in errors for unknown email and wrong password are reported identically by Firebase
  (email-enumeration protection), and the password-reset message is the same whether or not an account exists.

## Data model relevant to security

| Path | Purpose |
|---|---|
| `users/{uid}` | Own profile, readable only by its owner. `coupleId` is `null` until the user belongs to a space. Also holds the optional "About you" answers: `gender` (GIRL or BOY, **write-once**, locked by the rules), `birthday` and `commitmentDate` (valid `YYYY-MM-DD` text). |
| `couples/{coupleId}` | `memberIds` (array) and `memberCount` (1 or 2). |
| `couples/{coupleId}/members/{uid}` | One document per member (display name, join time, optional `gender`). The gender here can only be written once and must equal the one on the member's own profile, so nobody can claim a different gender to the partner than they saved, and the partner cannot write it at all. The couple's Health screens will trust this field. |
| `invites/{code}` | The document ID **is** the secret code. |

| `couples/{coupleId}/periods`, `cycleSettings` | Her periods and usual cycle length. **Both partners read; only a Girl writes, and only her own** (`ownerUid` is the signer and never changes). The server decides "Girl" from the shared member record, whose gender is write-once and must match the person's own profile, so the boy cannot write periods and nobody can switch later. |
| `couples/{coupleId}/weights`, `heights`, `medications`, `medicationLogs` | Health records. Both partners read; **only the owner writes or deletes**. A taken-log entry must belong to the writer's own medication and uses the fixed id `<medicationId>_<date>`. |

See [FIRESTORE_SCHEMA.md](FIRESTORE_SCHEMA.md) for fields.

**Honest limits of the period and health data (Firestore is not end-to-end encrypted):** Google encrypts the data in transit and at
rest, but it is readable to the app's Firebase project owner, and the local copy on each phone (Room) is not encrypted. Anything
calculated from shared data (predictions, phases, insights) can be recomputed by whoever can read the periods, which is both
partners by design. The rules cannot inspect the keys and values of the `dailyFlow` map of a period; the app validates them and the
rules cap its size. The lock screen that protects this data on the phone is a later step and does not exist yet.

## Pairing and the two-member limit

1. **Create**: one batch/transaction creates the couple (`memberIds == [me]`, `memberCount == 1`), my member
   document, and sets my `users/{uid}.coupleId`. Rejected if I already have a `coupleId`.
2. **Invite**: a member of a one-member space creates `invites/{code}` (10 chars from a 31-symbol alphabet, about
   49.5 bits, generated with `SecureRandom`; valid 24 h, the rules accept up to 25 h for clock skew).
   Once the space has two members no new invite can be created.
3. **Join**: the joiner commits one transaction that (a) flips the invite to `used = true, usedBy = me`,
   (b) appends me to `memberIds` and sets `memberCount = 2`, (c) creates my member document containing the code,
   (d) sets my `coupleId`. The rules check each document against the **after-state of the others**
   (`getAfter`/`existsAfter`), so no partial join is possible, and they require the invite to exist, be unused and
   unexpired, belong to that couple, and the couple to still have exactly one member.

Properties enforced by the rules (and covered by `rules-tests/tests/pairing.test.js`):

- Unauthenticated users can read or write nothing.
- Only members can read a couple or its members. Users can read only their own profile.
- A space can never exceed two members, and `memberIds` can only change via the single legitimate join.
- An invite is single-use and cannot be consumed after expiry.
- A user already in a couple cannot create or join another. A creator cannot join their own space.
- Members can rename only themselves; membership, couples and members cannot be deleted.
- Invites can be fetched by ID but not enumerated; a creator can list only their own invites.

## Personal vs shared records

Reminders, bucket-list/wishlist items, places and watchlist entries carry a `scope`. **Both partners can READ every record, including the
other partner's `personal` ("Just me") ones; only the owner can edit, complete or delete a `personal` record**: the partner's
writes are refused by the rules, not just disabled in the UI (this changed on 2026-12-31; before, the partner could not read them at
all). `shared` records can be changed by both members. `scope`, `ownerUid`, `createdBy` and `createdAt` cannot be changed after
creation, `createdBy`/`ownerUid` must equal the caller on create, and `updatedAt` must be the server's time. Every member may list the
whole collection with one unfiltered query. The partner's "Just me" reminders never raise a notification on this phone. This is covered by `rules-tests/tests/reminders.test.js` and `rules-tests/tests/bucket.test.js`.

**Trips are shared only.** `couples/{id}/trips` has no `scope`: every document belongs to both partners, so any member
can read, create, edit and delete and no one else can. Every field is validated (types, lengths, date-only
`YYYY-MM-DD` text, `endDate >= startDate`), `createdBy` must equal the caller on create, `createdBy`/`createdAt` are
immutable and `updatedAt` must be the server's time. Covered by `rules-tests/tests/trips.test.js`. Limits the rules
cannot express (366-day maximum, real calendar days) are checked in the app and are not a security boundary.

**Itinerary items** (`couples/{id}/itineraryItems`) follow the same model: members only, every field validated (date-only
`YYYY-MM-DD`, wall-clock `HH:mm` or null, length limits), `createdBy`/`createdAt`/`tripId` immutable, `updatedAt` the
server's time. A new item must reference a trip that exists (`exists()` in the rules). Covered by
`rules-tests/tests/itinerary.test.js`. "The date is inside the trip" is an app-side check, not a security boundary.

**Packing items and templates** (`packingItems`, `packingTemplates`) follow the same model: members only, every field
validated, `createdBy`/`createdAt` immutable (and `tripId` for items, which must exist on create), `updatedAt` the
server's time. Covered by `rules-tests/tests/packing.test.js`. Rules cannot inspect list contents, so a template's items
are one text whose total size is limited by the rules; the per-item checks are app-side and not a security boundary.

**Expenses and trip budgets** (`expenses`, `tripBudgets`) follow the same model: members only, every field validated
(amounts must be integers from 1 to 99,999,999,999, never floats; `split` and `category` from fixed lists; date-only
dates), `createdBy`/`createdAt` immutable (and `tripId` for expenses, which must exist on create), `updatedAt` the
server's time. `paidBy` must be one of the couple's two members, checked against `memberIds` by the rules, so a payer
cannot be forged. A trip has at most one budget record because its document id is the trip's id. Covered by
`rules-tests/tests/expenses.test.js`. Not enforced by the rules (app-side only, not security boundaries): that the
currency is a real ISO code and that it cannot change once a trip has expenses.

**Office schedule** (`officeSchedules`, `officeExceptions`, `holidays`, `leaves`): both partners can read everything
(the combined calendar needs it), but the rules decide who can write. (`officePatterns`, the removed usual week, can no
longer be read or written; only its owner can delete their old document.) A person can only write their own schedules, their own exceptions (the id must be `<uid>_<date>` and `uid` must be the signer) and
their own leave (`uid` must be the signer on create and is immutable). The partner can see them, not change or delete
them. A schedule (`officeSchedules`, id `<uid>_<startDate>`) is the same: readable by both, written only by its owner, every week exactly seven of the letters o, h and x, `repeat` 1 to 4, `anchor` inside it and an `endDate` that is a real date not before `startDate` (the app also refuses overlaps and runs longer than 366 days). Each phone deletes only its own old records (`OfficeRetention`); the rules already let only the owner delete. Holidays are per person too (you work at different offices): a holiday belongs to its creator (`createdBy`, which
must be the signer on create and never changes), the partner can read it but only the creator edits or deletes it. Every field is validated, dates are date-only text,
`endDate >= startDate` for leave, and `updatedAt` is the server's time. Leave kinds are `annual`, `casual`, `sick`, `bereavement`, `earned`
and the old `other`; a half day (`part` = `first` or `second`) must be a single day. The yearly leave allowance
(`leaveAllowances`, id `<uid>_<year>`) is readable by both partners but written only by its owner: every amount must be
a whole number from 0 to 99999 (hundredths of a day), and `uid` and `year` never change. Covered by `rules-tests/tests/office.test.js`.
Not enforced by the rules (app-side only): the 366-day limit on one block of leave and the no-overlap check.

**Places** (`places`) are `shared` or `personal` like the bucket list: a shared place can be read, edited and deleted by
both members; a personal one is readable by both but can be edited and deleted only by its owner. Every
field is validated (category and status from fixed lists, length limits, `plannedOn`/`visitedOn` date-only text or null,
`rating` an integer 0-5, `favourite` a boolean, `mapLink` empty or an `https://` link, so never `javascript:` or `intent:`),
a place still marked `want` has no visit date and no rating, a `visited` one has no planned date, `scope`, `ownerUid`,
`createdBy` and `createdAt` are immutable and `updatedAt` is the server's time. Covered by
`rules-tests/tests/places.test.js`. Privacy: no images or coordinates are stored, and the app calls no maps service.
"Open in Maps" only hands the place's link (or name and address) to the phone's own maps app or browser when the user taps it.

**Watchlist** (`watchItems`) follows the same model as places: `shared` or `personal` scope (a personal entry is readable by both, changeable only by its owner),
identity fields are immutable and `updatedAt` is the server's time. Every field is validated (type and status from fixed
lists, length limits, `releaseYear` null or 1888-2100, `rating` an integer 0-5 and 0 while still "want", `watchedOn`
date-only text that is only allowed while the status is `watched`). Covered by `rules-tests/tests/watch.test.js`. No
posters, no movie database and no network calls: everything is typed in by the couple.

**App visits** (`appVisits`) are the one deliberately non-optional, always-mutual exception in this app: every time either
partner opens the app, a record of `ownerUid` + the server's time is created, and **both partners can always read every
entry, with no setting to turn this off** (see the "App activity" card in the More tab, FIRESTORE_SCHEMA.md). Only the
owner may create their own entry (with the server's time, never a client-supplied one); entries are never updated; only
the owner may delete their own, and no partner approval is needed, because the app deletes its own entries automatically
once they are outside the retention window (`AppVisitLogic`, `AppVisitCoordinator`). Covered by
`rules-tests/tests/appVisits.test.js`.

## App lock (this phone only)

More > App lock puts the whole app behind the phone's own screen lock (fingerprint or face when set up, otherwise the PIN, pattern
or password) through the system `BiometricPrompt` with `BIOMETRIC_STRONG or DEVICE_CREDENTIAL`. There is no separate app PIN, so
there is nothing extra to forget and nothing for the app to store. Code: `security/AppLock.kt` (state, per phone, in
SharedPreferences `app_lock`), `security/AppLockGate.kt` (the full-screen cover), `security/DeviceAuth.kt` (the prompt),
`security/LockPolicy.kt` (when to lock again), `feature/more/AppLockSection.kt` (the switch).

- Off by default. It is a per-phone choice and is never synced to the partner.
- Turning it on or off needs the phone's screen lock first, so someone holding an unlocked phone cannot change it. It cannot be
  turned on at all if the phone has no screen lock; if the screen lock is removed later, the app lock switches itself off instead
  of locking the owner out.
- The app is locked at every cold start and when it returns after more than 60 seconds away (a quick look at another app or a
  short file-picker visit does not lock). While locked, a cover hides everything, swallows touches and hides the content from
  screen readers; the app underneath keeps its place, so unlocking returns to the same screen.
- While the lock is on the window is `FLAG_SECURE`: no screenshots and a blank picture in the recent-apps list.
- It does not stop reminders from ringing (a notification shows its title; the lock-screen visibility of health reminders is
  already private) and it does not encrypt the local database: it protects against someone picking up an unlocked phone, not
  against someone with the phone's files. Firestore security rules stay the real protection for the data on the server.
- A file-picker visit longer than the grace time locks the app on return; the person unlocks and the picked file is still handled.

## Password vault (Explore tab)

The vault stores logins that both partners can read. Because the Firestore rules cannot hide a field from one member of a
couple, the secrecy comes from encryption done on the phone, not from the rules.

- **Vault key.** A random 256-bit key made on the first phone. Every login is encrypted with AES-256-GCM (new random
  12-byte IV each time, the entry id as associated data so a ciphertext cannot be moved to another entry). Firestore, Room,
  the backup file and the delete-request documents never hold a readable name, user name, password, website or note.
- **Passphrase.** The two of you choose one vault passphrase (at least 8 characters). The vault key is wrapped with a key
  derived from it (PBKDF2-HMAC-SHA256, 210,000 rounds, random salt) and the wrapped key is stored in `vaultMeta/main`.
  Changing the passphrase re-wraps the same key, so no login is rewritten. **There is no recovery**: if both of you forget
  it, the logins are gone. Someone who reads the database sees only the wrapped key, so a weak passphrase can be guessed
  offline: use a long one.
- **On each phone.** After the passphrase is typed once, the vault key is kept sealed by an Android Keystore key
  (`SecretBox`) under the person's uid. "Lock the vault on this phone" removes it.
- **Seeing a password** (show or copy) asks for the phone's own PIN, pattern or fingerprint every time. A phone with no
  screen lock cannot show passwords. The screen is `FLAG_SECURE` (no screenshots, blank in the recent-apps list). Copied
  passwords are marked sensitive and removed from the clipboard after 30 seconds.
- **Who may do what** (rules): both read everything; only the owner creates or changes a login; deleting needs the
  partner's approval like every shared item (the request shows only the generic title "saved login"). `vaultMeta/main` can be created
  once, the `keyId` can never change, and it cannot be deleted. Set-up uses a Firestore transaction so two phones cannot
  create two different vaults.
- **Backup.** `vault_entries` is in the backup file, but only as the scrambled text; restoring needs the same passphrase.
- **Known limits.** Anyone who has the unlocked phone plus its screen lock can read the logins. A partner who is unlocked
  can copy everything (by design: both can read). Login names of other apps are not checked for strength.

## Text input and custom categories (tasks 40-41)

- Emoji are refused in every text field and stripped from restored backups (`domain/text/EmojiGuard`). This is an app-side
  rule only: the Firestore rules do not inspect characters, so a modified client could still store one.
- A custom category is stored as `other|text` (text 1-30 characters). The rules check the length with a pattern, so a custom
  value cannot be used to store a long text.
- Safe days: the switch is hers (`cycleSettings/{uid}.safeDays`, only she can write). Her partner can read it by design.

## Android components and permissions

- Permissions requested: `ACCESS_NETWORK_STATE` (online/offline indicator), `POST_NOTIFICATIONS` (reminders),
  `SCHEDULE_EXACT_ALARM` (optional, on-time reminders) and `RECEIVE_BOOT_COMPLETED` (rebuild alarms after a reboot).
  Internet access comes from the Firebase SDK. No storage, location, contacts or camera permissions.
- `ReminderAlarmReceiver` is **not exported**; it is reachable only through the app's own PendingIntents.
- `RescheduleReceiver` is exported so the system can deliver boot/time-change broadcasts. It ignores any other action
  and reads nothing from the intent; a forged broadcast can at most trigger a harmless re-sync of local alarms.
- Notification content (reminder titles/notes) is shown on the lock screen according to the user's system settings.

## Known limitations (no trusted backend)

These are inherent to a serverless design; they are documented rather than hidden.

1. **No brute-force throttling of invite codes.** The rules cannot count failed guesses. Protection relies on code
   entropy (~2^49), a 24-hour lifetime and single use. Guessing a *valid* code within its lifetime is
   impractical, but it is not rate-limited.
2. **Anyone holding a valid code can join** while it is valid. Treat codes like passwords: share them privately.
   Codes cannot currently be revoked from the UI (the rules allow the creator to delete one).
3. **No leaving or re-pairing.** Members cannot leave, and spaces and members cannot be deleted by clients.
   This deliberately prevents unilateral removal of the other partner. A future migration would need an
   explicit two-party flow.
4. **Clock skew.** Expiry is validated against the server time in the rules; the client sets `expiresAt` from its
   own clock, so a device with a badly wrong clock may fail to create invites.
5. **Display names are user-chosen** and visible to the partner. They are length-checked but not otherwise moderated.
6. **Pairing needs connectivity.** These operations use transactions, which fail offline instead of being queued,
   so a "join" can never be applied unexpectedly later.
7. Rules protect Firestore data only. Data cached on a device is protected by the Android sandbox and the
   device's own lock screen / encryption.
8. **Local data on sign-out.** The app wipes its Room database on sign-out or when the couple space changes. The
   Firestore SDK's own on-device cache is not cleared (clearing it requires terminating the client, which would
   need an app restart). Another person using the same unlocked Android profile cannot read it through the app,
   but it is not wiped from storage until app data is cleared or the app is uninstalled.
9. **Last-writer-wins per field.** If both partners change the *same* field at nearly the same time, the later
   server write wins. Different fields merge; delete beats edit. See ARCHITECTURE.md.

## Reporting

This is a private project; report issues to the repository owner.
