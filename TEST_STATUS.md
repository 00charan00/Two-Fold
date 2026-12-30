# Two Fold: what has been tested, and what has not

Written so a new session (or the user) can see at a glance how far each part has been **proven**, not just built.
Update this file in the same commit as any change. Be honest: "built" is not "tested", and "unit-tested" is not "seen
working on a phone".

## Levels used below

| Level | Meaning |
|---|---|
| **Rules** | Firestore security rules checked by emulator tests in `rules-tests/` (`npm.cmd test`). |
| **Unit** | JVM unit tests (domain logic, validation, repositories against fakes). `.\gradlew.bat testDebugUnitTest`. |
| **Build/Lint** | `assembleDebug` + `lintDebug` succeed. |
| **Migration** | The Room migration SQL was compared with the exported schema JSON. NOT the same as running it on a phone. |
| **Live** | Seen working on an emulator (one phone) by a person or the agent. |
| **Two-phone** | Seen working across two emulators/phones signed into the same space. |
| **None** | Not tested at all. |

## What exists for tests at all

- Firestore rules: 248 emulator tests, all passing (last run with the watchlist rules).
- Unit tests: all passing at the last run, no failures or errors.
- Instrumented tests (Room DAO, real migrations on a device, Firestore error mapping): **none exist**.
- Compose UI tests and ViewModel tests: **none exist** (the screens and view-models are only exercised by hand).
- The `adb` tool hung while two emulators ran, so nothing built after Module 4 stage 3 has been seen on a device.

## Per area

| Area | Rules | Unit | Build/Lint | Migration | Live | Two-phone |
|---|---|---|---|---|---|---|
| Auth, pairing, invites | yes | partly | yes | n/a | yes | yes |
| Sync engine (offline queue, status bar) | yes | yes | yes | yes | yes | partly |
| Module 1 Reminders (incl. notifications) | yes | yes | yes | yes | yes (notification delivered) | **no** |
| Module 2 Bucket list and wishlist | yes | yes | yes | yes (installed over v1) | yes (create, complete, delete) | **no**; editing and "Just me" not exercised |
| Module 3 Travel: trips, itinerary, packing, budget | yes | yes | yes | yes | yes (before the Group A additions) | partly (trip, expense, delete) |
| Module 3 Group A additions (trip status, itinerary end time + reorder, packing categories, expense notes + breakdown, template editing, uncheck all) | yes | yes | yes | SQL checked only | **no** | **no** |
| Module 4 Office: calendar, patterns, holidays, leave (month view) | yes | yes | yes | yes | yes, one emulator | **no**; partner row never seen with real data |
| Module 4 Group A additions (week + agenda views, filters, casual + custom leave, holiday and partner-leave notices, partner-change alerts) | yes | yes | yes | SQL checked only | **no** | **no** |
| Module 4 notifications (leave tomorrow, morning note, alarms) | n/a | yes (planner, change detector, codec) | yes | n/a | **no** | **no** |
| Module 5 Places (scope, planned date, categories, filters, map link) | yes | yes | yes | SQL checked only (v8 to v12) | **no** | **no** |
| Module 6 Watchlist | yes (20 tests) | yes (40 tests) | yes | SQL compared with `13.json` | **no** | **no** |
| Module 7 Subscriptions | not built | not built | not built | not built | not built | not built |
| Home dashboard | not built | not built | not built | not built | not built | not built |
| Backup / Restore | not built | not built | not built | not built | not built | not built |

## Things nobody has verified yet (do these before calling a module "done")

1. **Every Group A feature and the map link on a phone.** Open each screen, add/edit/delete, restart the app.
2. **Room migrations on a device.** Install the new build over an older one that has data (v8 to v13), confirm the app
   starts and old rows still show. Only the SQL text has been compared, never executed.
3. **Two-phone checks** for Reminders, Bucket list, Places, Watchlist, itinerary, packing and Office (the partner row,
   free days together, partner-change alerts).
4. **Office notifications** (morning note, "leave tomorrow", "holiday tomorrow", partner changed schedule) arriving in
   the background, plus reboot / time-zone rebuild of alarms.
5. **Edge cases around offline**: edit while offline, then reconnect; delete on one phone while the other is editing.
6. **Dark theme and accessibility** (TalkBack, large fonts) across every screen.
7. **The random picker** and every Watchlist filter/sort with real data on a phone.
8. **Rules published?** The user publishes `firestore.rules` by hand in the Firebase console. After each rules change
   they must publish again; unpublished rules show up as "sync failed" on the phone. Watchlist rules are NEW and not yet
   published as of this file's last edit.

## Test commands

```
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug --console=plain *> gradle-out.log; "exit=$LASTEXITCODE"
cd rules-tests; npm.cmd test *> rt.log
```

Check `gradle-out.log` for `BUILD SUCCESSFUL` and the XML in `app/build/test-results/testDebugUnitTest` for
`failures="[1-9]"` / `errors="[1-9]"`. Check `rules-tests/rt.log` for `# fail 0`.
