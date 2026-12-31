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
const SOLO = 'solo-couple';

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
    // A space with one member only: there is nobody to ask.
    await setDoc(doc(db, 'couples', SOLO), {
      createdBy: CAROL, memberIds: [CAROL], memberCount: 1, createdAt: Timestamp.now(),
    });
    await setDoc(doc(db, 'couples', COUPLE, 'reminders', 'r1'), {
      title: 'Shared', scope: 'shared', ownerUid: ALICE, createdBy: ALICE,
    });
    await setDoc(doc(db, 'couples', COUPLE, 'reminders', 'mine'), {
      title: 'Mine', scope: 'personal', ownerUid: ALICE, createdBy: ALICE,
    });
    await setDoc(doc(db, 'couples', SOLO, 'reminders', 'r1'), {
      title: 'Solo', scope: 'shared', ownerUid: CAROL, createdBy: CAROL,
    });
  });
});

const dbFor = (uid) => env.authenticatedContext(uid).firestore();
const reqRef = (db, id, couple = COUPLE) => doc(db, 'couples', couple, 'deleteRequests', id);
const reminderRef = (db, id, couple = COUPLE) => doc(db, 'couples', couple, 'reminders', id);

function request(uid, overrides = {}) {
  return {
    kind: 'reminders',
    itemId: 'r1',
    title: 'Shared',
    requestedBy: uid,
    createdAt: serverTimestamp(),
    ...overrides,
  };
}

describe('asking to delete', () => {
  it('lets a member ask in their own name for something that exists', async () => {
    await assertSucceeds(setDoc(reqRef(dbFor(ALICE), 'reminders_r1'), request(ALICE)));
  });

  it('refuses a request in the partner\'s name, for a missing item, or with a wrong id', async () => {
    await assertFails(setDoc(reqRef(dbFor(ALICE), 'reminders_r1'), request(BOB)));
    await assertFails(setDoc(reqRef(dbFor(ALICE), 'reminders_ghost'), request(ALICE, { itemId: 'ghost' })));
    await assertFails(setDoc(reqRef(dbFor(ALICE), 'wrong-id'), request(ALICE)));
  });

  it('refuses unknown kinds, extra fields, bad titles and client-made times', async () => {
    await assertFails(setDoc(reqRef(dbFor(ALICE), 'users_r1'), request(ALICE, { kind: 'users' })));
    await assertFails(setDoc(reqRef(dbFor(ALICE), 'reminders_r1'), request(ALICE, { extra: 1 })));
    await assertFails(setDoc(reqRef(dbFor(ALICE), 'reminders_r1'), request(ALICE, { title: '' })));
    await assertFails(setDoc(reqRef(dbFor(ALICE), 'reminders_r1'), request(ALICE, { title: 'x'.repeat(121) })));
    await assertFails(setDoc(reqRef(dbFor(ALICE), 'reminders_r1'), request(ALICE, { createdAt: Timestamp.now() })));
  });

  it('keeps outsiders out and requests unchangeable', async () => {
    await assertFails(setDoc(reqRef(dbFor(CAROL), 'reminders_r1'), request(CAROL)));
    await askToDelete(env, COUPLE, 'reminders', 'r1', ALICE);
    await assertFails(getDoc(reqRef(dbFor(CAROL), 'reminders_r1')));
    await assertFails(updateDoc(reqRef(dbFor(ALICE), 'reminders_r1'), { title: 'changed' }));
    await assertFails(deleteDoc(reqRef(dbFor(CAROL), 'reminders_r1')));
  });

  it('lets both partners read a request', async () => {
    await askToDelete(env, COUPLE, 'reminders', 'r1', ALICE);
    await assertSucceeds(getDoc(reqRef(dbFor(ALICE), 'reminders_r1')));
    await assertSucceeds(getDoc(reqRef(dbFor(BOB), 'reminders_r1')));
  });
});

describe('answering a request', () => {
  beforeEach(async () => {
    await askToDelete(env, COUPLE, 'reminders', 'r1', ALICE);
  });

  it('lets the asker cancel and the other partner decline', async () => {
    await assertSucceeds(deleteDoc(reqRef(dbFor(ALICE), 'reminders_r1')));
    await askToDelete(env, COUPLE, 'reminders', 'r1', ALICE);
    await assertSucceeds(deleteDoc(reqRef(dbFor(BOB), 'reminders_r1')));
  });

  it('after declining, the item can no longer be deleted', async () => {
    await deleteDoc(reqRef(dbFor(BOB), 'reminders_r1'));
    await assertFails(deleteDoc(reminderRef(dbFor(BOB), 'r1')));
  });

  it('lets the other partner approve (delete the item, then the request) but not the asker', async () => {
    await assertFails(deleteDoc(reminderRef(dbFor(ALICE), 'r1')));
    await assertSucceeds(deleteDoc(reminderRef(dbFor(BOB), 'r1')));
    await assertSucceeds(deleteDoc(reqRef(dbFor(BOB), 'reminders_r1')));
  });

  it('applies to the item it names only', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(reminderRef(ctx.firestore(), 'r2'), { title: 'Other', scope: 'shared', ownerUid: ALICE, createdBy: ALICE });
    });
    await assertFails(deleteDoc(reminderRef(dbFor(BOB), 'r2')));
  });

  it('is not an approval for a different kind with the same id', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), 'couples', COUPLE, 'bucketItems', 'r1'), {
        title: 'Same id', scope: 'shared', ownerUid: ALICE, createdBy: ALICE,
      });
    });
    await assertFails(deleteDoc(doc(dbFor(BOB), 'couples', COUPLE, 'bucketItems', 'r1')));
  });
});

describe('when nobody needs to be asked', () => {
  it('lets a person alone in the space delete a shared item', async () => {
    await assertSucceeds(deleteDoc(reminderRef(dbFor(CAROL), 'r1', SOLO)));
  });

  it('never asks for approval to delete a "just me" item (only the owner can anyway)', async () => {
    await assertFails(deleteDoc(reminderRef(dbFor(BOB), 'mine')));
    await assertSucceeds(deleteDoc(reminderRef(dbFor(ALICE), 'mine')));
  });
});
