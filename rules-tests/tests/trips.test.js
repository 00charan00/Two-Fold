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
  // Alice and Bob are paired; Carol is a member of nothing.
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'couples', COUPLE), {
      createdBy: ALICE, memberIds: [ALICE, BOB], memberCount: 2, createdAt: Timestamp.now(),
    });
    await setDoc(doc(db, 'couples', COUPLE, 'members', ALICE), { displayName: 'Alice', joinedAt: Timestamp.now() });
    await setDoc(doc(db, 'couples', COUPLE, 'members', BOB), { displayName: 'Bob', joinedAt: Timestamp.now() });
  });
});

const dbFor = (uid) => env.authenticatedContext(uid).firestore();
const tripRef = (db, id) => doc(db, 'couples', COUPLE, 'trips', id);
const tripsCol = (db) => collection(db, 'couples', COUPLE, 'trips');

/** A valid trip exactly as the app writes it. */
function trip(uid, overrides = {}) {
  return {
    name: 'Summer in Lisbon',
    destination: 'Lisbon',
    startDate: '2027-07-01',
    endDate: '2027-07-08',
    notes: '',
    createdBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

/** Seeds a trip bypassing the rules, to test reads/updates in isolation. */
async function seed(id, uid, overrides = {}) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(tripRef(ctx.firestore(), id), trip(uid, {
      createdAt: Timestamp.now(), updatedAt: Timestamp.now(), ...overrides,
    }));
  });
}

describe('creating trips', () => {
  it('lets either partner create a trip', async () => {
    await assertSucceeds(setDoc(tripRef(dbFor(ALICE), 't1'), trip(ALICE)));
    await assertSucceeds(setDoc(tripRef(dbFor(BOB), 't2'), trip(BOB)));
  });

  it('rejects non-members and unauthenticated users', async () => {
    await assertFails(setDoc(tripRef(dbFor(CAROL), 'x'), trip(CAROL)));
    await assertFails(setDoc(tripRef(env.unauthenticatedContext().firestore(), 'x'), trip(ALICE)));
  });

  it('rejects forged ownership: createdBy must be the caller', async () => {
    await assertFails(setDoc(tripRef(dbFor(ALICE), 'x'), trip(ALICE, { createdBy: BOB })));
  });

  it('rejects client-chosen timestamps for createdAt/updatedAt', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(tripRef(db, 'x'), trip(ALICE, { createdAt: Timestamp.now() })));
    await assertFails(setDoc(tripRef(db, 'y'), trip(ALICE, { updatedAt: Timestamp.fromMillis(0) })));
  });

  it('validates field types and limits', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { name: '' },
      { name: 'x'.repeat(81) },
      { name: 42 },
      { destination: '' },
      { destination: 'x'.repeat(81) },
      { destination: null },
      { notes: 'x'.repeat(2001) },
      { notes: 5 },
      { startDate: '2027-7-1' },
      { startDate: '01/07/2027' },
      { startDate: '2027-07-01T10:00:00Z' },
      { startDate: '2027-13-01' },
      { startDate: '2027-00-10' },
      { startDate: '2027-07-32' },
      { startDate: Timestamp.now() },
      { startDate: 20270701 },
      { startDate: null },
      { endDate: '2027-07-8' },
      { endDate: null },
      { extraField: true },
    ];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(tripRef(db, `bad${i}`), trip(ALICE, overrides)));
    }
  });

  it('rejects an end date before the start date, but accepts the same day', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(tripRef(db, 'x'), trip(ALICE, { startDate: '2027-07-08', endDate: '2027-07-01' })));
    await assertFails(setDoc(tripRef(db, 'y'), trip(ALICE, { startDate: '2028-01-01', endDate: '2027-12-31' })));
    await assertSucceeds(setDoc(tripRef(db, 'z'), trip(ALICE, { startDate: '2027-07-08', endDate: '2027-07-08' })));
  });

  it('accepts the documented boundary values and a trip across a year end', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(tripRef(db, 'ok1'), trip(ALICE, {
      name: 'x'.repeat(80), destination: 'y'.repeat(80), notes: 'z'.repeat(2000),
    })));
    await assertSucceeds(setDoc(tripRef(db, 'ok2'), trip(ALICE, { startDate: '2027-12-30', endDate: '2028-01-02' })));
  });

  it('rejects a document missing a required field', async () => {
    const { destination, ...withoutDestination } = trip(ALICE);
    await assertFails(setDoc(tripRef(dbFor(ALICE), 'x'), withoutDestination));
  });
});

describe('reading trips', () => {
  beforeEach(async () => {
    await seed('t1', ALICE);
  });

  it('lets both partners read a trip and list all trips', async () => {
    await assertSucceeds(getDoc(tripRef(dbFor(ALICE), 't1')));
    await assertSucceeds(getDoc(tripRef(dbFor(BOB), 't1')));
    const all = await assertSucceeds(getDocs(tripsCol(dbFor(BOB))));
    if (all.size !== 1) throw new Error(`expected 1 trip, got ${all.size}`);
  });

  it('denies outsiders and signed-out users everything', async () => {
    await assertFails(getDoc(tripRef(dbFor(CAROL), 't1')));
    await assertFails(getDocs(tripsCol(dbFor(CAROL))));
    await assertFails(getDoc(tripRef(env.unauthenticatedContext().firestore(), 't1')));
    await assertFails(getDocs(tripsCol(env.unauthenticatedContext().firestore())));
  });
});

describe('updating trips', () => {
  beforeEach(async () => {
    await seed('t1', ALICE);
  });

  it('lets either partner edit any field the app edits', async () => {
    await assertSucceeds(updateDoc(tripRef(dbFor(BOB), 't1'), {
      name: 'Lisbon', destination: 'Porto', notes: 'book the tram', updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(tripRef(dbFor(ALICE), 't1'), {
      startDate: '2027-07-02', endDate: '2027-07-10', updatedAt: serverTimestamp(),
    }));
  });

  it('rejects an edit that makes the end date earlier than the start date', async () => {
    const db = dbFor(ALICE);
    await assertFails(updateDoc(tripRef(db, 't1'), { endDate: '2027-06-30', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(tripRef(db, 't1'), { startDate: '2027-07-09', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(tripRef(db, 't1'), {
      startDate: '2027-07-20', endDate: '2027-07-25', updatedAt: serverTimestamp(),
    }));
  });

  it('keeps identity fields immutable', async () => {
    const db = dbFor(ALICE);
    for (const change of [{ createdBy: BOB }, { createdAt: serverTimestamp() }]) {
      await assertFails(updateDoc(tripRef(db, 't1'), { ...change, updatedAt: serverTimestamp() }));
    }
  });

  it('requires updatedAt to be the server time', async () => {
    const db = dbFor(ALICE);
    await assertFails(updateDoc(tripRef(db, 't1'), { name: 'x' }));
    await assertFails(updateDoc(tripRef(db, 't1'), { name: 'x', updatedAt: Timestamp.fromMillis(0) }));
  });

  it('validates edited values and blocks non-members', async () => {
    await assertFails(updateDoc(tripRef(dbFor(ALICE), 't1'), { name: '', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(tripRef(dbFor(ALICE), 't1'), { startDate: '1 July', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(tripRef(dbFor(ALICE), 't1'), { extra: 1, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(tripRef(dbFor(CAROL), 't1'), { name: 'x', updatedAt: serverTimestamp() }));
  });

  it('fails (rather than re-creating) when editing a trip that was already deleted', async () => {
    await removeAsAdmin(env, tripRef(dbFor(ALICE), 't1'));
    await assertFails(updateDoc(tripRef(dbFor(BOB), 't1'), { name: 'late edit', updatedAt: serverTimestamp() }));
  });
});

describe('deleting trips', () => {
  beforeEach(async () => {
    await seed('t1', ALICE);
  });

  it('deletes a trip only after the other partner asked for it', async () => {
    await assertFails(deleteDoc(tripRef(dbFor(BOB), 't1')));
    await askToDelete(env, COUPLE, 'trips', 't1', ALICE);
    await assertFails(deleteDoc(tripRef(dbFor(ALICE), 't1')));
    await assertSucceeds(deleteDoc(tripRef(dbFor(BOB), 't1')));
  });

  it('denies non-members and signed-out users', async () => {
    await assertFails(deleteDoc(tripRef(dbFor(CAROL), 't1')));
    await assertFails(deleteDoc(tripRef(env.unauthenticatedContext().firestore(), 't1')));
  });
});

describe('trip status', () => {
  it('accepts each of the five statuses', async () => {
    const db = dbFor(ALICE);
    for (const status of ['planning', 'upcoming', 'ongoing', 'completed', 'cancelled']) {
      await assertSucceeds(setDoc(tripRef(db, `s-${status}`), trip(ALICE, { status })));
    }
  });

  it('rejects an unknown or malformed status', async () => {
    const db = dbFor(ALICE);
    const bad = [{ status: 'done' }, { status: 'Planning' }, { status: '' }, { status: null }, { status: 2 }];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(tripRef(db, `bad${i}`), trip(ALICE, overrides)));
    }
  });

  it('lets either partner change the status', async () => {
    await seed('t1', ALICE, { status: 'planning' });
    await assertSucceeds(updateDoc(tripRef(dbFor(BOB), 't1'), { status: 'cancelled', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(tripRef(dbFor(ALICE), 't1'), { status: 'upcoming', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(tripRef(dbFor(ALICE), 't1'), { status: 'maybe', updatedAt: serverTimestamp() }));
  });

  it('lets a partner edit a trip saved before statuses existed, and give it one', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(tripRef(ctx.firestore(), 'old'), {
        name: 'Old trip', destination: 'Rome', startDate: '2027-07-01', endDate: '2027-07-08', notes: '',
        createdBy: ALICE, createdAt: Timestamp.now(), updatedAt: Timestamp.now(),
      });
    });
    await assertSucceeds(updateDoc(tripRef(dbFor(BOB), 'old'), { name: 'Rome', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(tripRef(dbFor(BOB), 'old'), { status: 'planning', updatedAt: serverTimestamp() }));
  });
});
