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
const placeRef = (db, id) => doc(db, 'couples', COUPLE, 'places', id);
const placesCol = (db) => collection(db, 'couples', COUPLE, 'places');

/** A valid place exactly as the app writes it (still "want to go"). */
function place(uid, overrides = {}) {
  return {
    name: 'Blue Door Cafe',
    category: 'cafe',
    area: 'Old Town',
    address: '12 Market Street',
    notes: '',
    status: 'want',
    visitedOn: null,
    rating: 0,
    favourite: false,
    createdBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

/** Seeds a place bypassing the rules, to test reads/updates in isolation. */
async function seed(id, uid, overrides = {}) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(placeRef(ctx.firestore(), id), place(uid, {
      createdAt: Timestamp.now(), updatedAt: Timestamp.now(), ...overrides,
    }));
  });
}

describe('creating places', () => {
  it('lets either partner create a place', async () => {
    await assertSucceeds(setDoc(placeRef(dbFor(ALICE), 'p1'), place(ALICE)));
    await assertSucceeds(setDoc(placeRef(dbFor(BOB), 'p2'), place(BOB)));
  });

  it('rejects non-members and unauthenticated users', async () => {
    await assertFails(setDoc(placeRef(dbFor(CAROL), 'x'), place(CAROL)));
    await assertFails(setDoc(placeRef(env.unauthenticatedContext().firestore(), 'x'), place(ALICE)));
  });

  it('rejects forged ownership: createdBy must be the caller', async () => {
    await assertFails(setDoc(placeRef(dbFor(ALICE), 'x'), place(ALICE, { createdBy: BOB })));
  });

  it('rejects client-chosen timestamps for createdAt/updatedAt', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(placeRef(db, 'x'), place(ALICE, { createdAt: Timestamp.now() })));
    await assertFails(setDoc(placeRef(db, 'y'), place(ALICE, { updatedAt: Timestamp.fromMillis(0) })));
  });

  it('validates field types and limits', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { name: '' },
      { name: 'x'.repeat(81) },
      { name: 42 },
      { category: 'spaceport' },
      { category: null },
      { category: 7 },
      { area: 'x'.repeat(81) },
      { area: null },
      { address: 'x'.repeat(201) },
      { address: 5 },
      { notes: 'x'.repeat(2001) },
      { notes: 5 },
      { status: 'maybe' },
      { status: null },
      { favourite: 'yes' },
      { favourite: null },
      { rating: 'high' },
      { rating: 2.5 },
      { rating: -1 },
      { rating: 6 },
      { visitedOn: '2027-7-1' },
      { visitedOn: '01/07/2027' },
      { visitedOn: '2027-13-01' },
      { visitedOn: Timestamp.now() },
      { visitedOn: 20270701 },
      { extraField: true },
    ];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(placeRef(db, `bad${i}`), place(ALICE, overrides)));
    }
  });

  it('accepts the documented boundary values and every category', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(placeRef(db, 'ok1'), place(ALICE, {
      name: 'x'.repeat(80), area: 'y'.repeat(80), address: 'a'.repeat(200), notes: 'z'.repeat(2000),
    })));
    const categories = ['restaurant', 'cafe', 'park', 'museum', 'shopping', 'nightlife', 'viewpoint', 'stay', 'event', 'other'];
    for (const category of categories) {
      await assertSucceeds(setDoc(placeRef(db, `c-${category}`), place(ALICE, { category })));
    }
  });

  it('accepts a visited place with a date and a rating, and a visited place with neither', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(placeRef(db, 'v1'), place(ALICE, { status: 'visited', visitedOn: '2027-05-04', rating: 5 })));
    await assertSucceeds(setDoc(placeRef(db, 'v2'), place(ALICE, { status: 'visited' })));
  });

  it('rejects a place still to visit that carries a visit date or a rating', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(placeRef(db, 'x'), place(ALICE, { status: 'want', visitedOn: '2027-05-04' })));
    await assertFails(setDoc(placeRef(db, 'y'), place(ALICE, { status: 'want', rating: 3 })));
  });

  it('rejects a document missing a required field', async () => {
    const { favourite, ...without } = place(ALICE);
    await assertFails(setDoc(placeRef(dbFor(ALICE), 'x'), without));
    const { visitedOn, ...withoutDate } = place(ALICE);
    await assertFails(setDoc(placeRef(dbFor(ALICE), 'y'), withoutDate));
  });
});

describe('reading places', () => {
  beforeEach(async () => {
    await seed('p1', ALICE);
  });

  it('lets both partners read a place and list all places', async () => {
    await assertSucceeds(getDoc(placeRef(dbFor(ALICE), 'p1')));
    await assertSucceeds(getDoc(placeRef(dbFor(BOB), 'p1')));
    const all = await assertSucceeds(getDocs(placesCol(dbFor(BOB))));
    if (all.size !== 1) throw new Error(`expected 1 place, got ${all.size}`);
  });

  it('denies outsiders and signed-out users everything', async () => {
    await assertFails(getDoc(placeRef(dbFor(CAROL), 'p1')));
    await assertFails(getDocs(placesCol(dbFor(CAROL))));
    await assertFails(getDoc(placeRef(env.unauthenticatedContext().firestore(), 'p1')));
    await assertFails(getDocs(placesCol(env.unauthenticatedContext().firestore())));
  });
});

describe('updating places', () => {
  beforeEach(async () => {
    await seed('p1', ALICE);
  });

  it('lets either partner edit any field the app edits', async () => {
    await assertSucceeds(updateDoc(placeRef(dbFor(BOB), 'p1'), {
      name: 'Green Door', category: 'restaurant', area: 'Harbour', address: '1 Pier Road',
      notes: 'book ahead', favourite: true, updatedAt: serverTimestamp(),
    }));
  });

  it('lets a place be marked visited, rated, and put back to want-to-go', async () => {
    const db = dbFor(BOB);
    await assertSucceeds(updateDoc(placeRef(db, 'p1'), {
      status: 'visited', visitedOn: '2027-05-04', updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(placeRef(db, 'p1'), { rating: 4, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(placeRef(db, 'p1'), {
      status: 'want', visitedOn: null, rating: 0, updatedAt: serverTimestamp(),
    }));
  });

  it('rejects rating or dating a place that is still want-to-go, or un-visiting it halfway', async () => {
    const db = dbFor(ALICE);
    await assertFails(updateDoc(placeRef(db, 'p1'), { rating: 3, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(placeRef(db, 'p1'), { visitedOn: '2027-05-04', updatedAt: serverTimestamp() }));
    await seed('p2', ALICE, { status: 'visited', visitedOn: '2027-05-04', rating: 4 });
    await assertFails(updateDoc(placeRef(db, 'p2'), { status: 'want', updatedAt: serverTimestamp() }));
  });

  it('keeps identity fields immutable', async () => {
    const db = dbFor(ALICE);
    for (const change of [{ createdBy: BOB }, { createdAt: serverTimestamp() }]) {
      await assertFails(updateDoc(placeRef(db, 'p1'), { ...change, updatedAt: serverTimestamp() }));
    }
  });

  it('requires updatedAt to be the server time', async () => {
    const db = dbFor(ALICE);
    await assertFails(updateDoc(placeRef(db, 'p1'), { name: 'x' }));
    await assertFails(updateDoc(placeRef(db, 'p1'), { name: 'x', updatedAt: Timestamp.fromMillis(0) }));
  });

  it('validates edited values and blocks non-members', async () => {
    await assertFails(updateDoc(placeRef(dbFor(ALICE), 'p1'), { name: '', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(placeRef(dbFor(ALICE), 'p1'), { category: 'nope', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(placeRef(dbFor(ALICE), 'p1'), { extra: 1, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(placeRef(dbFor(CAROL), 'p1'), { name: 'x', updatedAt: serverTimestamp() }));
  });

  it('fails (rather than re-creating) when editing a place that was already deleted', async () => {
    await deleteDoc(placeRef(dbFor(ALICE), 'p1'));
    await assertFails(updateDoc(placeRef(dbFor(BOB), 'p1'), { name: 'late edit', updatedAt: serverTimestamp() }));
  });
});

describe('deleting places', () => {
  beforeEach(async () => {
    await seed('p1', ALICE);
  });

  it('lets either partner delete a place', async () => {
    await assertSucceeds(deleteDoc(placeRef(dbFor(BOB), 'p1')));
  });

  it('denies non-members and signed-out users', async () => {
    await assertFails(deleteDoc(placeRef(dbFor(CAROL), 'p1')));
    await assertFails(deleteDoc(placeRef(env.unauthenticatedContext().firestore(), 'p1')));
  });
});
