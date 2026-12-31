import { readFileSync } from 'node:fs';
import { after, before, beforeEach, describe, it } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import {
  arrayUnion,
  deleteField,
  doc,
  getDoc,
  increment,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  writeBatch,
} from 'firebase/firestore';

// The "About you" profile: gender (GIRL or BOY, set once, then locked), birthday and commitment date on the private
// users document, and the gender copied to the shared members document so the partner's phone knows it.

const ALICE = 'alice';
const BOB = 'bob';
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
const userDoc = (uid) => doc(dbFor(uid), 'users', uid);
const memberDoc = (uid, as = uid) => doc(dbFor(as), 'couples', COUPLE, 'members', uid);

const createProfile = (uid, extra = {}) =>
  setDoc(userDoc(uid), { displayName: uid, coupleId: null, createdAt: serverTimestamp(), ...extra });

/** Creator batch, like FirestoreCoupleRepository.createCouple: the member document may carry the user's gender. */
function createCoupleBatch(uid, memberExtra = {}) {
  const db = dbFor(uid);
  const batch = writeBatch(db);
  batch.set(doc(db, 'couples', COUPLE), {
    createdBy: uid,
    memberIds: [uid],
    memberCount: 1,
    createdAt: serverTimestamp(),
  });
  batch.set(doc(db, 'couples', COUPLE, 'members', uid), { displayName: uid, joinedAt: serverTimestamp(), ...memberExtra });
  batch.update(doc(db, 'users', uid), { coupleId: COUPLE });
  return batch;
}

async function seedInvite(uid) {
  await setDoc(doc(dbFor(uid), 'invites', CODE), {
    coupleId: COUPLE,
    createdBy: uid,
    createdAt: serverTimestamp(),
    expiresAt: Timestamp.fromMillis(Date.now() + 24 * HOUR),
    used: false,
    usedBy: null,
  });
}

function joinBatch(uid, memberExtra = {}) {
  const db = dbFor(uid);
  const batch = writeBatch(db);
  batch.update(doc(db, 'invites', CODE), { used: true, usedBy: uid });
  batch.update(doc(db, 'couples', COUPLE), { memberIds: arrayUnion(uid), memberCount: increment(1) });
  batch.set(doc(db, 'couples', COUPLE, 'members', uid), {
    displayName: uid,
    joinedAt: serverTimestamp(),
    inviteCode: CODE,
    ...memberExtra,
  });
  batch.update(doc(db, 'users', uid), { coupleId: COUPLE });
  return batch;
}

describe('creating a profile with "About you" fields', () => {
  it('accepts gender, birthday and commitment date together or alone', async () => {
    await assertSucceeds(createProfile(ALICE, { gender: 'GIRL', birthday: '1998-04-12', commitmentDate: '2023-12-31' }));
    await assertSucceeds(createProfile(BOB, { gender: 'BOY' }));
    await assertSucceeds(createProfile('carol'));
  });

  it('rejects a gender other than GIRL or BOY, in any spelling', async () => {
    for (const g of ['girl', 'OTHER', '', 'MALE', 1, null]) {
      await assertFails(createProfile(ALICE, { gender: g }));
    }
  });

  it('rejects dates that are not YYYY-MM-DD text', async () => {
    for (const d of ['12/04/1998', '1998-13-01', '1998-00-10', '1998-04-32', '98-04-12', 19980412, null]) {
      await assertFails(createProfile(ALICE, { birthday: d }));
      await assertFails(createProfile(ALICE, { commitmentDate: d }));
    }
  });

  it('rejects unknown extra fields', async () => {
    await assertFails(createProfile(ALICE, { isAdmin: true }));
  });
});

describe('changing the profile later', () => {
  it('lets existing users (no gender yet) set it once', async () => {
    await assertSucceeds(createProfile(ALICE));
    await assertSucceeds(updateDoc(userDoc(ALICE), { gender: 'GIRL', birthday: '1998-04-12', commitmentDate: '2023-12-31' }));
  });

  it('locks gender after it is set: no change, no removal, no re-setting the same value away and back', async () => {
    await assertSucceeds(createProfile(ALICE, { gender: 'GIRL' }));
    await assertFails(updateDoc(userDoc(ALICE), { gender: 'BOY' }));
    await assertFails(updateDoc(userDoc(ALICE), { gender: deleteField() }));
    // writing the same value is not a change, so it is harmless
    await assertSucceeds(updateDoc(userDoc(ALICE), { gender: 'GIRL' }));
    await assertFails(updateDoc(userDoc(ALICE), { gender: 'boy' }));
  });

  it('lets the birthday and commitment date be corrected, but only to valid days', async () => {
    await assertSucceeds(createProfile(ALICE, { gender: 'GIRL', birthday: '1998-04-12' }));
    await assertSucceeds(updateDoc(userDoc(ALICE), { birthday: '1998-04-13', commitmentDate: '2024-01-01' }));
    await assertFails(updateDoc(userDoc(ALICE), { birthday: 'yesterday' }));
    await assertFails(updateDoc(userDoc(ALICE), { commitmentDate: '2024-1-1' }));
  });

  it('keeps the profile private to its owner', async () => {
    await assertSucceeds(createProfile(ALICE, { gender: 'GIRL' }));
    await assertFails(getDoc(doc(dbFor(BOB), 'users', ALICE)));
    await assertFails(updateDoc(doc(dbFor(BOB), 'users', ALICE), { gender: 'BOY' }));
  });
});

describe('the shared member record carries the gender', () => {
  it('lets a creator publish the gender their own profile has', async () => {
    await assertSucceeds(createProfile(ALICE, { gender: 'GIRL' }));
    await assertSucceeds(createCoupleBatch(ALICE, { gender: 'GIRL' }).commit());
    const snap = await assertSucceeds(getDoc(memberDoc(ALICE)));
    if (snap.data().gender !== 'GIRL') throw new Error('gender missing on member');
  });

  it('rejects a member gender that differs from the profile, or that the profile does not have', async () => {
    await assertSucceeds(createProfile(ALICE, { gender: 'GIRL' }));
    await assertFails(createCoupleBatch(ALICE, { gender: 'BOY' }).commit());
    await assertSucceeds(createProfile(BOB));
    await assertFails(createCoupleBatch(BOB, { gender: 'BOY' }).commit());
    await assertFails(createCoupleBatch(ALICE, { gender: 'girl' }).commit());
  });

  it('still allows a member without a gender (existing users)', async () => {
    await assertSucceeds(createProfile(ALICE));
    await assertSucceeds(createCoupleBatch(ALICE).commit());
  });

  it('lets a joiner publish their gender, and the partner can read it', async () => {
    await assertSucceeds(createProfile(ALICE));
    await assertSucceeds(createCoupleBatch(ALICE).commit());
    await assertSucceeds(seedInvite(ALICE));
    await assertSucceeds(createProfile(BOB, { gender: 'BOY' }));
    await assertSucceeds(joinBatch(BOB, { gender: 'BOY' }).commit());
    const snap = await assertSucceeds(getDoc(memberDoc(BOB, ALICE)));
    if (snap.data().gender !== 'BOY') throw new Error('partner cannot see the gender');
  });

  it('rejects a joiner whose member gender does not match their profile', async () => {
    await assertSucceeds(createProfile(ALICE));
    await assertSucceeds(createCoupleBatch(ALICE).commit());
    await assertSucceeds(seedInvite(ALICE));
    await assertSucceeds(createProfile(BOB, { gender: 'BOY' }));
    await assertFails(joinBatch(BOB, { gender: 'GIRL' }).commit());
  });

  it('lets an existing member set the gender once, in step with their profile', async () => {
    await assertSucceeds(createProfile(ALICE));
    await assertSucceeds(createCoupleBatch(ALICE).commit());
    const db = dbFor(ALICE);
    const batch = writeBatch(db);
    batch.update(doc(db, 'users', ALICE), { gender: 'GIRL', birthday: '1998-04-12' });
    batch.update(doc(db, 'couples', COUPLE, 'members', ALICE), { gender: 'GIRL' });
    await assertSucceeds(batch.commit());
    // locked now, on both documents
    await assertFails(updateDoc(memberDoc(ALICE), { gender: 'BOY' }));
    await assertFails(updateDoc(memberDoc(ALICE), { gender: deleteField() }));
    await assertFails(updateDoc(userDoc(ALICE), { gender: 'BOY' }));
  });

  it('rejects publishing a member gender the profile does not have, or one that disagrees', async () => {
    await assertSucceeds(createProfile(ALICE));
    await assertSucceeds(createCoupleBatch(ALICE).commit());
    await assertFails(updateDoc(memberDoc(ALICE), { gender: 'GIRL' })); // profile has none
    await assertSucceeds(updateDoc(userDoc(ALICE), { gender: 'GIRL' }));
    await assertFails(updateDoc(memberDoc(ALICE), { gender: 'BOY' })); // disagrees with the profile
    await assertSucceeds(updateDoc(memberDoc(ALICE), { gender: 'GIRL' }));
  });

  it('never lets the partner write someone else\'s member gender', async () => {
    await assertSucceeds(createProfile(ALICE));
    await assertSucceeds(createCoupleBatch(ALICE).commit());
    await assertSucceeds(seedInvite(ALICE));
    await assertSucceeds(createProfile(BOB, { gender: 'BOY' }));
    await assertSucceeds(joinBatch(BOB, { gender: 'BOY' }).commit());
    await assertFails(updateDoc(memberDoc(ALICE, BOB), { gender: 'GIRL' }));
    await assertFails(updateDoc(memberDoc(BOB, ALICE), { gender: 'GIRL' }));
  });
});
