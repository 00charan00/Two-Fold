import { readFileSync } from 'node:fs';
import { after, before, beforeEach, describe, it } from 'node:test';
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import {
  Timestamp,
  deleteDoc,
  doc,
  getDoc,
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
const ref = (db, id) => doc(db, 'couples', COUPLE, 'importantDates', id);

function entry(uid, overrides = {}) {
  return {
    kind: 'anniversary',
    title: 'Our anniversary',
    date: '2024-02-14',
    yearly: true,
    createdBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

async function seed(id, uid, overrides = {}) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(ref(ctx.firestore(), id), entry(uid, { createdAt: Timestamp.now(), updatedAt: Timestamp.now(), ...overrides }));
  });
}

describe('creating important dates', () => {
  it('a member can create an anniversary, a birthday and a custom date', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'a1'), entry(ALICE)));
    await assertSucceeds(setDoc(ref(dbFor(BOB), 'b1'), entry(BOB, { kind: 'birthday', title: 'Alice' })));
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'c1'), entry(ALICE, { kind: 'custom', yearly: false })));
  });

  it('"Together since" must use the fixed id, and only it may', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'together_since'), entry(ALICE, { kind: 'together', title: 'Together since', yearly: false })));
    await assertFails(setDoc(ref(dbFor(ALICE), 'other'), entry(ALICE, { kind: 'together', title: 'Together since', yearly: false })));
    await assertFails(setDoc(ref(dbFor(ALICE), 'together_since'), entry(ALICE)));
  });

  it('rejects a non-member, someone else as creator and a client-chosen timestamp', async () => {
    await assertFails(setDoc(ref(dbFor(CAROL), 'a1'), entry(CAROL)));
    await assertFails(setDoc(ref(dbFor(ALICE), 'a1'), entry(ALICE, { createdBy: BOB })));
    await assertFails(setDoc(ref(dbFor(ALICE), 'a2'), entry(ALICE, { createdAt: Timestamp.now() })));
  });

  it('rejects bad kind, title, date, yearly flag and unknown fields', async () => {
    const bad = [
      { kind: 'party' }, { title: '' }, { title: 'x'.repeat(61) }, { date: '2024-13-01' }, { date: '14/02/2024' },
      { yearly: 'yes' }, { note: 'x' },
    ];
    for (const overrides of bad) {
      await assertFails(setDoc(ref(dbFor(ALICE), 'bad'), entry(ALICE, overrides)));
    }
  });
});

describe('reading, updating and deleting important dates', () => {
  it('both partners read; a non-member cannot', async () => {
    await seed('a1', ALICE);
    await assertSucceeds(getDoc(ref(dbFor(ALICE), 'a1')));
    await assertSucceeds(getDoc(ref(dbFor(BOB), 'a1')));
    await assertFails(getDoc(ref(dbFor(CAROL), 'a1')));
  });

  it('the partner can edit the title and date with the server time', async () => {
    await seed('a1', ALICE);
    await assertSucceeds(updateDoc(ref(dbFor(BOB), 'a1'), { title: 'Day we met', date: '2024-03-01', updatedAt: serverTimestamp() }));
  });

  it('refuses to change the kind, the creator or the creation time', async () => {
    await seed('a1', ALICE);
    await assertFails(updateDoc(ref(dbFor(BOB), 'a1'), { kind: 'birthday', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref(dbFor(BOB), 'a1'), { createdBy: BOB, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref(dbFor(BOB), 'a1'), { createdAt: serverTimestamp(), updatedAt: serverTimestamp() }));
  });

  it('refuses an update without the server time, or from a non-member', async () => {
    await seed('a1', ALICE);
    await assertFails(updateDoc(ref(dbFor(ALICE), 'a1'), { title: 'x', updatedAt: Timestamp.now() }));
    await assertFails(updateDoc(ref(dbFor(CAROL), 'a1'), { title: 'x', updatedAt: serverTimestamp() }));
  });

  it('can be deleted only after the other partner asked for it', async () => {
    await seed('a1', ALICE);
    await assertFails(deleteDoc(ref(dbFor(BOB), 'a1')));
    await askToDelete(env, COUPLE, 'importantDates', 'a1', ALICE);
    await assertFails(deleteDoc(ref(dbFor(ALICE), 'a1')));
    await assertSucceeds(deleteDoc(ref(dbFor(BOB), 'a1')));
  });

  it('a non-member cannot delete', async () => {
    await seed('a1', ALICE);
    await assertFails(deleteDoc(ref(dbFor(CAROL), 'a1')));
  });

  it('a delete request for an important date can be created', async () => {
    await seed('a1', ALICE);
    await assertSucceeds(setDoc(doc(dbFor(ALICE), 'couples', COUPLE, 'deleteRequests', 'importantDates_a1'), {
      kind: 'importantDates', itemId: 'a1', title: 'Our anniversary', requestedBy: ALICE, createdAt: serverTimestamp(),
    }));
  });
});
