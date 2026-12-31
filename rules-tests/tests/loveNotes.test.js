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
const ref = (db, author) => doc(db, 'couples', COUPLE, 'loveNotes', author);

function note(overrides = {}) {
  return {
    text: 'Have a lovely day',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    heartedAt: null,
    ...overrides,
  };
}

async function seed(author, overrides = {}) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(ref(ctx.firestore(), author), note({ createdAt: Timestamp.now(), updatedAt: Timestamp.now(), ...overrides }));
  });
}

describe('writing love notes', () => {
  it('a member writes their own note', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), ALICE), note()));
  });

  it('nobody writes a note in someone else\'s name; a non-member cannot write at all', async () => {
    await assertFails(setDoc(ref(dbFor(ALICE), BOB), note()));
    await assertFails(setDoc(ref(dbFor(CAROL), CAROL), note()));
  });

  it('rejects empty or over-long text, a client time, a pre-set heart and unknown fields', async () => {
    for (const overrides of [
      { text: '' }, { text: 'x'.repeat(281) }, { createdAt: Timestamp.now() }, { heartedAt: serverTimestamp() }, { mood: 'happy' },
    ]) {
      await assertFails(setDoc(ref(dbFor(ALICE), ALICE), note(overrides)));
    }
    await assertSucceeds(setDoc(ref(dbFor(ALICE), ALICE), note({ text: 'x'.repeat(280) })));
  });

  it('the writer changes the text, which clears the heart', async () => {
    await seed(ALICE, { heartedAt: Timestamp.now() });
    await assertSucceeds(updateDoc(ref(dbFor(ALICE), ALICE), { text: 'Miss you', updatedAt: serverTimestamp(), heartedAt: null }));
  });

  it('the writer cannot keep the heart, change the creation time or skip the server time', async () => {
    await seed(ALICE, { heartedAt: Timestamp.now() });
    await assertFails(updateDoc(ref(dbFor(ALICE), ALICE), { text: 'Miss you', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref(dbFor(ALICE), ALICE), { createdAt: serverTimestamp(), updatedAt: serverTimestamp(), heartedAt: null }));
    await assertFails(updateDoc(ref(dbFor(ALICE), ALICE), { text: 'x', updatedAt: Timestamp.now(), heartedAt: null }));
  });
});

describe('reading, hearting and removing love notes', () => {
  it('both partners read; a non-member cannot', async () => {
    await seed(ALICE);
    await assertSucceeds(getDoc(ref(dbFor(BOB), ALICE)));
    await assertSucceeds(getDoc(ref(dbFor(ALICE), ALICE)));
    await assertFails(getDoc(ref(dbFor(CAROL), ALICE)));
  });

  it('the partner sends a heart back with the server time, and nothing else', async () => {
    await seed(ALICE);
    await assertSucceeds(updateDoc(ref(dbFor(BOB), ALICE), { heartedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref(dbFor(BOB), ALICE), { heartedAt: Timestamp.now() }));
    await assertFails(updateDoc(ref(dbFor(BOB), ALICE), { text: 'changed', heartedAt: serverTimestamp() }));
  });

  it('a non-member cannot heart a note', async () => {
    await seed(ALICE);
    await assertFails(updateDoc(ref(dbFor(CAROL), ALICE), { heartedAt: serverTimestamp() }));
  });

  it('only the writer removes their note', async () => {
    await seed(ALICE);
    await assertFails(deleteDoc(ref(dbFor(BOB), ALICE)));
    await assertFails(deleteDoc(ref(dbFor(CAROL), ALICE)));
    await assertSucceeds(deleteDoc(ref(dbFor(ALICE), ALICE)));
  });
});
