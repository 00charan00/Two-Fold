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
      name: 'Lisbon', destination: 'Lisbon', startDate: '2027-07-01', endDate: '2027-07-08',
      notes: '', createdBy: ALICE, createdAt: Timestamp.now(), updatedAt: Timestamp.now(),
    });
  });
});

const dbFor = (uid) => env.authenticatedContext(uid).firestore();
const expRef = (db, id) => doc(db, 'couples', COUPLE, 'expenses', id);
const expsCol = (db) => collection(db, 'couples', COUPLE, 'expenses');
const budRef = (db, tripId) => doc(db, 'couples', COUPLE, 'tripBudgets', tripId);
const budsCol = (db) => collection(db, 'couples', COUPLE, 'tripBudgets');

/** A valid expense exactly as the app writes it. */
function expense(uid, overrides = {}) {
  return {
    tripId: TRIP,
    title: 'Dinner',
    amountMinor: 4550,
    paidBy: uid,
    split: 'equal',
    category: 'food',
    date: '2027-07-02',
    createdBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

/** A valid budget record exactly as the app writes it. */
function budget(uid, overrides = {}) {
  return {
    currency: 'EUR',
    budgetMinor: 150000,
    createdBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

async function seedExpense(id, uid, overrides = {}) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(expRef(ctx.firestore(), id), expense(uid, {
      createdAt: Timestamp.now(), updatedAt: Timestamp.now(), ...overrides,
    }));
  });
}

async function seedBudget(tripId, uid, overrides = {}) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(budRef(ctx.firestore(), tripId), budget(uid, {
      createdAt: Timestamp.now(), updatedAt: Timestamp.now(), ...overrides,
    }));
  });
}

describe('creating expenses', () => {
  it('lets either partner create an expense, paid by either partner, shared or not', async () => {
    await assertSucceeds(setDoc(expRef(dbFor(ALICE), 'e1'), expense(ALICE)));
    await assertSucceeds(setDoc(expRef(dbFor(BOB), 'e2'), expense(BOB, { paidBy: ALICE, split: 'none' })));
  });

  it('rejects non-members and unauthenticated users', async () => {
    await assertFails(setDoc(expRef(dbFor(CAROL), 'x'), expense(CAROL, { paidBy: ALICE })));
    await assertFails(setDoc(expRef(env.unauthenticatedContext().firestore(), 'x'), expense(ALICE)));
  });

  it('requires the trip to exist', async () => {
    await assertFails(setDoc(expRef(dbFor(ALICE), 'x'), expense(ALICE, { tripId: 'no-such-trip' })));
  });

  it('requires the payer to be one of the two members', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(expRef(db, 'a'), expense(ALICE, { paidBy: CAROL })));
    await assertFails(setDoc(expRef(db, 'b'), expense(ALICE, { paidBy: '' })));
    await assertFails(setDoc(expRef(db, 'c'), expense(ALICE, { paidBy: 42 })));
  });

  it('rejects forged authorship and client-chosen timestamps', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(expRef(db, 'a'), expense(ALICE, { createdBy: BOB })));
    await assertFails(setDoc(expRef(db, 'b'), expense(ALICE, { createdAt: Timestamp.now() })));
    await assertFails(setDoc(expRef(db, 'c'), expense(ALICE, { updatedAt: Timestamp.fromMillis(0) })));
  });

  it('validates field types and limits', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { title: '' },
      { title: 'x'.repeat(81) },
      { title: 5 },
      { amountMinor: 0 },
      { amountMinor: -100 },
      { amountMinor: 99999999999 + 1 },
      { amountMinor: 12.5 },
      { amountMinor: '45.50' },
      { amountMinor: null },
      { split: 'thirds' },
      { split: null },
      { category: 'drinks' },
      { category: '' },
      { date: '2027-7-2' },
      { date: '02/07/2027' },
      { date: '2027-13-02' },
      { date: '2027-07-32' },
      { date: Timestamp.now() },
      { date: null },
      { tripId: '' },
      { tripId: 9 },
      { extraField: true },
    ];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(expRef(db, `bad${i}`), expense(ALICE, overrides)));
    }
  });

  it('accepts the documented boundary values and every category', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(expRef(db, 'ok1'), expense(ALICE, { title: 'x'.repeat(80), amountMinor: 99999999999 })));
    await assertSucceeds(setDoc(expRef(db, 'ok2'), expense(ALICE, { amountMinor: 1 })));
    for (const category of ['food', 'transport', 'stay', 'activities', 'shopping', 'other']) {
      await assertSucceeds(setDoc(expRef(db, `cat-${category}`), expense(ALICE, { category })));
    }
  });

  it('accepts a custom category only as other|text of 1 to 30 characters', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(expRef(db, 'cust1'), expense(ALICE, { category: 'other|Gifts' })));
    for (const [i, category] of ['other|', `other|${'x'.repeat(31)}`, 'food|Tea', 'drinks|x'].entries()) {
      await assertFails(setDoc(expRef(db, `badcust${i}`), expense(ALICE, { category })));
    }
  });

  it('rejects a document missing a required field', async () => {
    const { amountMinor, ...withoutAmount } = expense(ALICE);
    await assertFails(setDoc(expRef(dbFor(ALICE), 'x'), withoutAmount));
  });
});

describe('reading, updating and deleting expenses', () => {
  beforeEach(async () => {
    await seedExpense('e1', ALICE);
  });

  it('lets both partners read an expense and list all expenses', async () => {
    await assertSucceeds(getDoc(expRef(dbFor(ALICE), 'e1')));
    await assertSucceeds(getDoc(expRef(dbFor(BOB), 'e1')));
    const all = await assertSucceeds(getDocs(expsCol(dbFor(BOB))));
    if (all.size !== 1) throw new Error(`expected 1 expense, got ${all.size}`);
  });

  it('denies outsiders and signed-out users everything', async () => {
    await assertFails(getDoc(expRef(dbFor(CAROL), 'e1')));
    await assertFails(getDocs(expsCol(dbFor(CAROL))));
    await assertFails(getDocs(expsCol(env.unauthenticatedContext().firestore())));
    await assertFails(updateDoc(expRef(dbFor(CAROL), 'e1'), { title: 'x', updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(expRef(dbFor(CAROL), 'e1')));
  });

  it('lets either partner edit every field the app edits', async () => {
    await assertSucceeds(updateDoc(expRef(dbFor(BOB), 'e1'), {
      title: 'Late dinner', amountMinor: 5000, paidBy: BOB, split: 'none', category: 'stay', date: '2027-07-03',
      updatedAt: serverTimestamp(),
    }));
  });

  it('keeps identity fields immutable, including which trip the expense belongs to', async () => {
    const db = dbFor(ALICE);
    for (const change of [{ tripId: 'another-trip' }, { createdBy: BOB }, { createdAt: serverTimestamp() }]) {
      await assertFails(updateDoc(expRef(db, 'e1'), { ...change, updatedAt: serverTimestamp() }));
    }
  });

  it('requires updatedAt to be the server time, and validates edited values', async () => {
    const db = dbFor(ALICE);
    await assertFails(updateDoc(expRef(db, 'e1'), { title: 'x' }));
    await assertFails(updateDoc(expRef(db, 'e1'), { title: 'x', updatedAt: Timestamp.fromMillis(0) }));
    await assertFails(updateDoc(expRef(db, 'e1'), { amountMinor: 0, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(expRef(db, 'e1'), { amountMinor: 1.5, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(expRef(db, 'e1'), { paidBy: CAROL, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(expRef(db, 'e1'), { split: 'half', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(expRef(db, 'e1'), { extra: 1, updatedAt: serverTimestamp() }));
  });

  it('fails (rather than re-creating) when editing an expense that was already deleted', async () => {
    await removeAsAdmin(env, expRef(dbFor(ALICE), 'e1'));
    await assertFails(updateDoc(expRef(dbFor(BOB), 'e1'), { title: 'late', updatedAt: serverTimestamp() }));
  });

  it('deletes an expense only after the other partner asked for it or for its trip', async () => {
    await assertFails(deleteDoc(expRef(dbFor(BOB), 'e1')));
    await askToDelete(env, COUPLE, 'expenses', 'e1', ALICE);
    await assertFails(deleteDoc(expRef(dbFor(ALICE), 'e1')));
    await assertSucceeds(deleteDoc(expRef(dbFor(BOB), 'e1')));
  });

  it('lets the approving partner clean up expenses while the request to delete their trip exists', async () => {
    await askToDelete(env, COUPLE, 'trips', TRIP, ALICE);
    await assertSucceeds(deleteDoc(expRef(dbFor(BOB), 'e1')));
  });
});

describe('trip budgets', () => {
  it('lets either partner create the budget record of an existing trip, with or without a budget', async () => {
    await assertSucceeds(setDoc(budRef(dbFor(ALICE), TRIP), budget(ALICE)));
  });

  it('allows "no budget" (null), and a currency alone', async () => {
    await assertSucceeds(setDoc(budRef(dbFor(BOB), TRIP), budget(BOB, { budgetMinor: null })));
  });

  it('requires the trip to exist, so a stray record cannot be made', async () => {
    await assertFails(setDoc(budRef(dbFor(ALICE), 'no-such-trip'), budget(ALICE)));
  });

  it('rejects non-members, signed-out users, forged authorship and client timestamps', async () => {
    await assertFails(setDoc(budRef(dbFor(CAROL), TRIP), budget(CAROL)));
    await assertFails(setDoc(budRef(env.unauthenticatedContext().firestore(), TRIP), budget(ALICE)));
    await assertFails(setDoc(budRef(dbFor(ALICE), TRIP), budget(ALICE, { createdBy: BOB })));
    await assertFails(setDoc(budRef(dbFor(ALICE), TRIP), budget(ALICE, { createdAt: Timestamp.now() })));
    await assertFails(setDoc(budRef(dbFor(ALICE), TRIP), budget(ALICE, { updatedAt: Timestamp.fromMillis(0) })));
  });

  it('validates field types and limits', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { currency: 'eur' },
      { currency: 'EU' },
      { currency: 'EURO' },
      { currency: '' },
      { currency: 978 },
      { currency: null },
      { budgetMinor: 0 },
      { budgetMinor: -5 },
      { budgetMinor: 99999999999 + 1 },
      { budgetMinor: 10.5 },
      { budgetMinor: '1500' },
      { extraField: true },
    ];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(budRef(db, TRIP), budget(ALICE, overrides)), `case ${i}`);
    }
  });

  it('accepts the boundary budget values', async () => {
    await assertSucceeds(setDoc(budRef(dbFor(ALICE), TRIP), budget(ALICE, { budgetMinor: 99999999999 })));
  });

  it('lets both partners read, and denies outsiders', async () => {
    await seedBudget(TRIP, ALICE);
    await assertSucceeds(getDoc(budRef(dbFor(BOB), TRIP)));
    const all = await assertSucceeds(getDocs(budsCol(dbFor(ALICE))));
    if (all.size !== 1) throw new Error(`expected 1 budget, got ${all.size}`);
    await assertFails(getDoc(budRef(dbFor(CAROL), TRIP)));
    await assertFails(getDocs(budsCol(dbFor(CAROL))));
  });

  it('lets either partner change the budget and clear it, keeping authorship immutable', async () => {
    await seedBudget(TRIP, ALICE);
    await assertSucceeds(updateDoc(budRef(dbFor(BOB), TRIP), { budgetMinor: 200000, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(budRef(dbFor(ALICE), TRIP), { budgetMinor: null, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(budRef(dbFor(ALICE), TRIP), { currency: 'USD', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(budRef(dbFor(BOB), TRIP), { createdBy: BOB, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(budRef(dbFor(BOB), TRIP), { createdAt: serverTimestamp(), updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(budRef(dbFor(BOB), TRIP), { budgetMinor: 5 }));
    await assertFails(updateDoc(budRef(dbFor(BOB), TRIP), { currency: 'usd', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(budRef(dbFor(CAROL), TRIP), { budgetMinor: 5, updatedAt: serverTimestamp() }));
  });

  it('lets the approving partner delete the budget record while the request to delete its trip exists, and denies outsiders', async () => {
    await seedBudget(TRIP, ALICE);
    await assertFails(deleteDoc(budRef(dbFor(CAROL), TRIP)));
    await assertFails(deleteDoc(budRef(dbFor(BOB), TRIP)));
    await askToDelete(env, COUPLE, 'trips', TRIP, ALICE);
    await assertFails(deleteDoc(budRef(dbFor(ALICE), TRIP)));
    await assertSucceeds(deleteDoc(budRef(dbFor(BOB), TRIP)));
  });
});

describe('expense notes', () => {
  it('accepts notes up to 500 characters, and an empty note', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(expRef(db, 'n1'), expense(ALICE, { notes: 'x'.repeat(500) })));
    await assertSucceeds(setDoc(expRef(db, 'n2'), expense(ALICE, { notes: '' })));
  });

  it('rejects a note that is too long or not text', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(expRef(db, 'a'), expense(ALICE, { notes: 'x'.repeat(501) })));
    await assertFails(setDoc(expRef(db, 'b'), expense(ALICE, { notes: 5 })));
    await assertFails(setDoc(expRef(db, 'c'), expense(ALICE, { notes: null })));
  });

  it('lets a partner add or change a note on an expense saved before notes existed', async () => {
    // An old document has no notes field at all.
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(expRef(ctx.firestore(), 'old'), {
        tripId: TRIP, title: 'Taxi', amountMinor: 1200, paidBy: ALICE, split: 'equal', category: 'transport',
        date: '2027-07-02', createdBy: ALICE, createdAt: Timestamp.now(), updatedAt: Timestamp.now(),
      });
    });
    await assertSucceeds(updateDoc(expRef(dbFor(BOB), 'old'), { title: 'Airport taxi', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(expRef(dbFor(BOB), 'old'), { notes: 'receipt in the bag', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(expRef(dbFor(BOB), 'old'), { notes: 'x'.repeat(501), updatedAt: serverTimestamp() }));
  });
});
