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
const itemRef = (db, id) => doc(db, 'couples', COUPLE, 'bucketItems', id);
const itemsCol = (db) => collection(db, 'couples', COUPLE, 'bucketItems');

/** A valid item exactly as the app writes it. */
function item(uid, scope, overrides = {}) {
  return {
    kind: 'bucket',
    title: 'See the northern lights',
    description: '',
    notes: '',
    category: 'travel',
    priority: 'medium',
    targetDate: null,
    completed: false,
    completedAt: null,
    scope,
    ownerUid: uid,
    createdBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

/** Seeds an item bypassing the rules, to test reads/updates in isolation. */
async function seed(id, uid, scope, overrides = {}) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(itemRef(ctx.firestore(), id), item(uid, scope, {
      createdAt: Timestamp.now(), updatedAt: Timestamp.now(), ...overrides,
    }));
  });
}

describe('creating bucket items', () => {
  it('lets a member create shared and personal items, bucket and wish', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(itemRef(db, 's1'), item(ALICE, 'shared')));
    await assertSucceeds(setDoc(itemRef(db, 'p1'), item(ALICE, 'personal', { kind: 'wish', category: 'purchases' })));
  });

  it('rejects non-members and unauthenticated users', async () => {
    await assertFails(setDoc(itemRef(dbFor(CAROL), 'x'), item(CAROL, 'shared')));
    await assertFails(setDoc(itemRef(env.unauthenticatedContext().firestore(), 'x'), item(ALICE, 'shared')));
  });

  it('rejects forged ownership: createdBy / ownerUid must be the caller', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(itemRef(db, 'x'), item(ALICE, 'shared', { createdBy: BOB })));
    await assertFails(setDoc(itemRef(db, 'y'), item(ALICE, 'personal', { ownerUid: BOB })));
  });

  it('rejects client-chosen timestamps for createdAt/updatedAt', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(itemRef(db, 'x'), item(ALICE, 'shared', { createdAt: Timestamp.now() })));
    await assertFails(setDoc(itemRef(db, 'y'), item(ALICE, 'shared', { updatedAt: Timestamp.fromMillis(0) })));
  });

  it('validates field types and limits', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { title: '' },
      { title: 'x'.repeat(121) },
      { title: 42 },
      { description: 'x'.repeat(1001) },
      { notes: 'x'.repeat(2001) },
      { kind: 'dream' },
      { priority: 'urgent' },
      { category: '' },
      { category: 'x'.repeat(31) },
      { category: 7 },
      { scope: 'public' },
      { completed: 'no' },
      { completedAt: 'now' },
      { targetDate: '2027-3-5' },
      { targetDate: '15/03/2027' },
      { targetDate: '2027-03-15T10:00:00Z' },
      { targetDate: Timestamp.now() },
      { targetDate: 20270315 },
      { extraField: true },
    ];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(itemRef(db, `bad${i}`), item(ALICE, 'shared', overrides)));
    }
  });

  it('accepts the documented boundary values and a date-only target', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(itemRef(db, 'ok1'), item(ALICE, 'shared', {
      title: 'x'.repeat(120), description: 'x'.repeat(1000), notes: 'y'.repeat(2000), category: 'c'.repeat(30),
      priority: 'high', targetDate: '2027-03-15',
    })));
    await assertSucceeds(setDoc(itemRef(db, 'ok2'), item(ALICE, 'shared', { category: 'Date nights' })));
  });

  it('rejects a document missing a required field', async () => {
    const db = dbFor(ALICE);
    const { priority, ...withoutPriority } = item(ALICE, 'shared');
    await assertFails(setDoc(itemRef(db, 'x'), withoutPriority));
  });
});

describe('reading and querying bucket items', () => {
  beforeEach(async () => {
    await seed('shared-by-alice', ALICE, 'shared');
    await seed('personal-alice', ALICE, 'personal');
    await seed('personal-bob', BOB, 'personal');
  });

  it('lets both partners read shared items', async () => {
    await assertSucceeds(getDoc(itemRef(dbFor(ALICE), 'shared-by-alice')));
    await assertSucceeds(getDoc(itemRef(dbFor(BOB), 'shared-by-alice')));
  });

  it('keeps personal items private to their owner', async () => {
    await assertSucceeds(getDoc(itemRef(dbFor(ALICE), 'personal-alice')));
    await assertFails(getDoc(itemRef(dbFor(BOB), 'personal-alice')));
    await assertFails(getDoc(itemRef(dbFor(ALICE), 'personal-bob')));
  });

  it('denies outsiders everything', async () => {
    await assertFails(getDoc(itemRef(dbFor(CAROL), 'shared-by-alice')));
    await assertFails(getDocs(query(itemsCol(dbFor(CAROL)), where('scope', '==', 'shared'))));
  });

  it('allows exactly the two queries the app uses', async () => {
    const bob = dbFor(BOB);
    const shared = await assertSucceeds(getDocs(query(itemsCol(bob), where('scope', '==', 'shared'))));
    if (shared.size !== 1) throw new Error(`expected 1 shared item, got ${shared.size}`);

    const mine = await assertSucceeds(getDocs(query(
      itemsCol(bob), where('scope', '==', 'personal'), where('ownerUid', '==', BOB),
    )));
    if (mine.size !== 1 || mine.docs[0].id !== 'personal-bob') throw new Error('expected only Bob\'s personal item');
  });

  it('rejects an unfiltered query and any query for the partner\'s personal items', async () => {
    const bob = dbFor(BOB);
    await assertFails(getDocs(itemsCol(bob)));
    await assertFails(getDocs(query(itemsCol(bob), where('scope', '==', 'personal'))));
    await assertFails(getDocs(query(
      itemsCol(bob), where('scope', '==', 'personal'), where('ownerUid', '==', ALICE),
    )));
  });
});

describe('updating bucket items', () => {
  beforeEach(async () => {
    await seed('shared1', ALICE, 'shared');
    await seed('personal-alice', ALICE, 'personal');
  });

  it('lets either partner edit and complete a shared item', async () => {
    await assertSucceeds(updateDoc(itemRef(dbFor(BOB), 'shared1'), {
      title: 'See the aurora', priority: 'high', updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(itemRef(dbFor(ALICE), 'shared1'), {
      completed: true, completedAt: Timestamp.now(), updatedAt: serverTimestamp(),
    }));
  });

  it('lets a partner set and clear the date-only target date', async () => {
    const bob = dbFor(BOB);
    await assertSucceeds(updateDoc(itemRef(bob, 'shared1'), { targetDate: '2027-06-01', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(itemRef(bob, 'shared1'), { targetDate: null, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(itemRef(bob, 'shared1'), { targetDate: '1 June 2027', updatedAt: serverTimestamp() }));
  });

  it('lets only the owner edit a personal item', async () => {
    await assertSucceeds(updateDoc(itemRef(dbFor(ALICE), 'personal-alice'), {
      title: 'Mine', updatedAt: serverTimestamp(),
    }));
    await assertFails(updateDoc(itemRef(dbFor(BOB), 'personal-alice'), {
      title: 'Hijacked', updatedAt: serverTimestamp(),
    }));
  });

  it('keeps identity fields immutable', async () => {
    const db = dbFor(ALICE);
    for (const change of [
      { scope: 'personal' },
      { ownerUid: BOB },
      { createdBy: BOB },
      { createdAt: serverTimestamp() },
    ]) {
      await assertFails(updateDoc(itemRef(db, 'shared1'), { ...change, updatedAt: serverTimestamp() }));
    }
  });

  it('requires updatedAt to be the server time', async () => {
    const db = dbFor(ALICE);
    await assertFails(updateDoc(itemRef(db, 'shared1'), { title: 'x' }));
    await assertFails(updateDoc(itemRef(db, 'shared1'), { title: 'x', updatedAt: Timestamp.fromMillis(0) }));
  });

  it('validates edited values and blocks non-members', async () => {
    await assertFails(updateDoc(itemRef(dbFor(ALICE), 'shared1'), { title: '', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(itemRef(dbFor(ALICE), 'shared1'), { kind: 'dream', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(itemRef(dbFor(CAROL), 'shared1'), { title: 'x', updatedAt: serverTimestamp() }));
  });

  it('fails (rather than re-creating) when editing an item that was already deleted', async () => {
    await deleteDoc(itemRef(dbFor(ALICE), 'shared1'));
    await assertFails(updateDoc(itemRef(dbFor(BOB), 'shared1'), { title: 'late edit', updatedAt: serverTimestamp() }));
  });
});

describe('deleting bucket items', () => {
  beforeEach(async () => {
    await seed('shared1', ALICE, 'shared');
    await seed('personal-alice', ALICE, 'personal');
  });

  it('lets either partner delete a shared item', async () => {
    await assertSucceeds(deleteDoc(itemRef(dbFor(BOB), 'shared1')));
  });

  it('lets only the owner delete a personal item', async () => {
    await assertFails(deleteDoc(itemRef(dbFor(BOB), 'personal-alice')));
    await assertSucceeds(deleteDoc(itemRef(dbFor(ALICE), 'personal-alice')));
  });

  it('denies non-members', async () => {
    await assertFails(deleteDoc(itemRef(dbFor(CAROL), 'shared1')));
  });
});
