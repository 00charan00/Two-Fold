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
import { askToDelete } from './deleteHelpers.js';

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
const subRef = (db, id) => doc(db, 'couples', COUPLE, 'subscriptions', id);
const subsCol = (db) => collection(db, 'couples', COUPLE, 'subscriptions');

/** A valid active monthly subscription exactly as the app writes it. */
function sub(uid, overrides = {}) {
  return {
    name: 'Netflix',
    amountMinor: 1599,
    currency: 'USD',
    frequency: 'monthly',
    customEvery: 1,
    customUnit: 'month',
    billingAnchor: '2027-01-15',
    nextBilling: '2027-01-15',
    category: 'entertainment',
    paymentMethod: 'Visa ending 4242',
    paidBy: uid,
    notes: '',
    status: 'active',
    cancelledOn: null,
    lastRenewedOn: null,
    createdBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

async function seed(id, uid, overrides = {}) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(subRef(ctx.firestore(), id), sub(uid, {
      createdAt: Timestamp.now(), updatedAt: Timestamp.now(), ...overrides,
    }));
  });
}

describe('creating subscriptions', () => {
  it('a member can create a valid subscription', async () => {
    await assertSucceeds(setDoc(subRef(dbFor(ALICE), 's1'), sub(ALICE)));
  });

  it('a member can record the partner as the payer', async () => {
    await assertSucceeds(setDoc(subRef(dbFor(ALICE), 's1'), sub(ALICE, { paidBy: BOB })));
  });

  it('rejects a payer who is not a member', async () => {
    await assertFails(setDoc(subRef(dbFor(ALICE), 's1'), sub(ALICE, { paidBy: CAROL })));
  });

  it('accepts a custom interval and a cancelled subscription with a date', async () => {
    await assertSucceeds(setDoc(subRef(dbFor(ALICE), 's1'), sub(ALICE, {
      frequency: 'custom', customEvery: 45, customUnit: 'day',
    })));
    await assertSucceeds(setDoc(subRef(dbFor(ALICE), 's2'), sub(ALICE, {
      status: 'cancelled', cancelledOn: '2027-02-01',
    })));
  });

  it('rejects a non-member', async () => {
    await assertFails(setDoc(subRef(dbFor(CAROL), 's1'), sub(CAROL)));
  });

  it('rejects someone else as creator, or a client-chosen timestamp', async () => {
    await assertFails(setDoc(subRef(dbFor(ALICE), 's1'), sub(ALICE, { createdBy: BOB })));
    await assertFails(setDoc(subRef(dbFor(ALICE), 's2'), sub(ALICE, { createdAt: Timestamp.now() })));
  });

  it('rejects bad amounts: zero, negative, fractional, too large, text', async () => {
    for (const amountMinor of [0, -5, 12.5, 100000000000, '15.99']) {
      await assertFails(setDoc(subRef(dbFor(ALICE), 'bad'), sub(ALICE, { amountMinor })));
    }
  });

  it('accepts a custom category only as other|text of 1 to 30 characters', async () => {
    await assertSucceeds(setDoc(subRef(dbFor(ALICE), 'cust1'), sub(ALICE, { category: 'other|Gym' })));
    for (const [i, category] of ['other|', `other|${'x'.repeat(31)}`, 'music|Spotify', 'cars|x'].entries()) {
      await assertFails(setDoc(subRef(dbFor(ALICE), `badcust${i}`), sub(ALICE, { category })));
    }
  });

  it('rejects bad currency, frequency, unit, category, status and interval', async () => {
    const bad = [
      { currency: 'usd' }, { currency: 'US' }, { frequency: 'daily' }, { customUnit: 'decade' },
      { category: 'cars' }, { status: 'gone' }, { customEvery: 0 }, { customEvery: 366 },
    ];
    for (const overrides of bad) {
      await assertFails(setDoc(subRef(dbFor(ALICE), 'bad'), sub(ALICE, overrides)));
    }
  });

  it('rejects malformed dates and a missing date', async () => {
    for (const overrides of [
      { nextBilling: '2027-13-01' }, { nextBilling: '15/01/2027' }, { billingAnchor: 'soon' },
      { cancelledOn: '2027-1-1' }, { lastRenewedOn: 5 },
    ]) {
      await assertFails(setDoc(subRef(dbFor(ALICE), 'bad'), sub(ALICE, overrides)));
    }
  });

  it('rejects an empty or over-long name, payment text or notes, and unknown fields', async () => {
    await assertFails(setDoc(subRef(dbFor(ALICE), 'a'), sub(ALICE, { name: '' })));
    await assertFails(setDoc(subRef(dbFor(ALICE), 'b'), sub(ALICE, { name: 'x'.repeat(81) })));
    await assertFails(setDoc(subRef(dbFor(ALICE), 'c'), sub(ALICE, { paymentMethod: 'x'.repeat(81) })));
    await assertFails(setDoc(subRef(dbFor(ALICE), 'd'), sub(ALICE, { notes: 'x'.repeat(501) })));
    await assertFails(setDoc(subRef(dbFor(ALICE), 'e'), sub(ALICE, { cardNumber: '4242' })));
  });
});

describe('reading, updating and deleting subscriptions', () => {
  it('both partners read; a non-member cannot', async () => {
    await seed('s1', ALICE);
    await assertSucceeds(getDoc(subRef(dbFor(ALICE), 's1')));
    await assertSucceeds(getDoc(subRef(dbFor(BOB), 's1')));
    await assertSucceeds(getDocs(subsCol(dbFor(BOB))));
    await assertFails(getDoc(subRef(dbFor(CAROL), 's1')));
    await assertFails(getDocs(subsCol(dbFor(CAROL))));
  });

  it('the partner can edit with the server time, e.g. mark renewed', async () => {
    await seed('s1', ALICE);
    await assertSucceeds(updateDoc(subRef(dbFor(BOB), 's1'), {
      nextBilling: '2027-02-15', lastRenewedOn: '2027-01-15', updatedAt: serverTimestamp(),
    }));
  });

  it('a cancellation with its date is accepted and can be undone', async () => {
    await seed('s1', ALICE);
    await assertSucceeds(updateDoc(subRef(dbFor(ALICE), 's1'), {
      status: 'cancelled', cancelledOn: '2027-01-20', updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(subRef(dbFor(ALICE), 's1'), {
      status: 'active', cancelledOn: null, updatedAt: serverTimestamp(),
    }));
  });

  it('refuses an update that breaks a rule or does not use the server time', async () => {
    await seed('s1', ALICE);
    await assertFails(updateDoc(subRef(dbFor(ALICE), 's1'), { amountMinor: -1, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(subRef(dbFor(ALICE), 's1'), { status: 'active', updatedAt: Timestamp.now() }));
  });

  it('refuses to change who created it or when', async () => {
    await seed('s1', ALICE);
    await assertFails(updateDoc(subRef(dbFor(BOB), 's1'), { createdBy: BOB, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(subRef(dbFor(BOB), 's1'), { createdAt: serverTimestamp(), updatedAt: serverTimestamp() }));
  });

  it('a non-member cannot update or delete', async () => {
    await seed('s1', ALICE);
    await assertFails(updateDoc(subRef(dbFor(CAROL), 's1'), { notes: 'x', updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(subRef(dbFor(CAROL), 's1')));
  });

  it('can be deleted only after the other partner asked for it', async () => {
    await seed('s1', ALICE);
    await assertFails(deleteDoc(subRef(dbFor(BOB), 's1')));
    await askToDelete(env, COUPLE, 'subscriptions', 's1', ALICE);
    await assertFails(deleteDoc(subRef(dbFor(ALICE), 's1')));
    await assertSucceeds(deleteDoc(subRef(dbFor(BOB), 's1')));
  });
});
