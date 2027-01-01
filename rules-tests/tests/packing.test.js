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
  writeBatch,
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
      name: 'Lisbon', destination: 'Lisbon', startDate: '2027-07-01', endDate: '2027-07-08',
      notes: '', createdBy: ALICE, createdAt: Timestamp.now(), updatedAt: Timestamp.now(),
    });
  });
});

const dbFor = (uid) => env.authenticatedContext(uid).firestore();
const itemRef = (db, id) => doc(db, 'couples', COUPLE, 'packingItems', id);
const itemsCol = (db) => collection(db, 'couples', COUPLE, 'packingItems');
const tplRef = (db, id) => doc(db, 'couples', COUPLE, 'packingTemplates', id);
const tplsCol = (db) => collection(db, 'couples', COUPLE, 'packingTemplates');

/** A valid packing item exactly as the app writes it. */
function item(uid, overrides = {}) {
  return {
    tripId: TRIP,
    name: 'Passport',
    packed: false,
    createdBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

/** A valid template exactly as the app writes it. */
function template(uid, overrides = {}) {
  return {
    name: 'Beach weekend',
    itemsText: 'Sunscreen\nSwimsuit\nTowel',
    createdBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

async function seedItem(id, uid, overrides = {}) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(itemRef(ctx.firestore(), id), item(uid, {
      createdAt: Timestamp.now(), updatedAt: Timestamp.now(), ...overrides,
    }));
  });
}

async function seedTemplate(id, uid, overrides = {}) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(tplRef(ctx.firestore(), id), template(uid, {
      createdAt: Timestamp.now(), updatedAt: Timestamp.now(), ...overrides,
    }));
  });
}

describe('creating packing items', () => {
  it('lets either partner create an item', async () => {
    await assertSucceeds(setDoc(itemRef(dbFor(ALICE), 'p1'), item(ALICE)));
    await assertSucceeds(setDoc(itemRef(dbFor(BOB), 'p2'), item(BOB, { name: 'Charger' })));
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
      { name: '' },
      { name: 'x'.repeat(81) },
      { name: 42 },
      { name: null },
      { packed: 'no' },
      { packed: null },
      { tripId: '' },
      { tripId: 7 },
      { extraField: true },
    ];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(itemRef(db, `bad${i}`), item(ALICE, overrides)));
    }
  });

  it('accepts the documented boundary values and an already-packed item', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(itemRef(db, 'ok1'), item(ALICE, { name: 'x'.repeat(80) })));
    await assertSucceeds(setDoc(itemRef(db, 'ok2'), item(ALICE, { name: 'a', packed: true })));
  });

  it('rejects a document missing a required field', async () => {
    const { packed, ...withoutPacked } = item(ALICE);
    await assertFails(setDoc(itemRef(dbFor(ALICE), 'x'), withoutPacked));
  });
});

describe('reading, updating and deleting packing items', () => {
  beforeEach(async () => {
    await seedItem('p1', ALICE);
  });

  it('lets both partners read an item and list all items', async () => {
    await assertSucceeds(getDoc(itemRef(dbFor(ALICE), 'p1')));
    await assertSucceeds(getDoc(itemRef(dbFor(BOB), 'p1')));
    const all = await assertSucceeds(getDocs(itemsCol(dbFor(BOB))));
    if (all.size !== 1) throw new Error(`expected 1 item, got ${all.size}`);
  });

  it('denies outsiders and signed-out users everything', async () => {
    await assertFails(getDoc(itemRef(dbFor(CAROL), 'p1')));
    await assertFails(getDocs(itemsCol(dbFor(CAROL))));
    await assertFails(getDocs(itemsCol(env.unauthenticatedContext().firestore())));
    await assertFails(updateDoc(itemRef(dbFor(CAROL), 'p1'), { packed: true, updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(itemRef(dbFor(CAROL), 'p1')));
  });

  it('lets either partner tick an item off, untick it, and rename it', async () => {
    await assertSucceeds(updateDoc(itemRef(dbFor(BOB), 'p1'), { packed: true, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(itemRef(dbFor(ALICE), 'p1'), { packed: false, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(itemRef(dbFor(BOB), 'p1'), { name: 'Passports', updatedAt: serverTimestamp() }));
  });

  it('keeps identity fields immutable, including which trip the item belongs to', async () => {
    const db = dbFor(ALICE);
    for (const change of [{ tripId: 'another-trip' }, { createdBy: BOB }, { createdAt: serverTimestamp() }]) {
      await assertFails(updateDoc(itemRef(db, 'p1'), { ...change, updatedAt: serverTimestamp() }));
    }
  });

  it('requires updatedAt to be the server time, and validates edited values', async () => {
    const db = dbFor(ALICE);
    await assertFails(updateDoc(itemRef(db, 'p1'), { packed: true }));
    await assertFails(updateDoc(itemRef(db, 'p1'), { packed: true, updatedAt: Timestamp.fromMillis(0) }));
    await assertFails(updateDoc(itemRef(db, 'p1'), { name: '', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(itemRef(db, 'p1'), { packed: 'yes', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(itemRef(db, 'p1'), { extra: 1, updatedAt: serverTimestamp() }));
  });

  it('fails (rather than re-creating) when editing an item that was already deleted', async () => {
    await removeAsAdmin(env, itemRef(dbFor(ALICE), 'p1'));
    await assertFails(updateDoc(itemRef(dbFor(BOB), 'p1'), { packed: true, updatedAt: serverTimestamp() }));
  });

  it('deletes an item only after the other partner asked for it or for its trip', async () => {
    await assertFails(deleteDoc(itemRef(dbFor(BOB), 'p1')));
    await askToDelete(env, COUPLE, 'packingItems', 'p1', ALICE);
    await assertFails(deleteDoc(itemRef(dbFor(ALICE), 'p1')));
    await assertSucceeds(deleteDoc(itemRef(dbFor(BOB), 'p1')));
  });

  it('lets the approving partner clean up items while the request to delete their trip exists', async () => {
    await askToDelete(env, COUPLE, 'trips', TRIP, ALICE);
    await assertSucceeds(deleteDoc(itemRef(dbFor(BOB), 'p1')));
  });
});

describe('packing templates', () => {
  it('lets either partner create a template', async () => {
    await assertSucceeds(setDoc(tplRef(dbFor(ALICE), 't1'), template(ALICE)));
    await assertSucceeds(setDoc(tplRef(dbFor(BOB), 't2'), template(BOB, { name: 'City break', itemsText: 'Camera' })));
  });

  it('rejects non-members, unauthenticated users, forged authorship and client timestamps', async () => {
    await assertFails(setDoc(tplRef(dbFor(CAROL), 'x'), template(CAROL)));
    await assertFails(setDoc(tplRef(env.unauthenticatedContext().firestore(), 'x'), template(ALICE)));
    await assertFails(setDoc(tplRef(dbFor(ALICE), 'a'), template(ALICE, { createdBy: BOB })));
    await assertFails(setDoc(tplRef(dbFor(ALICE), 'b'), template(ALICE, { createdAt: Timestamp.now() })));
    await assertFails(setDoc(tplRef(dbFor(ALICE), 'c'), template(ALICE, { updatedAt: Timestamp.fromMillis(0) })));
  });

  it('validates field types and limits', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { name: '' },
      { name: 'x'.repeat(61) },
      { name: 5 },
      { itemsText: '' },
      { itemsText: 'x'.repeat(10001) },
      { itemsText: ['Sunscreen', 'Towel'] },
      { itemsText: null },
      { extraField: true },
    ];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(tplRef(db, `bad${i}`), template(ALICE, overrides)));
    }
  });

  it('accepts the documented boundary values', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(tplRef(db, 'ok1'), template(ALICE, { name: 'n'.repeat(60), itemsText: 'x'.repeat(10000) })));
    await assertSucceeds(setDoc(tplRef(db, 'ok2'), template(ALICE, { name: 'a', itemsText: 'b' })));
  });

  it('lets both partners read and list, and denies outsiders', async () => {
    await seedTemplate('t1', ALICE);
    await assertSucceeds(getDoc(tplRef(dbFor(BOB), 't1')));
    const all = await assertSucceeds(getDocs(tplsCol(dbFor(ALICE))));
    if (all.size !== 1) throw new Error(`expected 1 template, got ${all.size}`);
    await assertFails(getDoc(tplRef(dbFor(CAROL), 't1')));
    await assertFails(getDocs(tplsCol(dbFor(CAROL))));
  });

  it('keeps authorship immutable, requires the server time, and validates edits', async () => {
    await seedTemplate('t1', ALICE);
    await assertSucceeds(updateDoc(tplRef(dbFor(BOB), 't1'), { name: 'Beach trip', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(tplRef(dbFor(BOB), 't1'), { createdBy: BOB, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(tplRef(dbFor(BOB), 't1'), { name: 'Late' }));
    await assertFails(updateDoc(tplRef(dbFor(BOB), 't1'), { itemsText: '', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(tplRef(dbFor(CAROL), 't1'), { name: 'x', updatedAt: serverTimestamp() }));
  });

  it('deletes a template only after the other partner asked, and denies outsiders', async () => {
    await seedTemplate('t1', ALICE);
    await assertFails(deleteDoc(tplRef(dbFor(CAROL), 't1')));
    await assertFails(deleteDoc(tplRef(dbFor(BOB), 't1')));
    await askToDelete(env, COUPLE, 'packingTemplates', 't1', ALICE);
    await assertSucceeds(deleteDoc(tplRef(dbFor(BOB), 't1')));
  });

  it('lets a template hold categorised items and be edited by either partner', async () => {
    await seedTemplate('t1', ALICE);
    await assertSucceeds(updateDoc(tplRef(dbFor(BOB), 't1'), {
      name: 'Beach trip', itemsText: 'clothing|Swimsuit\ntoiletries|Sunscreen\nTowel', updatedAt: serverTimestamp(),
    }));
  });
});

describe('packing item categories', () => {
  it('accepts every category', async () => {
    const db = dbFor(ALICE);
    for (const category of ['clothing', 'toiletries', 'electronics', 'documents', 'medicines', 'accessories', 'other']) {
      await assertSucceeds(setDoc(itemRef(db, `c-${category}`), item(ALICE, { category })));
    }
  });

  it('accepts a custom category only as other|text of 1 to 30 characters', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(itemRef(db, 'cust1'), item(ALICE, { category: 'other|Beach gear' })));
    for (const [i, category] of ['other|', `other|${'x'.repeat(31)}`, 'clothing|Hats', 'food|x'].entries()) {
      await assertFails(setDoc(itemRef(db, `badcust${i}`), item(ALICE, { category })));
    }
  });

  it('rejects an unknown or malformed category', async () => {
    const db = dbFor(ALICE);
    const bad = [{ category: 'food' }, { category: 'Clothing' }, { category: '' }, { category: null }, { category: 3 }];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(itemRef(db, `bad${i}`), item(ALICE, overrides)));
    }
  });

  it('lets either partner change an item category', async () => {
    await seedItem('p1', ALICE, { category: 'other' });
    await assertSucceeds(updateDoc(itemRef(dbFor(BOB), 'p1'), { category: 'documents', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(itemRef(dbFor(BOB), 'p1'), { category: 'weapons', updatedAt: serverTimestamp() }));
  });

  it('lets a partner edit and categorise an item saved before categories existed', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(itemRef(ctx.firestore(), 'old'), {
        tripId: TRIP, name: 'Passport', packed: false, createdBy: ALICE,
        createdAt: Timestamp.now(), updatedAt: Timestamp.now(),
      });
    });
    await assertSucceeds(updateDoc(itemRef(dbFor(BOB), 'old'), { packed: true, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(itemRef(dbFor(BOB), 'old'), { category: 'documents', updatedAt: serverTimestamp() }));
  });

  it('lets a batch untick many items at once, the way "uncheck everything" does', async () => {
    await seedItem('a', ALICE, { packed: true });
    await seedItem('b', ALICE, { packed: true });
    const db = dbFor(BOB);
    const batch = writeBatch(db);
    batch.update(itemRef(db, 'a'), { packed: false, updatedAt: serverTimestamp() });
    batch.update(itemRef(db, 'b'), { packed: false, updatedAt: serverTimestamp() });
    await assertSucceeds(batch.commit());
  });
});
