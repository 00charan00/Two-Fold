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
const DAY = 24 * 3600 * 1000;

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
const reminderRef = (db, id) => doc(db, 'couples', COUPLE, 'reminders', id);
const remindersCol = (db) => collection(db, 'couples', COUPLE, 'reminders');

/** A valid reminder as the app writes it. */
function reminder(uid, scope, overrides = {}) {
  return {
    title: 'Pay rent',
    description: '',
    dueAt: Timestamp.fromMillis(Date.now() + DAY),
    anchorAt: Timestamp.fromMillis(Date.now() + DAY),
    recurrenceUnit: 'NONE',
    recurrenceInterval: 1,
    remindBeforeMinutes: 0,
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

/** Seeds a reminder bypassing the rules, to test reads/updates in isolation. */
async function seed(id, uid, scope) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(reminderRef(ctx.firestore(), id), reminder(uid, scope, {
      createdAt: Timestamp.now(), updatedAt: Timestamp.now(),
    }));
  });
}

describe('creating reminders', () => {
  it('lets a member create shared and personal reminders', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(reminderRef(db, 's1'), reminder(ALICE, 'shared')));
    await assertSucceeds(setDoc(reminderRef(db, 'p1'), reminder(ALICE, 'personal')));
  });

  it('rejects non-members and unauthenticated users', async () => {
    await assertFails(setDoc(reminderRef(dbFor(CAROL), 'x'), reminder(CAROL, 'shared')));
    await assertFails(setDoc(reminderRef(env.unauthenticatedContext().firestore(), 'x'), reminder(ALICE, 'shared')));
  });

  it('rejects forged ownership: createdBy / ownerUid must be the caller', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(reminderRef(db, 'x'), reminder(ALICE, 'shared', { createdBy: BOB })));
    await assertFails(setDoc(reminderRef(db, 'y'), reminder(ALICE, 'personal', { ownerUid: BOB })));
  });

  it('rejects client-chosen timestamps for createdAt/updatedAt', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(reminderRef(db, 'x'), reminder(ALICE, 'shared', { createdAt: Timestamp.now() })));
    await assertFails(setDoc(reminderRef(db, 'y'), reminder(ALICE, 'shared', { updatedAt: Timestamp.fromMillis(0) })));
  });

  it('validates field types and limits', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { title: '' },
      { title: 'x'.repeat(121) },
      { title: 42 },
      { description: 'x'.repeat(1001) },
      { scope: 'public' },
      { recurrenceUnit: 'YEAR' },
      { recurrenceInterval: 0 },
      { recurrenceInterval: 366 },
      { recurrenceInterval: 1.5 },
      { remindBeforeMinutes: -1 },
      { remindBeforeMinutes: 10081 },
      { completed: 'no' },
      { dueAt: 'tomorrow' },
      { completedAt: 'now' },
      { extraField: true },
    ];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(reminderRef(db, `bad${i}`), reminder(ALICE, 'shared', overrides)));
    }
  });

  it('accepts the documented boundary values', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(reminderRef(db, 'ok1'), reminder(ALICE, 'shared', {
      title: 'x'.repeat(120), description: 'x'.repeat(1000), recurrenceUnit: 'DAY', recurrenceInterval: 365,
      remindBeforeMinutes: 10080,
    })));
  });
});

describe('reading and querying reminders', () => {
  beforeEach(async () => {
    await seed('shared-by-alice', ALICE, 'shared');
    await seed('personal-alice', ALICE, 'personal');
    await seed('personal-bob', BOB, 'personal');
  });

  it('lets both partners read shared reminders', async () => {
    await assertSucceeds(getDoc(reminderRef(dbFor(ALICE), 'shared-by-alice')));
    await assertSucceeds(getDoc(reminderRef(dbFor(BOB), 'shared-by-alice')));
  });

  it('keeps personal reminders private to their owner', async () => {
    await assertSucceeds(getDoc(reminderRef(dbFor(ALICE), 'personal-alice')));
    await assertFails(getDoc(reminderRef(dbFor(BOB), 'personal-alice')));
    await assertFails(getDoc(reminderRef(dbFor(ALICE), 'personal-bob')));
  });

  it('denies outsiders everything', async () => {
    await assertFails(getDoc(reminderRef(dbFor(CAROL), 'shared-by-alice')));
    await assertFails(getDocs(query(remindersCol(dbFor(CAROL)), where('scope', '==', 'shared'))));
  });

  it('allows exactly the two queries the app uses', async () => {
    const bob = dbFor(BOB);
    const shared = await assertSucceeds(getDocs(query(remindersCol(bob), where('scope', '==', 'shared'))));
    if (shared.size !== 1) throw new Error(`expected 1 shared reminder, got ${shared.size}`);

    const mine = await assertSucceeds(getDocs(query(
      remindersCol(bob), where('scope', '==', 'personal'), where('ownerUid', '==', BOB),
    )));
    if (mine.size !== 1 || mine.docs[0].id !== 'personal-bob') throw new Error('expected only Bob\'s personal reminder');
  });

  it('rejects an unfiltered query and any query for the partner\'s personal reminders', async () => {
    const bob = dbFor(BOB);
    await assertFails(getDocs(remindersCol(bob)));
    await assertFails(getDocs(query(remindersCol(bob), where('scope', '==', 'personal'))));
    await assertFails(getDocs(query(
      remindersCol(bob), where('scope', '==', 'personal'), where('ownerUid', '==', ALICE),
    )));
  });
});

describe('updating reminders', () => {
  beforeEach(async () => {
    await seed('shared1', ALICE, 'shared');
    await seed('personal-alice', ALICE, 'personal');
  });

  it('lets either partner edit and complete a shared reminder', async () => {
    await assertSucceeds(updateDoc(reminderRef(dbFor(BOB), 'shared1'), {
      title: 'Pay rent today', updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(reminderRef(dbFor(ALICE), 'shared1'), {
      completed: true, completedAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
  });

  it('lets only the owner edit a personal reminder', async () => {
    await assertSucceeds(updateDoc(reminderRef(dbFor(ALICE), 'personal-alice'), {
      title: 'Mine', updatedAt: serverTimestamp(),
    }));
    await assertFails(updateDoc(reminderRef(dbFor(BOB), 'personal-alice'), {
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
      await assertFails(updateDoc(reminderRef(db, 'shared1'), { ...change, updatedAt: serverTimestamp() }));
    }
  });

  it('requires updatedAt to be the server time', async () => {
    const db = dbFor(ALICE);
    await assertFails(updateDoc(reminderRef(db, 'shared1'), { title: 'x' }));
    await assertFails(updateDoc(reminderRef(db, 'shared1'), { title: 'x', updatedAt: Timestamp.fromMillis(0) }));
  });

  it('validates edited values and blocks non-members', async () => {
    await assertFails(updateDoc(reminderRef(dbFor(ALICE), 'shared1'), { title: '', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(reminderRef(dbFor(ALICE), 'shared1'), { recurrenceInterval: 0, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(reminderRef(dbFor(CAROL), 'shared1'), { title: 'x', updatedAt: serverTimestamp() }));
  });

  it('fails (rather than re-creating) when editing a reminder that was already deleted', async () => {
    await deleteDoc(reminderRef(dbFor(ALICE), 'shared1'));
    await assertFails(updateDoc(reminderRef(dbFor(BOB), 'shared1'), { title: 'late edit', updatedAt: serverTimestamp() }));
  });
});

describe('deleting reminders', () => {
  beforeEach(async () => {
    await seed('shared1', ALICE, 'shared');
    await seed('personal-alice', ALICE, 'personal');
  });

  it('lets either partner delete a shared reminder', async () => {
    await assertSucceeds(deleteDoc(reminderRef(dbFor(BOB), 'shared1')));
  });

  it('lets only the owner delete a personal reminder', async () => {
    await assertFails(deleteDoc(reminderRef(dbFor(BOB), 'personal-alice')));
    await assertSucceeds(deleteDoc(reminderRef(dbFor(ALICE), 'personal-alice')));
  });

  it('denies non-members', async () => {
    await assertFails(deleteDoc(reminderRef(dbFor(CAROL), 'shared1')));
  });
});
