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
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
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
const placeRef = (db, id) => doc(db, 'couples', COUPLE, 'places', id);
const placesCol = (db) => collection(db, 'couples', COUPLE, 'places');
const sharedQuery = (db) => query(placesCol(db), where('scope', '==', 'shared'));
const personalQuery = (db, uid) =>
  query(placesCol(db), where('scope', '==', 'personal'), where('ownerUid', '==', uid));

/** A valid shared place exactly as the app writes it (still "want to go"). */
function place(uid, overrides = {}) {
  return {
    scope: 'shared',
    ownerUid: uid,
    name: 'Blue Door Cafe',
    category: 'cafe',
    area: 'Old Town',
    address: '12 Market Street',
    notes: '',
    status: 'want',
    plannedOn: null,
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
  it('lets either partner create a shared place', async () => {
    await assertSucceeds(setDoc(placeRef(dbFor(ALICE), 'p1'), place(ALICE)));
    await assertSucceeds(setDoc(placeRef(dbFor(BOB), 'p2'), place(BOB)));
  });

  it('lets a partner create a personal place that they own', async () => {
    await assertSucceeds(setDoc(placeRef(dbFor(ALICE), 'p1'), place(ALICE, { scope: 'personal' })));
  });

  it('rejects non-members and unauthenticated users', async () => {
    await assertFails(setDoc(placeRef(dbFor(CAROL), 'x'), place(CAROL)));
    await assertFails(setDoc(placeRef(env.unauthenticatedContext().firestore(), 'x'), place(ALICE)));
  });

  it('rejects forged ownership: createdBy and ownerUid must be the caller', async () => {
    await assertFails(setDoc(placeRef(dbFor(ALICE), 'x'), place(ALICE, { createdBy: BOB })));
    await assertFails(setDoc(placeRef(dbFor(ALICE), 'y'), place(ALICE, { ownerUid: BOB })));
    await assertFails(setDoc(placeRef(dbFor(ALICE), 'z'), place(ALICE, { scope: 'personal', ownerUid: BOB })));
  });

  it('rejects client-chosen timestamps for createdAt/updatedAt', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(placeRef(db, 'x'), place(ALICE, { createdAt: Timestamp.now() })));
    await assertFails(setDoc(placeRef(db, 'y'), place(ALICE, { updatedAt: Timestamp.fromMillis(0) })));
  });

  it('validates field types and limits', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { scope: 'friends' },
      { scope: null },
      { ownerUid: 5 },
      { name: '' },
      { name: 'x'.repeat(81) },
      { name: 42 },
      { category: 'spaceport' },
      { category: 'museum' }, // an old category that no longer exists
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
      { plannedOn: '2027-7-1' },
      { plannedOn: '01/07/2027' },
      { plannedOn: '2027-13-01' },
      { plannedOn: Timestamp.now() },
      { plannedOn: 20270701 },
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
    const categories = ['restaurant', 'cafe', 'attraction', 'park', 'beach', 'shopping', 'adventure', 'entertainment', 'other'];
    for (const category of categories) {
      await assertSucceeds(setDoc(placeRef(db, `c-${category}`), place(ALICE, { category })));
    }
  });

  it('accepts a custom category only as other|text of 1 to 30 characters', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(placeRef(db, 'cust1'), place(ALICE, { category: 'other|Rooftop bars' })));
    await assertSucceeds(setDoc(placeRef(db, 'cust2'), place(ALICE, { category: `other|${'x'.repeat(30)}` })));
    for (const [i, category] of ['other|', `other|${'x'.repeat(31)}`, 'cafe|Tea', 'spaceport|x', '|x'].entries()) {
      await assertFails(setDoc(placeRef(db, `badcust${i}`), place(ALICE, { category })));
    }
  });

  it('accepts a planned date on a place still to visit', async () => {
    await assertSucceeds(setDoc(placeRef(dbFor(ALICE), 'p1'), place(ALICE, { plannedOn: '2027-08-15' })));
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

  it('rejects a visited place that still carries a planned date', async () => {
    await assertFails(setDoc(placeRef(dbFor(ALICE), 'x'), place(ALICE, { status: 'visited', plannedOn: '2027-08-15' })));
  });

  it('rejects a document missing a required field', async () => {
    const { favourite, ...without } = place(ALICE);
    await assertFails(setDoc(placeRef(dbFor(ALICE), 'x'), without));
    const { visitedOn, ...withoutDate } = place(ALICE);
    await assertFails(setDoc(placeRef(dbFor(ALICE), 'y'), withoutDate));
    const { plannedOn, ...withoutPlanned } = place(ALICE);
    await assertFails(setDoc(placeRef(dbFor(ALICE), 'z'), withoutPlanned));
    const { scope, ...withoutScope } = place(ALICE);
    await assertFails(setDoc(placeRef(dbFor(ALICE), 'w'), withoutScope));
  });
});

describe('reading places', () => {
  beforeEach(async () => {
    await seed('shared1', ALICE);
    await seed('mine', ALICE, { scope: 'personal' });
  });

  it('lets both partners read a shared place and list the shared places', async () => {
    await assertSucceeds(getDoc(placeRef(dbFor(ALICE), 'shared1')));
    await assertSucceeds(getDoc(placeRef(dbFor(BOB), 'shared1')));
    const all = await assertSucceeds(getDocs(sharedQuery(dbFor(BOB))));
    if (all.size !== 1) throw new Error(`expected 1 shared place, got ${all.size}`);
  });

  it('lets the partner read and list a personal place too', async () => {
    await assertSucceeds(getDoc(placeRef(dbFor(ALICE), 'mine')));
    await assertSucceeds(getDoc(placeRef(dbFor(BOB), 'mine')));
    const mine = await assertSucceeds(getDocs(personalQuery(dbFor(BOB), ALICE)));
    if (mine.size !== 1) throw new Error(`expected 1 personal place, got ${mine.size}`);
  });

  it('lets a member list the whole collection with no filter', async () => {
    const all = await assertSucceeds(getDocs(placesCol(dbFor(BOB))));
    if (all.size !== 2) throw new Error(`expected 2 places, got ${all.size}`);
    await assertFails(getDocs(placesCol(dbFor(CAROL))));
  });

  it('denies outsiders and signed-out users everything', async () => {
    await assertFails(getDoc(placeRef(dbFor(CAROL), 'shared1')));
    await assertFails(getDocs(sharedQuery(dbFor(CAROL))));
    await assertFails(getDoc(placeRef(env.unauthenticatedContext().firestore(), 'shared1')));
    await assertFails(getDocs(sharedQuery(env.unauthenticatedContext().firestore())));
  });
});

describe('updating places', () => {
  beforeEach(async () => {
    await seed('p1', ALICE);
  });

  it('lets either partner edit any field the app edits on a shared place', async () => {
    await assertSucceeds(updateDoc(placeRef(dbFor(BOB), 'p1'), {
      name: 'Green Door', category: 'restaurant', area: 'Harbour', address: '1 Pier Road',
      notes: 'book ahead', favourite: true, plannedOn: '2027-08-15', updatedAt: serverTimestamp(),
    }));
  });

  it('lets a place be marked visited, rated, and put back to want-to-go', async () => {
    const db = dbFor(BOB);
    await assertSucceeds(updateDoc(placeRef(db, 'p1'), { plannedOn: '2027-05-01', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(placeRef(db, 'p1'), {
      status: 'visited', plannedOn: null, visitedOn: '2027-05-04', updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(placeRef(db, 'p1'), { rating: 4, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(placeRef(db, 'p1'), {
      status: 'want', plannedOn: '2027-05-01', visitedOn: null, rating: 0, updatedAt: serverTimestamp(),
    }));
  });

  it('rejects rating or dating a place that is still want-to-go, or un-visiting it halfway', async () => {
    const db = dbFor(ALICE);
    await assertFails(updateDoc(placeRef(db, 'p1'), { rating: 3, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(placeRef(db, 'p1'), { visitedOn: '2027-05-04', updatedAt: serverTimestamp() }));
    await seed('p2', ALICE, { status: 'visited', visitedOn: '2027-05-04', rating: 4 });
    await assertFails(updateDoc(placeRef(db, 'p2'), { status: 'want', updatedAt: serverTimestamp() }));
  });

  it('rejects marking a place visited while it keeps its planned date', async () => {
    await seed('p3', ALICE, { plannedOn: '2027-05-01' });
    await assertFails(updateDoc(placeRef(dbFor(ALICE), 'p3'), {
      status: 'visited', visitedOn: '2027-05-04', updatedAt: serverTimestamp(),
    }));
  });

  it('keeps identity fields immutable, including scope and owner', async () => {
    const db = dbFor(ALICE);
    for (const change of [{ createdBy: BOB }, { createdAt: serverTimestamp() }, { scope: 'personal' }, { ownerUid: BOB }]) {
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
    await assertFails(updateDoc(placeRef(dbFor(ALICE), 'p1'), { plannedOn: 'soon', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(placeRef(dbFor(ALICE), 'p1'), { extra: 1, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(placeRef(dbFor(CAROL), 'p1'), { name: 'x', updatedAt: serverTimestamp() }));
  });

  it('lets only the owner edit a personal place', async () => {
    await seed('mine', ALICE, { scope: 'personal' });
    await assertSucceeds(updateDoc(placeRef(dbFor(ALICE), 'mine'), { favourite: true, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(placeRef(dbFor(BOB), 'mine'), { favourite: true, updatedAt: serverTimestamp() }));
  });

  it('fails (rather than re-creating) when editing a place that was already deleted', async () => {
    await removeAsAdmin(env, placeRef(dbFor(ALICE), 'p1'));
    await assertFails(updateDoc(placeRef(dbFor(BOB), 'p1'), { name: 'late edit', updatedAt: serverTimestamp() }));
  });
});

describe('map links', () => {
  it('accepts an https link, an empty link, and a link at the 500 character limit', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(placeRef(db, 'a'), place(ALICE, { mapLink: 'https://maps.app.goo.gl/AbC123xyz' })));
    await assertSucceeds(setDoc(placeRef(db, 'b'), place(ALICE, { mapLink: '' })));
    const exactly500 = 'https://www.google.com/maps/place/' + 'x'.repeat(500 - 'https://www.google.com/maps/place/'.length);
    if (exactly500.length !== 500) throw new Error('test link must be 500 characters');
    await assertSucceeds(setDoc(placeRef(db, 'c'), place(ALICE, { mapLink: exactly500 })));
    await assertFails(setDoc(placeRef(db, 'd'), place(ALICE, { mapLink: exactly500 + 'x' })));
  });

  it('rejects any other kind of link, text with spaces, or a value that is too long or not text', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { mapLink: 'http://maps.example.com/a' },
      { mapLink: 'javascript:alert(1)' },
      { mapLink: 'intent://scan/#Intent;scheme=zxing;end' },
      { mapLink: 'geo:0,0?q=cafe' },
      { mapLink: 'file:///sdcard/x' },
      { mapLink: 'maps.app.goo.gl/AbC' },
      { mapLink: 'https://' },
      { mapLink: 'https://maps.app.goo.gl/a b' },
      { mapLink: ' https://maps.app.goo.gl/a' },
      { mapLink: 'https://www.google.com/maps/' + 'x'.repeat(500) },
      { mapLink: 5 },
      { mapLink: null },
    ];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(placeRef(db, `bad${i}`), place(ALICE, overrides)));
    }
  });

  it('lets either partner add, change and clear the link on a shared place', async () => {
    await seed('p1', ALICE);
    await assertSucceeds(updateDoc(placeRef(dbFor(BOB), 'p1'), { mapLink: 'https://maps.app.goo.gl/one', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(placeRef(dbFor(ALICE), 'p1'), { mapLink: 'https://maps.app.goo.gl/two', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(placeRef(dbFor(ALICE), 'p1'), { mapLink: '', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(placeRef(dbFor(ALICE), 'p1'), { mapLink: 'javascript:alert(1)', updatedAt: serverTimestamp() }));
  });

  it('lets a partner edit a place saved before map links existed, and give it one', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      const { mapLink, ...legacy } = place(ALICE, { createdAt: Timestamp.now(), updatedAt: Timestamp.now() });
      await setDoc(placeRef(ctx.firestore(), 'old'), legacy);
    });
    await assertSucceeds(updateDoc(placeRef(dbFor(BOB), 'old'), { favourite: true, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(placeRef(dbFor(BOB), 'old'), { mapLink: 'https://maps.app.goo.gl/x', updatedAt: serverTimestamp() }));
  });
});

describe('deleting places', () => {
  beforeEach(async () => {
    await seed('p1', ALICE);
    await seed('mine', ALICE, { scope: 'personal' });
  });

  it('deletes a shared place only after the other partner asked for it', async () => {
    await assertFails(deleteDoc(placeRef(dbFor(BOB), 'p1')));
    await askToDelete(env, COUPLE, 'places', 'p1', ALICE);
    await assertFails(deleteDoc(placeRef(dbFor(ALICE), 'p1')));
    await assertSucceeds(deleteDoc(placeRef(dbFor(BOB), 'p1')));
  });

  it('lets only the owner delete a personal place', async () => {
    await assertFails(deleteDoc(placeRef(dbFor(BOB), 'mine')));
    await assertSucceeds(deleteDoc(placeRef(dbFor(ALICE), 'mine')));
  });

  it('denies non-members and signed-out users', async () => {
    await assertFails(deleteDoc(placeRef(dbFor(CAROL), 'p1')));
    await assertFails(deleteDoc(placeRef(env.unauthenticatedContext().firestore(), 'p1')));
  });
});
