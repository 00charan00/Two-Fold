import { readFileSync } from 'node:fs';
import { after, before, beforeEach, describe, it } from 'node:test';
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import {
  Timestamp,
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  serverTimestamp,
  setDoc,
  updateDoc,
} from 'firebase/firestore';
import { askToDelete, removeAsAdmin } from './deleteHelpers.js';

const ALICE = 'alice';
const BOB = 'bob';
const CAROL = 'carol';
const COUPLE = 'couple1';
const TRIP = 'trip1';

let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-twofold',
    firestore: { rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8') },
  });
});

after(async () => env.cleanup());

beforeEach(async () => {
  await env.clearFirestore();
  // Alice and Bob are paired and have one trip; Carol is a member of nothing.
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'couples', COUPLE), {
      createdBy: ALICE, memberIds: [ALICE, BOB], memberCount: 2, createdAt: Timestamp.now(),
    });
    await setDoc(doc(db, 'couples', COUPLE, 'members', ALICE), { displayName: 'Alice', joinedAt: Timestamp.now() });
    await setDoc(doc(db, 'couples', COUPLE, 'members', BOB), { displayName: 'Bob', joinedAt: Timestamp.now() });
    await setDoc(doc(db, 'couples', COUPLE, 'trips', TRIP), {
      name: 'Summer in Lisbon', destination: 'Lisbon', startDate: '2027-07-01', endDate: '2027-07-08',
      notes: '', createdBy: ALICE, createdAt: Timestamp.now(), updatedAt: Timestamp.now(),
    });
  });
});

const dbFor = (uid) => env.authenticatedContext(uid).firestore();
const itemRef = (db, id) => doc(db, 'couples', COUPLE, 'itineraryItems', id);
const itemsCol = (db) => collection(db, 'couples', COUPLE, 'itineraryItems');

/** A valid itinerary item exactly as the app writes it. */
function item(uid, overrides = {}) {
  return {
    tripId: TRIP,
    date: '2027-07-02',
    time: '19:30',
    title: 'Dinner at the harbour',
    place: 'Cais do Sodre',
    notes: '',
    createdBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

/** Seeds an item bypassing the rules, to test reads/updates in isolation. */
async function seed(id, uid, overrides = {}) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(itemRef(ctx.firestore(), id), item(uid, {
      createdAt: Timestamp.now(), updatedAt: Timestamp.now(), ...overrides,
    }));
  });
}

describe('creating itinerary items', () => {
  it('lets either partner create a timed and an all-day item', async () => {
    await assertSucceeds(setDoc(itemRef(dbFor(ALICE), 'i1'), item(ALICE)));
    await assertSucceeds(setDoc(itemRef(dbFor(BOB), 'i2'), item(BOB, { time: null })));
  });

  it('rejects non-members and unauthenticated users', async () => {
    await assertFails(setDoc(itemRef(dbFor(CAROL), 'x'), item(CAROL)));
    await assertFails(setDoc(itemRef(env.unauthenticatedContext().firestore(), 'x'), item(ALICE)));
  });

  it('requires the trip to exist', async () => {
    await assertFails(setDoc(itemRef(dbFor(ALICE), 'x'), item(ALICE, { tripId: 'no-such-trip' })));
  });

  it('rejects forged authorship and client-chosen timestamps', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(itemRef(db, 'a'), item(ALICE, { createdBy: BOB })));
    await assertFails(setDoc(itemRef(db, 'b'), item(ALICE, { createdAt: Timestamp.now() })));
    await assertFails(setDoc(itemRef(db, 'c'), item(ALICE, { updatedAt: Timestamp.fromMillis(0) })));
  });

  it('validates field types and limits', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { title: '' },
      { title: 'x'.repeat(121) },
      { title: 42 },
      { place: 'x'.repeat(121) },
      { place: null },
      { notes: 'x'.repeat(1001) },
      { tripId: '' },
      { tripId: 7 },
      { date: '2027-7-2' },
      { date: '02/07/2027' },
      { date: '2027-07-02T10:00:00Z' },
      { date: '2027-13-02' },
      { date: '2027-07-32' },
      { date: Timestamp.now() },
      { date: null },
      { time: '7:30' },
      { time: '19:30:00' },
      { time: '24:00' },
      { time: '19:60' },
      { time: '7pm' },
      { time: 1930 },
      { time: Timestamp.now() },
      { extraField: true },
    ];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(itemRef(db, `bad${i}`), item(ALICE, overrides)));
    }
  });

  it('accepts the documented boundary values', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(itemRef(db, 'ok1'), item(ALICE, {
      title: 'x'.repeat(120), place: 'y'.repeat(120), notes: 'z'.repeat(1000), time: '00:00',
    })));
    await assertSucceeds(setDoc(itemRef(db, 'ok2'), item(ALICE, { time: '23:59', place: '', notes: '' })));
  });

  it('rejects a document missing a required field', async () => {
    const { time, ...withoutTime } = item(ALICE);
    await assertFails(setDoc(itemRef(dbFor(ALICE), 'x'), withoutTime));
  });
});

describe('reading itinerary items', () => {
  beforeEach(async () => {
    await seed('i1', ALICE);
  });

  it('lets both partners read an item and list all items', async () => {
    await assertSucceeds(getDoc(itemRef(dbFor(ALICE), 'i1')));
    await assertSucceeds(getDoc(itemRef(dbFor(BOB), 'i1')));
    const all = await assertSucceeds(getDocs(itemsCol(dbFor(BOB))));
    if (all.size !== 1) throw new Error(`expected 1 item, got ${all.size}`);
  });

  it('denies outsiders and signed-out users everything', async () => {
    await assertFails(getDoc(itemRef(dbFor(CAROL), 'i1')));
    await assertFails(getDocs(itemsCol(dbFor(CAROL))));
    await assertFails(getDoc(itemRef(env.unauthenticatedContext().firestore(), 'i1')));
    await assertFails(getDocs(itemsCol(env.unauthenticatedContext().firestore())));
  });
});

describe('updating itinerary items', () => {
  beforeEach(async () => {
    await seed('i1', ALICE);
  });

  it('lets either partner edit any field the app edits, and clear the time', async () => {
    await assertSucceeds(updateDoc(itemRef(dbFor(BOB), 'i1'), {
      title: 'Late dinner', place: 'Alfama', notes: 'book ahead', date: '2027-07-03', updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(itemRef(dbFor(ALICE), 'i1'), { time: null, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(itemRef(dbFor(ALICE), 'i1'), { time: '08:15', updatedAt: serverTimestamp() }));
  });

  it('keeps identity fields immutable, including which trip the item belongs to', async () => {
    const db = dbFor(ALICE);
    for (const change of [
      { tripId: 'another-trip' },
      { createdBy: BOB },
      { createdAt: serverTimestamp() },
    ]) {
      await assertFails(updateDoc(itemRef(db, 'i1'), { ...change, updatedAt: serverTimestamp() }));
    }
  });

  it('requires updatedAt to be the server time', async () => {
    const db = dbFor(ALICE);
    await assertFails(updateDoc(itemRef(db, 'i1'), { title: 'x' }));
    await assertFails(updateDoc(itemRef(db, 'i1'), { title: 'x', updatedAt: Timestamp.fromMillis(0) }));
  });

  it('validates edited values and blocks non-members', async () => {
    await assertFails(updateDoc(itemRef(dbFor(ALICE), 'i1'), { title: '', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(itemRef(dbFor(ALICE), 'i1'), { time: '25:00', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(itemRef(dbFor(ALICE), 'i1'), { date: 'tomorrow', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(itemRef(dbFor(ALICE), 'i1'), { extra: 1, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(itemRef(dbFor(CAROL), 'i1'), { title: 'x', updatedAt: serverTimestamp() }));
  });

  it('fails (rather than re-creating) when editing an item that was already deleted', async () => {
    await removeAsAdmin(env, itemRef(dbFor(ALICE), 'i1'));
    await assertFails(updateDoc(itemRef(dbFor(BOB), 'i1'), { title: 'late edit', updatedAt: serverTimestamp() }));
  });
});

describe('deleting itinerary items', () => {
  beforeEach(async () => {
    await seed('i1', ALICE);
  });

  it('deletes an item only after the other partner asked for it', async () => {
    await assertFails(deleteDoc(itemRef(dbFor(BOB), 'i1')));
    await askToDelete(env, COUPLE, 'itineraryItems', 'i1', ALICE);
    await assertFails(deleteDoc(itemRef(dbFor(ALICE), 'i1')));
    await assertSucceeds(deleteDoc(itemRef(dbFor(BOB), 'i1')));
  });

  it('denies non-members and signed-out users', async () => {
    await assertFails(deleteDoc(itemRef(dbFor(CAROL), 'i1')));
    await assertFails(deleteDoc(itemRef(env.unauthenticatedContext().firestore(), 'i1')));
  });

  it('lets the approving partner clean up items while the request to delete their trip exists', async () => {
    await assertFails(deleteDoc(itemRef(dbFor(BOB), 'i1')));
    await askToDelete(env, COUPLE, 'trips', TRIP, ALICE);
    await assertFails(deleteDoc(itemRef(dbFor(ALICE), 'i1')));
    await assertSucceeds(deleteDoc(itemRef(dbFor(BOB), 'i1')));
  });
});

describe('end time and position', () => {
  it('accepts an end time later than the start, a null end time, and a position', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(itemRef(db, 'a'), item(ALICE, { endTime: '21:00', position: 3 })));
    await assertSucceeds(setDoc(itemRef(db, 'b'), item(ALICE, { endTime: null, position: 0 })));
    await assertSucceeds(setDoc(itemRef(db, 'c'), item(ALICE, { time: '00:00', endTime: '23:59', position: 100000 })));
    await assertSucceeds(setDoc(itemRef(db, 'd'), item(ALICE, { time: null, endTime: null, position: 1 })));
  });

  it('rejects an end time that is not later than the start, or has no start', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(itemRef(db, 'a'), item(ALICE, { endTime: '19:30' })));
    await assertFails(setDoc(itemRef(db, 'b'), item(ALICE, { endTime: '18:00' })));
    await assertFails(setDoc(itemRef(db, 'c'), item(ALICE, { time: null, endTime: '20:00' })));
  });

  it('rejects a badly formed end time or position', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { endTime: '9:00' },
      { endTime: '21:00:00' },
      { endTime: '24:00' },
      { endTime: 2100 },
      { endTime: Timestamp.now() },
      { position: -1 },
      { position: 1.5 },
      { position: 100001 },
      { position: 'first' },
      { position: null },
    ];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(itemRef(db, `bad${i}`), item(ALICE, { endTime: null, position: 0, ...overrides })));
    }
  });

  it('lets either partner move an item (change position) and set or clear its end time', async () => {
    await seed('i1', ALICE, { endTime: null, position: 0 });
    await assertSucceeds(updateDoc(itemRef(dbFor(BOB), 'i1'), { position: 2, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(itemRef(dbFor(BOB), 'i1'), { endTime: '20:45', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(itemRef(dbFor(ALICE), 'i1'), { endTime: null, updatedAt: serverTimestamp() }));
  });

  it('rejects clearing the start time while an end time is still set', async () => {
    await seed('i1', ALICE, { endTime: '21:00', position: 0 });
    await assertFails(updateDoc(itemRef(dbFor(ALICE), 'i1'), { time: null, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(itemRef(dbFor(ALICE), 'i1'), { time: null, endTime: null, updatedAt: serverTimestamp() }));
  });

  it('lets a partner edit an item saved before end times and positions existed', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(itemRef(ctx.firestore(), 'old'), {
        tripId: TRIP, date: '2027-07-02', time: '19:30', title: 'Dinner', place: '', notes: '',
        createdBy: ALICE, createdAt: Timestamp.now(), updatedAt: Timestamp.now(),
      });
    });
    await assertSucceeds(updateDoc(itemRef(dbFor(BOB), 'old'), { title: 'Late dinner', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(itemRef(dbFor(BOB), 'old'), { endTime: '21:00', position: 1, updatedAt: serverTimestamp() }));
  });
});
