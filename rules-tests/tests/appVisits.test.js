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
const ref = (db, id) => doc(db, 'couples', COUPLE, 'appVisits', id);
const col = (db) => collection(db, 'couples', COUPLE, 'appVisits');

function visit(uid, overrides = {}) {
  return { ownerUid: uid, visitedAt: serverTimestamp(), ...overrides };
}

async function seed(id, uid, overrides = {}) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(ref(ctx.firestore(), id), visit(uid, { visitedAt: Timestamp.now(), ...overrides }));
  });
}

describe('logging an app visit', () => {
  it('a member logs their own visit with the server time', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'v1'), visit(ALICE)));
  });

  it('nobody logs a visit in someone else\'s name; a non-member cannot log at all', async () => {
    await assertFails(setDoc(ref(dbFor(ALICE), 'v1'), visit(BOB)));
    await assertFails(setDoc(ref(dbFor(CAROL), 'v1'), visit(CAROL)));
  });

  it('rejects a client-set time and unknown fields', async () => {
    await assertFails(setDoc(ref(dbFor(ALICE), 'v1'), visit(ALICE, { visitedAt: Timestamp.now() })));
    await assertFails(setDoc(ref(dbFor(ALICE), 'v1'), visit(ALICE, { note: 'hi' })));
  });

  it('a visit is never edited', async () => {
    await seed('v1', ALICE);
    await assertFails(updateDoc(ref(dbFor(ALICE), 'v1'), { ownerUid: BOB }));
  });
});

describe('reading and removing app visits', () => {
  it('both partners read every visit; a non-member cannot', async () => {
    await seed('v1', ALICE);
    await assertSucceeds(getDocs(col(dbFor(BOB))));
    await assertFails(getDocs(col(dbFor(CAROL))));
  });

  it('only the owner deletes their own visit', async () => {
    await seed('v1', ALICE);
    await assertFails(deleteDoc(ref(dbFor(BOB), 'v1')));
    await assertFails(deleteDoc(ref(dbFor(CAROL), 'v1')));
    await assertSucceeds(deleteDoc(ref(dbFor(ALICE), 'v1')));
  });
});
