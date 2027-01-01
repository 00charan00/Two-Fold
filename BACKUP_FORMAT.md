# Two Fold backup format (version 1)

The More tab can save the couple's data to one JSON file and bring it back later. The file is plain, readable JSON on
purpose, so it stays useful without this app. The code is in `app/src/main/java/com/twofold/app/data/backup/`.

## How the file is made and chosen

- Saving and restoring use the Storage Access Framework (the system file picker), so the app asks for **no storage
  permission** and can only touch the file the person picks.
- By default the file is **not encrypted**: anyone who has it can read it (the More tab says so). The person can choose a
  **password** when saving; the file is then encrypted (see "Password-protected files" below).
- A backup is made from this phone's local database. That database holds exactly what the signed-in person may see: all
  shared records, their own private ("just me") records, and the office schedule and leave of both partners (which both
  can read). The other partner's private records are never on this phone, so they are never in the file.
- Settings are **not included**: the notification switches and times are stored per phone, and the invite code is
  deliberately never saved.
- The device-only "waiting to sync" flag (`pendingSync`) is not exported.

## Layout

```json
{
  "format": "twofold-backup",
  "schemaVersion": 1,
  "createdAt": "2026-12-31T10:00:00Z",
  "appVersion": "1.0",
  "coupleId": "<the couple space id>",
  "exportedBy": { "uid": "<uid>", "displayName": "Sharu" },
  "counts": { "trips": 1, "reminders": 3 },
  "checksum": "<64 hex characters>",
  "tables": {
    "trips": [ { "id": "...", "coupleId": "...", "name": "...", "...": "..." } ],
    "reminders": [ ... ]
  }
}
```

- `format` must be `twofold-backup`. `schemaVersion` is a whole number. `counts` is informational.
- `checksum` is a SHA-256 fingerprint of the records (`BackupChecksum`): every table name, then every record's columns in
  name order with their values, whole numbers always printed without a decimal point. A file whose checksum does not match is
  refused as damaged ("the file was changed or damaged"). Files written before the checksum existed have none and still open.
  Adding the checksum did not change `schemaVersion`, because older files stay valid.
- Each key under `tables` is the name of a local table; its value is a list of records, one JSON object per record whose
  keys are the column names of that table (see `app/schemas/.../<version>.json`, which is exported by Room, and
  `FIRESTORE_SCHEMA.md` for what the fields mean).
- Values are only text, whole numbers, decimal numbers (only weights and heights), true/false or null. Money is whole minor units (cents), never a fraction.
  Dates without a time of day are `YYYY-MM-DD` text. Moments in time are epoch milliseconds (`...Ms` columns).
- Tables in version 1, in the order they are restored (a record's parent comes before it): `trips`, `reminders`,
  `bucket_items`, `places`, `watch_items`, `subscriptions`, `holidays`, `packing_templates`, `itinerary_items`,
  `packing_items`, `expenses`, `trip_budgets`, `office_exceptions`, `leaves`, `important_dates`, `love_notes`, and
  (added with the period and health records, still format 1 because a table missing from a file is simply empty)
  `periods`, `cycle_settings`, `weights`, `heights`, `medications`, `medication_logs`, and `vault_entries` (24 tables in all;
  the vault table holds only the scrambled `cipher` text, never a readable password, and only the restoring person's own
  logins are brought back; restoring needs the same vault passphrase to read them). The six health tables
  belong to one person: a restore only brings back the records whose `ownerUid` is the person restoring, so nobody can
  restore (or overwrite) the partner's periods or health records, and the server rules would refuse it anyway. A
  `medication_logs` record is only restored with its medication.
- A table that is missing from the file is treated as empty, and a table the app does not know is ignored (so a file from
  a future version still restores what this version understands, unless its `schemaVersion` is newer; see below).

## Password-protected files

When a password is chosen, the normal backup text above is encrypted and wrapped in a small JSON document:

```json
{
  "format": "twofold-backup-encrypted",
  "version": 1,
  "kdf": "PBKDF2WithHmacSHA256",
  "iterations": 210000,
  "salt": "<base64, 16 random bytes>",
  "iv": "<base64, 12 random bytes>",
  "ciphertext": "<base64: AES-256-GCM of the backup text, with its 128-bit tag>"
}
```

- The key is made from the password with PBKDF2-HMAC-SHA-256 (the iteration count is stored; files asking for fewer than
  10,000 or more than 2,000,000 are refused). Every file gets a fresh random salt and IV. The additional authenticated data is
  the text `twofold-backup-encrypted:1`.
- GCM detects both a wrong password and any change to the file; either way the app says the password is wrong or the file was
  changed, and reads nothing. **A lost password cannot be recovered**; the screen says so before saving.
- Restoring a protected file asks for the password, then continues exactly like a plain file (same checks, same preview).
- Code: `BackupCrypto` and `BackupChecksum` in `data/backup/BackupSecurity.kt` (unit-tested in `BackupSecurityTest`).

## Automatic backups

On the More tab the person can pick a folder once (Storage Access Framework folder picker; the app keeps a persistable
permission for that folder only). WorkManager then writes a backup there every day or every week (`AutoBackupWorker`,
Android chooses the exact time). Details (`data/backup/AutoBackup.kt`):

- File names are `twofold-auto-YYYY-MM-DD.json`, or `...-encrypted.json` with a password. A file is never overwritten: when the
  name is taken the system picks another (`... (1).json`).
- Only the newest 7 automatic files are kept; older ones **that start with `twofold-auto-`** are deleted. Files the person saved
  themselves, or anything else in the folder, are never touched.
- A password for automatic backups is optional. It is stored on this phone only, encrypted with an AES key that lives in the
  Android Keystore. If it can no longer be opened (for example after the phone was restored), no backup is made and the screen
  asks for it again: the app never silently falls back to an unprotected file.
- The settings (folder, on/off, every day or week, last success, last problem) are per phone and are not part of any backup.
- "Back up now" runs the same job at once. The last success time and the last problem are shown on the card.

## Versions and migration

`BackupCodec.CURRENT_VERSION` is the version this build writes. A file with a **newer** version is refused with a clear
message ("update the app"), because this build cannot know what changed. A file with an **older** version is passed through
`BackupCodec.migrate`, where each future format change adds one step so old backups keep restoring. There is only version 1
so far, so that step does nothing yet. Every change to the format must bump the version and add its migration step plus a
test.

### Changes since the first version (no version bump needed)

- The "usual week" was removed, so the table `office_patterns` is gone (**25 tables** in all now). A file made before that may still
  hold it; it is ignored on restore. `office_schedules` has a new column `endDate` (the last day a schedule applies); a file
  made before it has none, and restore then gives the schedule the default length (start + 89 days).

- `leaves` has an optional column `part` (`full`, `first` or `second`; a backup made before half days has none and restores
  as `full`). A new table `leave_allowances` (one record per person per year: the leave-type switches, the typed days in
  hundredths of a day, and the twelve Earned months as `earned`, comma-separated) makes **25 tables** in all; an older
  file simply has none. A further table, `office_schedules` (a person's quarter schedules: the start date, how many weeks
  it repeats over, and the weeks as `w1` to `w4`, seven letters each), makes it **26 tables**. Like the other personal
  schedule tables (and keeping in mind that old records are tidied away after a while, see `OfficeRetention`), a restore brings back only the restoring person's own `leaves`, `leave_allowances`, `office_schedules` and
  (now that holidays belong to one person) `holidays`.

- `cycle_settings` has an optional boolean column `safeDays`. A backup made before Room v20 has no such column; restore
  reads it with a default of `false` (`RowReader.bool(name, default)`).
- Text read from a file has emoji removed (an emoji-only value becomes "-"). Custom categories are plain text in the
  existing `category` column (`other|text`).

## What restore does (and never does)

Restore **only adds**. It never overwrites and never deletes.

1. The person picks a file. The app reads it (at most 20 MB, read in pieces) and checks it: it must be valid JSON, have
   `format` `twofold-backup`, a supported `schemaVersion`, a `tables` object of lists of records, and the same `coupleId` as
   the space this phone is signed into (a backup from another couple space is refused).
2. The app works out, record by record, what would happen, and shows it **before changing anything**: for each kind of
   record how many would be added, how many are already here, and how many are skipped, with the reasons.
3. Only after the person taps "Add N records" are the missing records written.

For each record:

| Situation | Result |
|---|---|
| The id is not on this phone | **Added** |
| The id is already on this phone | **Already here**: kept exactly as it is, never overwritten |
| The same id appears twice in the file | the first is used, the repeat is skipped |
| A required field is missing, empty or of the wrong kind | skipped as **damaged**; the first few are listed with the field name |
| A private ("just me") record that belongs to the other partner | skipped (they restore their own) |
| The other partner's schedule, one-day changes or leave | skipped (only that person can restore them) |
| A trip's itinerary, packing item, expense or budget whose trip is neither on the phone nor in the file | skipped |
| An expense or subscription that names a payer who is not one of the two partners | skipped |

Because restoring the same file twice finds every record "already here", it is safe to repeat.

Added records are written to Firestore like any other save (so they reach the partner's phone and obey the security
rules). The server only accepts records created by the signed-in person, so every restored record is **created as the
person restoring** ("Added by you") and shows the day of the restore as its creation time. The original creator and
creation time are not kept. Restoring N records uses N Firestore writes of the free daily allowance (20,000 on the Spark plan).

## Limits

- **App visits are deliberately not backed up or restored.** That table (`app_visits`, each time someone opened the app)
  is short-lived by design and deletes itself within about a day or two (see FIRESTORE_SCHEMA.md "App visits"); a backup
  would only ever hold a stale slice of it, so it is left out, the same way insights and predictions are calculated and never stored.
- Edits and deletions made after a backup are not undone by a restore; records deleted since are simply added back if
  they are missing.
- Restoring into a different couple space (for example after the space was recreated) is not supported yet.
- No cloud storage of our own: a backup exists only where the person saves it (a cloud-synced folder works if they choose one).
