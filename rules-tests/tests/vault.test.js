import { readFileSync } from 'node:fs';
import { after, before, beforeEach, describe, it } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { Timestamp, deleteDoc, doc, getDoc, getDocs, collection, serverTimestamp, setDoc, updateDoc } from 'firebase/firestore';
import { askToDelete } from './deleteHelpers.js';

// The password vault. Everything private is encrypted on the phone, so the rules only check shape, size and who may
// write. Both partners read everything; only the owner writes an entry; deleting needs the partner's approval.

const ALICE = 'alice';
const BOB = 'bob';
const CAROL = 'carol';
const COUPLE = 'couple1';
const CIPHER = 'A'.repeat(120);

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
    await setDoc(doc(db, 'couples', COUPLE, 'members', ALICE), { displayName: 'Alice', joinedAt: Timestamp.now(), gender: 'GIRL' });
    await setDoc(doc(db, 'couples', COUPLE, 'members', BOB), { displayName: 'Bob', joinedAt: Timestamp.now(), gender: 'BOY' });
  });
});

const dbFor = (uid) => env.authenticatedContext(uid).firestore();
const ref = (db, col, id) => doc(db, 'couples', COUPLE, col, id);
const stamps = () => ({ createdAt: serverTimestamp(), updatedAt: serverTimestamp() });

const entry = (uid, o = {}) => ({ ownerUid: uid, keyId: 'key-abc123', cipher: CIPHER, ...stamps(), ...o });
const meta = (uid, o = {}) => ({
  keyId: 'key-abc123', wrappedKey: 'W'.repeat(60), salt: 'S'.repeat(24), iv: 'I'.repeat(16), iterations: 210000,
  createdBy: uid, ...stamps(), ...o,
});

async function seed(col, id, data) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(ref(ctx.firestore(), col, id), { ...data, createdAt: Timestamp.now(), updatedAt: Timestamp.now() });
  });
}

describe('vault meta (the locked vault key)', () => {
  it('lets a member create it once, with the fixed id main', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'vaultMeta', 'main'), meta(ALICE)));
  });

  it('refuses another id, a different creator, or a bad shape', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(ref(db, 'vaultMeta', 'other'), meta(ALICE)));
    await assertFails(setDoc(ref(db, 'vaultMeta', 'main'), meta(BOB)));
    await assertFails(setDoc(ref(db, 'vaultMeta', 'main'), meta(ALICE, { iterations: 5 })));
    await assertFails(setDoc(ref(db, 'vaultMeta', 'main'), meta(ALICE, { extra: 'x' })));
    await assertFails(setDoc(ref(db, 'vaultMeta', 'main'), { ...meta(ALICE), createdAt: Timestamp.now() }));
  });

  it('lets a stranger do nothing', async () => {
    await assertFails(setDoc(ref(dbFor(CAROL), 'vaultMeta', 'main'), meta(CAROL)));
    await seed('vaultMeta', 'main', meta(ALICE, { createdAt: Timestamp.now(), updatedAt: Timestamp.now() }));
    await assertFails(getDoc(ref(dbFor(CAROL), 'vaultMeta', 'main')));
  });

  it('lets both partners read it', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'vaultMeta', 'main'), meta(ALICE)));
    await assertSucceeds(getDoc(ref(dbFor(BOB), 'vaultMeta', 'main')));
  });

  it('lets either partner re-lock the same key with a new passphrase', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'vaultMeta', 'main'), meta(ALICE)));
    await assertSucceeds(updateDoc(ref(dbFor(BOB), 'vaultMeta', 'main'), {
      wrappedKey: 'N'.repeat(60), salt: 'T'.repeat(24), iv: 'J'.repeat(16), iterations: 210000, updatedAt: serverTimestamp(),
    }));
  });

  it('never lets the key id change, so the vault cannot be replaced by another key', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'vaultMeta', 'main'), meta(ALICE)));
    await assertFails(updateDoc(ref(dbFor(BOB), 'vaultMeta', 'main'), { keyId: 'key-evil99', updatedAt: serverTimestamp() }));
    // A second "set up" with a new key, as a racing phone would do, is an update of the existing document and is refused.
    await assertFails(setDoc(ref(dbFor(BOB), 'vaultMeta', 'main'), meta(BOB, { keyId: 'key-other22' })));
  });

  it('can never be deleted', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'vaultMeta', 'main'), meta(ALICE)));
    await assertFails(deleteDoc(ref(dbFor(ALICE), 'vaultMeta', 'main')));
  });
});

describe('vault entries', () => {
  it('lets the owner create and change an entry', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(ref(db, 'vaultEntries', 'e1'), entry(ALICE)));
    await assertSucceeds(updateDoc(ref(db, 'vaultEntries', 'e1'), { cipher: 'B'.repeat(150), updatedAt: serverTimestamp() }));
  });

  it('lets both partners read every entry', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'vaultEntries', 'e1'), entry(ALICE)));
    await assertSucceeds(getDoc(ref(dbFor(BOB), 'vaultEntries', 'e1')));
    await assertSucceeds(getDocs(collection(dbFor(BOB), 'couples', COUPLE, 'vaultEntries')));
  });

  it('refuses a stranger any access', async () => {
    await seed('vaultEntries', 'e1', entry(ALICE, { createdAt: Timestamp.now(), updatedAt: Timestamp.now() }));
    const db = dbFor(CAROL);
    await assertFails(getDoc(ref(db, 'vaultEntries', 'e1')));
    await assertFails(getDocs(collection(db, 'couples', COUPLE, 'vaultEntries')));
    await assertFails(setDoc(ref(db, 'vaultEntries', 'e2'), entry(CAROL)));
  });

  it('refuses the partner creating an entry in the owner\'s name, or editing one', async () => {
    await assertFails(setDoc(ref(dbFor(BOB), 'vaultEntries', 'e1'), entry(ALICE)));
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'vaultEntries', 'e2'), entry(ALICE)));
    await assertFails(updateDoc(ref(dbFor(BOB), 'vaultEntries', 'e2'), { cipher: 'C'.repeat(150), updatedAt: serverTimestamp() }));
  });

  it('never lets the owner change who owns it', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'vaultEntries', 'e1'), entry(ALICE)));
    await assertFails(updateDoc(ref(dbFor(ALICE), 'vaultEntries', 'e1'), { ownerUid: BOB, updatedAt: serverTimestamp() }));
  });

  it('refuses a bad shape: missing, extra or oversized fields', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(ref(db, 'vaultEntries', 'a'), { ownerUid: ALICE, keyId: 'key-abc123', ...stamps() }));
    await assertFails(setDoc(ref(db, 'vaultEntries', 'b'), entry(ALICE, { password: 'plain text!' })));
    await assertFails(setDoc(ref(db, 'vaultEntries', 'c'), entry(ALICE, { cipher: 'A'.repeat(3001) })));
    await assertFails(setDoc(ref(db, 'vaultEntries', 'd'), entry(ALICE, { cipher: 12345 })));
    await assertFails(setDoc(ref(db, 'vaultEntries', 'f'), entry(ALICE, { cipher: 'tiny' })));
  });

  it('refuses a client-chosen timestamp', async () => {
    await assertFails(setDoc(ref(dbFor(ALICE), 'vaultEntries', 'e1'), entry(ALICE, { createdAt: Timestamp.now(), updatedAt: Timestamp.now() })));
  });
});

describe('deleting an entry needs the partner\'s approval', () => {
  beforeEach(async () => {
    await seed('vaultEntries', 'e1', entry(ALICE, { createdAt: Timestamp.now(), updatedAt: Timestamp.now() }));
  });

  it('refuses the owner deleting straight away while a partner exists', async () => {
    await assertFails(deleteDoc(ref(dbFor(ALICE), 'vaultEntries', 'e1')));
  });

  it('lets the owner ask, and then the partner approves by deleting', async () => {
    const owner = dbFor(ALICE);
    await assertSucceeds(setDoc(doc(owner, 'couples', COUPLE, 'deleteRequests', 'vaultEntries_e1'), {
      kind: 'vaultEntries', itemId: 'e1', title: 'Saved login', requestedBy: ALICE, createdAt: serverTimestamp(),
    }));
    // Still not deletable by the owner herself: she is the one who asked.
    await assertFails(deleteDoc(ref(owner, 'vaultEntries', 'e1')));
    await assertSucceeds(deleteDoc(ref(dbFor(BOB), 'vaultEntries', 'e1')));
  });

  it('lets the partner delete only while the owner\'s request exists', async () => {
    await assertFails(deleteDoc(ref(dbFor(BOB), 'vaultEntries', 'e1')));
    await askToDelete(env, COUPLE, 'vaultEntries', 'e1', ALICE);
    await assertSucceeds(deleteDoc(ref(dbFor(BOB), 'vaultEntries', 'e1')));
  });

  it('lets the owner delete her own entry when she is alone in the space', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), 'couples', COUPLE), {
        createdBy: ALICE, memberIds: [ALICE], memberCount: 1, createdAt: Timestamp.now(),
      });
    });
    await assertSucceeds(deleteDoc(ref(dbFor(ALICE), 'vaultEntries', 'e1')));
  });

  it('treats deleting something already gone as harmless', async () => {
    await assertSucceeds(deleteDoc(ref(dbFor(BOB), 'vaultEntries', 'gone')));
  });
});
