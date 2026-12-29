import { readFileSync } from 'node:fs';
import { after, before, beforeEach, describe, it } from 'node:test';
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import {
  Timestamp,
  arrayUnion,
  collection,
  doc,
  getDoc,
  getDocs,
  increment,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
} from 'firebase/firestore';

const ALICE = 'alice';
const BOB = 'bob';
const CAROL = 'carol';
const COUPLE = 'couple1';
const CODE = 'ABCDEFGHJK';
const HOUR = 3600 * 1000;

let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-twofold',
    firestore: { rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8') },
  });
});

after(async () => env.cleanup());
beforeEach(async () => env.clearFirestore());

const dbFor = (uid) => env.authenticatedContext(uid).firestore();
const anonDb = () => env.unauthenticatedContext().firestore();

// ---- operations, mirroring FirestoreCoupleRepository ----------------------------------------

const createProfile = (uid, name = uid) =>
  setDoc(doc(dbFor(uid), 'users', uid), { displayName: name, coupleId: null, createdAt: serverTimestamp() });

function createCoupleBatch(db, uid, coupleId = COUPLE, overrides = {}) {
  const batch = writeBatch(db);
  batch.set(doc(db, 'couples', coupleId), {
    createdBy: uid,
    memberIds: [uid],
    memberCount: 1,
    createdAt: serverTimestamp(),
    ...overrides,
  });
  batch.set(doc(db, 'couples', coupleId, 'members', uid), { displayName: uid, joinedAt: serverTimestamp() });
  batch.update(doc(db, 'users', uid), { coupleId });
  return batch;
}

const createInviteDoc = (db, uid, code = CODE, overrides = {}) =>
  setDoc(doc(db, 'invites', code), {
    coupleId: COUPLE,
    createdBy: uid,
    createdAt: serverTimestamp(),
    expiresAt: Timestamp.fromMillis(Date.now() + 24 * HOUR),
    used: false,
    usedBy: null,
    ...overrides,
  });

function joinBatch(db, uid, code = CODE, coupleId = COUPLE) {
  const batch = writeBatch(db);
  batch.update(doc(db, 'invites', code), { used: true, usedBy: uid });
  batch.update(doc(db, 'couples', coupleId), { memberIds: arrayUnion(uid), memberCount: increment(1) });
  batch.set(doc(db, 'couples', coupleId, 'members', uid), {
    displayName: uid,
    joinedAt: serverTimestamp(),
    inviteCode: code,
  });
  batch.update(doc(db, 'users', uid), { coupleId });
  return batch;
}

/** Alice has a one-member space with a valid invite. */
async function seedAliceWithInvite() {
  await assertSucceeds(createProfile(ALICE));
  await assertSucceeds(createCoupleBatch(dbFor(ALICE), ALICE).commit());
  await assertSucceeds(createInviteDoc(dbFor(ALICE), ALICE));
}

/** Alice and Bob are fully paired (using the real rules path). */
async function seedPaired() {
  await seedAliceWithInvite();
  await assertSucceeds(createProfile(BOB));
  await assertSucceeds(joinBatch(dbFor(BOB), BOB).commit());
}

// ---- tests ----------------------------------------------------------------------------------

describe('authentication', () => {
  it('denies unauthenticated access to every collection', async () => {
    await seedPaired();
    const db = anonDb();
    await assertFails(getDoc(doc(db, 'users', ALICE)));
    await assertFails(getDoc(doc(db, 'couples', COUPLE)));
    await assertFails(getDoc(doc(db, 'couples', COUPLE, 'members', ALICE)));
    await assertFails(getDoc(doc(db, 'invites', CODE)));
    await assertFails(setDoc(doc(db, 'users', 'x'), { displayName: 'x', coupleId: null, createdAt: serverTimestamp() }));
  });

  it('denies documents outside the known schema', async () => {
    await assertFails(setDoc(doc(dbFor(ALICE), 'secrets', 's1'), { a: 1 }));
  });
});

describe('user profiles', () => {
  it('lets a user create and read only their own profile', async () => {
    await assertSucceeds(createProfile(ALICE));
    await assertSucceeds(getDoc(doc(dbFor(ALICE), 'users', ALICE)));
    await assertFails(getDoc(doc(dbFor(BOB), 'users', ALICE)));
    await assertFails(
      setDoc(doc(dbFor(BOB), 'users', ALICE), { displayName: 'x', coupleId: null, createdAt: serverTimestamp() }),
    );
  });

  it('rejects a profile created already linked to a couple, or with extra/invalid fields', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(doc(db, 'users', ALICE), { displayName: 'A', coupleId: COUPLE, createdAt: serverTimestamp() }));
    await assertFails(setDoc(doc(db, 'users', ALICE), { displayName: '', coupleId: null, createdAt: serverTimestamp() }));
    await assertFails(setDoc(doc(db, 'users', ALICE), { displayName: 'A', coupleId: null, createdAt: serverTimestamp(), admin: true }));
  });

  it('blocks a user from pointing their profile at someone else\'s couple', async () => {
    await seedAliceWithInvite();
    await createProfile(CAROL);
    await assertFails(updateDoc(doc(dbFor(CAROL), 'users', CAROL), { coupleId: COUPLE }));
  });
});

describe('creating a couple space', () => {
  it('lets a user create a space they are the only member of', async () => {
    await createProfile(ALICE);
    await assertSucceeds(createCoupleBatch(dbFor(ALICE), ALICE).commit());
  });

  it('rejects spaces that start with two members or a forged creator', async () => {
    await createProfile(ALICE);
    await assertFails(createCoupleBatch(dbFor(ALICE), ALICE, COUPLE, { memberIds: [ALICE, BOB], memberCount: 2 }).commit());
    await assertFails(createCoupleBatch(dbFor(ALICE), ALICE, COUPLE, { createdBy: BOB }).commit());
  });

  it('prevents a user who is already in a couple from creating another', async () => {
    await seedAliceWithInvite();
    await assertFails(createCoupleBatch(dbFor(ALICE), ALICE, 'couple2').commit());
  });
});

describe('reading couple data', () => {
  it('allows members and denies outsiders', async () => {
    await seedPaired();
    await createProfile(CAROL);
    for (const uid of [ALICE, BOB]) {
      await assertSucceeds(getDoc(doc(dbFor(uid), 'couples', COUPLE)));
      await assertSucceeds(getDocs(collection(dbFor(uid), 'couples', COUPLE, 'members')));
    }
    await assertFails(getDoc(doc(dbFor(CAROL), 'couples', COUPLE)));
    await assertFails(getDocs(collection(dbFor(CAROL), 'couples', COUPLE, 'members')));
  });
});

describe('invites', () => {
  beforeEach(async () => {
    await createProfile(ALICE);
    await assertSucceeds(createCoupleBatch(dbFor(ALICE), ALICE).commit());
  });

  it('lets a member create a well-formed invite', async () => {
    await assertSucceeds(createInviteDoc(dbFor(ALICE), ALICE));
  });

  it('rejects invites from non-members', async () => {
    await createProfile(CAROL);
    await assertFails(createInviteDoc(dbFor(CAROL), CAROL));
  });

  it('rejects malformed codes, excessive lifetimes, past expiry and pre-used invites', async () => {
    const db = dbFor(ALICE);
    await assertFails(createInviteDoc(db, ALICE, 'SHORT'));
    await assertFails(createInviteDoc(db, ALICE, 'ABCDEFGHIJ')); // contains forbidden 'I'
    await assertFails(createInviteDoc(db, ALICE, CODE, { expiresAt: Timestamp.fromMillis(Date.now() + 72 * HOUR) }));
    await assertFails(createInviteDoc(db, ALICE, CODE, { expiresAt: Timestamp.fromMillis(Date.now() - HOUR) }));
    await assertFails(createInviteDoc(db, ALICE, CODE, { used: true }));
    await assertFails(createInviteDoc(db, ALICE, CODE, { createdBy: BOB }));
  });

  it('lets any signed-in user fetch an invite by ID but not enumerate invites', async () => {
    await createInviteDoc(dbFor(ALICE), ALICE);
    await createProfile(BOB);
    await assertSucceeds(getDoc(doc(dbFor(BOB), 'invites', CODE)));
    await assertFails(getDocs(collection(dbFor(BOB), 'invites')));
    await assertFails(getDocs(query(collection(dbFor(BOB), 'invites'), where('createdBy', '==', ALICE))));
    await assertSucceeds(getDocs(query(collection(dbFor(ALICE), 'invites'), where('createdBy', '==', ALICE))));
  });

  it('only lets the creator revoke an invite', async () => {
    await createInviteDoc(dbFor(ALICE), ALICE);
    await createProfile(BOB);
    await assertFails(setDoc(doc(dbFor(BOB), 'invites', CODE), { used: true }, { merge: true }));
    const { deleteDoc } = await import('firebase/firestore');
    await assertFails(deleteDoc(doc(dbFor(BOB), 'invites', CODE)));
    await assertSucceeds(deleteDoc(doc(dbFor(ALICE), 'invites', CODE)));
  });
});

describe('joining', () => {
  it('lets a second partner join with a valid code, after which both are members', async () => {
    await seedPaired();
    for (const uid of [ALICE, BOB]) {
      const snap = await assertSucceeds(getDoc(doc(dbFor(uid), 'couples', COUPLE)));
      const data = snap.data();
      if (data.memberCount !== 2 || data.memberIds.length !== 2) throw new Error('expected two members');
    }
  });

  it('prevents a third person from joining a full space', async () => {
    await seedPaired();
    await createProfile(CAROL);
    // Reusing the consumed code:
    await assertFails(joinBatch(dbFor(CAROL), CAROL).commit());
    // A fresh code cannot be issued once the space is full:
    await assertFails(createInviteDoc(dbFor(ALICE), ALICE, 'KMNPQRSTUV'));
  });

  it('prevents code reuse even when a different space is targeted', async () => {
    await seedPaired();
    await createProfile(CAROL);
    const db = dbFor(CAROL);
    const batch = writeBatch(db);
    batch.update(doc(db, 'invites', CODE), { used: true, usedBy: CAROL });
    await assertFails(batch.commit());
  });

  it('rejects an expired invite', async () => {
    await createProfile(ALICE);
    await assertSucceeds(createCoupleBatch(dbFor(ALICE), ALICE).commit());
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), 'invites', CODE), {
        coupleId: COUPLE,
        createdBy: ALICE,
        createdAt: Timestamp.now(),
        expiresAt: Timestamp.fromMillis(Date.now() - HOUR),
        used: false,
        usedBy: null,
      });
    });
    await createProfile(BOB);
    await assertFails(joinBatch(dbFor(BOB), BOB).commit());
  });

  it('rejects a join that does not consume the invite', async () => {
    await seedAliceWithInvite();
    await createProfile(BOB);
    const db = dbFor(BOB);
    const batch = writeBatch(db);
    batch.update(doc(db, 'couples', COUPLE), { memberIds: arrayUnion(BOB), memberCount: increment(1) });
    batch.set(doc(db, 'couples', COUPLE, 'members', BOB), {
      displayName: BOB, joinedAt: serverTimestamp(), inviteCode: CODE,
    });
    batch.update(doc(db, 'users', BOB), { coupleId: COUPLE });
    await assertFails(batch.commit());
  });

  it('rejects a join that forges the member list (removing the creator or adding a third uid)', async () => {
    await seedAliceWithInvite();
    await createProfile(BOB);
    const db = dbFor(BOB);
    const forged = (memberIds) => {
      const batch = writeBatch(db);
      batch.update(doc(db, 'invites', CODE), { used: true, usedBy: BOB });
      batch.update(doc(db, 'couples', COUPLE), { memberIds, memberCount: 2 });
      batch.set(doc(db, 'couples', COUPLE, 'members', BOB), { displayName: BOB, joinedAt: serverTimestamp(), inviteCode: CODE });
      batch.update(doc(db, 'users', BOB), { coupleId: COUPLE });
      return batch.commit();
    };
    await assertFails(forged([BOB]));
    await assertFails(forged([ALICE, BOB, CAROL]));
  });

  it('rejects a join using a code for a different space than the one being modified', async () => {
    await seedAliceWithInvite();
    await createProfile(BOB);
    await createProfile(CAROL);
    await assertSucceeds(createCoupleBatch(dbFor(CAROL), CAROL, 'couple2').commit());
    // Bob tries to join Carol's space while consuming Alice's invite.
    await assertFails(joinBatch(dbFor(BOB), BOB, CODE, 'couple2').commit());
  });

  it('prevents the creator from joining their own space again', async () => {
    await seedAliceWithInvite();
    await assertFails(joinBatch(dbFor(ALICE), ALICE).commit());
  });

  it('prevents a user who already belongs to a couple from joining another', async () => {
    await seedPaired();
    // Carol creates her own space and invite; Bob (already paired) tries to join it.
    await createProfile(CAROL);
    await assertSucceeds(createCoupleBatch(dbFor(CAROL), CAROL, 'couple2').commit());
    await assertSucceeds(createInviteDoc(dbFor(CAROL), CAROL, 'KMNPQRSTUV', { coupleId: 'couple2' }));
    await assertFails(joinBatch(dbFor(BOB), BOB, 'KMNPQRSTUV', 'couple2').commit());
  });
});

describe('members after pairing', () => {
  it('lets a member rename themselves but not others, and nothing else may change', async () => {
    await seedPaired();
    const aliceDb = dbFor(ALICE);
    await assertSucceeds(updateDoc(doc(aliceDb, 'couples', COUPLE, 'members', ALICE), { displayName: 'Alice A.' }));
    await assertFails(updateDoc(doc(aliceDb, 'couples', COUPLE, 'members', BOB), { displayName: 'Hacked' }));
    await assertFails(updateDoc(doc(aliceDb, 'couples', COUPLE, 'members', ALICE), { joinedAt: serverTimestamp() }));
  });

  it('forbids changing membership, deleting the couple, or deleting members', async () => {
    await seedPaired();
    const { deleteDoc } = await import('firebase/firestore');
    const db = dbFor(ALICE);
    await assertFails(updateDoc(doc(db, 'couples', COUPLE), { memberIds: [ALICE] }));
    await assertFails(updateDoc(doc(db, 'couples', COUPLE), { memberCount: 1 }));
    await assertFails(deleteDoc(doc(db, 'couples', COUPLE)));
    await assertFails(deleteDoc(doc(db, 'couples', COUPLE, 'members', BOB)));
  });
});
