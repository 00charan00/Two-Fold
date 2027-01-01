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
const patRef = (db, id) => doc(db, 'couples', COUPLE, 'officePatterns', id);
const exRef = (db, id) => doc(db, 'couples', COUPLE, 'officeExceptions', id);
const holRef = (db, id) => doc(db, 'couples', COUPLE, 'holidays', id);
const leaveRef = (db, id) => doc(db, 'couples', COUPLE, 'leaves', id);
const col = (db, name) => collection(db, 'couples', COUPLE, name);
const allowRef = (db, id) => doc(db, 'couples', COUPLE, 'leaveAllowances', id);

/** A valid yearly leave allowance exactly as the app writes it (amounts are hundredths of a day). */
function allowance(uid, year = 2027, overrides = {}) {
  const earned = {};
  for (let m = 1; m <= 12; m++) earned[`earned${String(m).padStart(2, '0')}`] = 0;
  return {
    uid, year, onAnnual: true, onCasual: true, onSick: true, onBereavement: false, onEarned: false,
    annual: 1800, casual: 800, sick: 1200, bereavement: 0, ...earned,
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

function pattern(overrides = {}) {
  return {
    mon: 'office', tue: 'office', wed: 'home', thu: 'office', fri: 'home', sat: 'off', sun: 'off',
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

function exception(uid, date = '2027-03-10', overrides = {}) {
  return { uid, date, mode: 'home', note: 'plumber', updatedAt: serverTimestamp(), ...overrides };
}

const exId = (uid, date = '2027-03-10') => `${uid}_${date}`;

function holiday(uid, overrides = {}) {
  return {
    date: '2027-03-22', name: 'Holi', createdBy: uid, createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    ...overrides,
  };
}

function leave(uid, overrides = {}) {
  return {
    uid, startDate: '2027-04-05', endDate: '2027-04-09', kind: 'annual', note: 'Trip',
    createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    ...overrides,
  };
}

async function seed(refFn, id, data) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(refFn(ctx.firestore(), id), data);
  });
}

const seedTs = { createdAt: Timestamp.now(), updatedAt: Timestamp.now() };

// ------------------------------------------------------------------------------------------ patterns

describe('the removed usual week (officePatterns)', () => {
  it('can no longer be written or read by anyone', async () => {
    await assertFails(setDoc(patRef(dbFor(ALICE), ALICE), pattern()));
    await seed(patRef, ALICE, pattern({ updatedAt: Timestamp.now() }));
    await assertFails(getDoc(patRef(dbFor(ALICE), ALICE)));
    await assertFails(getDoc(patRef(dbFor(BOB), ALICE)));
    await assertFails(getDocs(col(dbFor(ALICE), 'officePatterns')));
    await assertFails(updateDoc(patRef(dbFor(ALICE), ALICE), { fri: 'office', updatedAt: serverTimestamp() }));
  });

  it('lets the owner delete their old document (and a missing one), nobody else', async () => {
    await seed(patRef, ALICE, pattern({ updatedAt: Timestamp.now() }));
    await assertFails(deleteDoc(patRef(dbFor(BOB), ALICE)));
    await assertFails(deleteDoc(patRef(dbFor(CAROL), ALICE)));
    await assertSucceeds(deleteDoc(patRef(dbFor(ALICE), ALICE)));
    await assertSucceeds(deleteDoc(patRef(dbFor(ALICE), ALICE))); // already gone: still fine
    await assertFails(deleteDoc(patRef(dbFor(CAROL), CAROL)));
  });
});

// ---------------------------------------------------------------------------------------- exceptions

describe('one-day exceptions', () => {
  it('lets a person create, edit and delete their own, with the id <uid>_<date>', async () => {
    await assertSucceeds(setDoc(exRef(dbFor(ALICE), exId(ALICE)), exception(ALICE)));
    await assertSucceeds(updateDoc(exRef(dbFor(ALICE), exId(ALICE)), { mode: 'office', note: '', updatedAt: serverTimestamp() }));
    await assertSucceeds(deleteDoc(exRef(dbFor(ALICE), exId(ALICE))));
  });

  it('lets the partner read it but not change it', async () => {
    await seed(exRef, exId(ALICE), exception(ALICE, '2027-03-10', { updatedAt: Timestamp.now() }));
    await assertSucceeds(getDoc(exRef(dbFor(BOB), exId(ALICE))));
    await assertFails(updateDoc(exRef(dbFor(BOB), exId(ALICE)), { mode: 'off', updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(exRef(dbFor(BOB), exId(ALICE))));
  });

  it('does not let someone create an exception for the partner', async () => {
    await assertFails(setDoc(exRef(dbFor(ALICE), exId(BOB)), exception(BOB)));
  });

  it('requires the id to match uid and date (one exception per person per day)', async () => {
    await assertFails(setDoc(exRef(dbFor(ALICE), 'random-id'), exception(ALICE)));
    await assertFails(setDoc(exRef(dbFor(ALICE), exId(ALICE, '2027-03-11')), exception(ALICE, '2027-03-10')));
  });

  it('rejects a bad mode, a bad date, a long note and extra fields', async () => {
    await assertFails(setDoc(exRef(dbFor(ALICE), exId(ALICE)), exception(ALICE, '2027-03-10', { mode: 'leave' })));
    await assertFails(setDoc(exRef(dbFor(ALICE), exId(ALICE, '2027-13-40')), exception(ALICE, '2027-13-40')));
    await assertFails(setDoc(exRef(dbFor(ALICE), exId(ALICE)), exception(ALICE, '2027-03-10', { note: 'x'.repeat(201) })));
    await assertSucceeds(setDoc(exRef(dbFor(ALICE), exId(ALICE)), exception(ALICE, '2027-03-10', { note: 'x'.repeat(200) })));
    await assertFails(setDoc(exRef(dbFor(ALICE), exId(ALICE, '2027-03-12')), exception(ALICE, '2027-03-12', { extra: 1 })));
  });

  it('keeps uid and date immutable on update', async () => {
    await seed(exRef, exId(ALICE), exception(ALICE, '2027-03-10', { updatedAt: Timestamp.now() }));
    await assertFails(updateDoc(exRef(dbFor(ALICE), exId(ALICE)), { date: '2027-03-11', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(exRef(dbFor(ALICE), exId(ALICE)), { uid: BOB, updatedAt: serverTimestamp() }));
  });

  it('keeps outsiders out', async () => {
    await seed(exRef, exId(ALICE), exception(ALICE, '2027-03-10', { updatedAt: Timestamp.now() }));
    await assertFails(getDoc(exRef(dbFor(CAROL), exId(ALICE))));
  });

  it('lets a member delete an exception that is not there (a harmless no-op), but not an outsider', async () => {
    await assertSucceeds(deleteDoc(exRef(dbFor(ALICE), exId(ALICE, '2027-05-05'))));
    await assertFails(deleteDoc(exRef(dbFor(CAROL), exId(ALICE, '2027-05-05'))));
  });
});

// ------------------------------------------------------------------------------------------ holidays

describe('holidays', () => {
  // The two of you work at different offices, so a holiday belongs to the person who added it.
  it('lets a person add, edit and delete their own holiday', async () => {
    await assertSucceeds(setDoc(holRef(dbFor(ALICE), 'h1'), holiday(ALICE)));
    await assertSucceeds(updateDoc(holRef(dbFor(ALICE), 'h1'), { name: 'Holi (day 2)', updatedAt: serverTimestamp() }));
    await assertSucceeds(deleteDoc(holRef(dbFor(ALICE), 'h1'))); // no partner approval: it is not shared
  });

  it('lets the partner read a holiday but not edit or delete it', async () => {
    await seed(holRef, 'h1', holiday(ALICE, seedTs));
    await assertSucceeds(getDoc(holRef(dbFor(BOB), 'h1')));
    await assertSucceeds(getDocs(col(dbFor(BOB), 'holidays')));
    await assertFails(updateDoc(holRef(dbFor(BOB), 'h1'), { name: 'Mine now', updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(holRef(dbFor(BOB), 'h1')));
    // a delete request from the partner does not open it up either
    await askToDelete(env, COUPLE, 'holidays', 'h1', ALICE);
    await assertFails(deleteDoc(holRef(dbFor(BOB), 'h1')));
  });

  it('lets each partner have holidays on the same day without affecting the other', async () => {
    await assertSucceeds(setDoc(holRef(dbFor(ALICE), 'h1'), holiday(ALICE)));
    await assertSucceeds(setDoc(holRef(dbFor(BOB), 'h2'), holiday(BOB, { name: 'Ugadi' })));
    await assertFails(deleteDoc(holRef(dbFor(BOB), 'h1')));
    await assertSucceeds(deleteDoc(holRef(dbFor(BOB), 'h2')));
  });

  it('lets a member delete a holiday that is not there (a harmless no-op), but not an outsider', async () => {
    await assertSucceeds(deleteDoc(holRef(dbFor(ALICE), 'missing')));
    await assertFails(deleteDoc(holRef(dbFor(CAROL), 'missing')));
  });

  it('requires createdBy to be the signer and server times', async () => {
    await assertFails(setDoc(holRef(dbFor(ALICE), 'h1'), holiday(BOB)));
    await assertFails(setDoc(holRef(dbFor(ALICE), 'h1'), holiday(ALICE, { createdAt: Timestamp.fromMillis(5) })));
  });

  it('validates name and date', async () => {
    await assertFails(setDoc(holRef(dbFor(ALICE), 'h1'), holiday(ALICE, { name: '' })));
    await assertFails(setDoc(holRef(dbFor(ALICE), 'h1'), holiday(ALICE, { name: 'x'.repeat(61) })));
    await assertSucceeds(setDoc(holRef(dbFor(ALICE), 'h2'), holiday(ALICE, { name: 'x'.repeat(60) })));
    await assertFails(setDoc(holRef(dbFor(ALICE), 'h3'), holiday(ALICE, { date: '22-03-2027' })));
    await assertFails(setDoc(holRef(dbFor(ALICE), 'h4'), holiday(ALICE, { extra: true })));
  });

  it('keeps createdBy and createdAt immutable', async () => {
    await seed(holRef, 'h1', holiday(ALICE, seedTs));
    await assertFails(updateDoc(holRef(dbFor(BOB), 'h1'), { createdBy: BOB, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(holRef(dbFor(ALICE), 'h1'), { createdBy: BOB, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(holRef(dbFor(ALICE), 'h1'), { createdAt: Timestamp.fromMillis(1), updatedAt: serverTimestamp() }));
  });

  it('keeps outsiders out', async () => {
    await seed(holRef, 'h1', holiday(ALICE, seedTs));
    await assertFails(getDoc(holRef(dbFor(CAROL), 'h1')));
    await assertFails(setDoc(holRef(dbFor(CAROL), 'h2'), holiday(CAROL)));
    await assertFails(deleteDoc(holRef(dbFor(CAROL), 'h1')));
  });
});

// --------------------------------------------------------------------------------------------- leave

describe('leave', () => {
  it('lets a person create, edit and delete their own leave', async () => {
    await assertSucceeds(setDoc(leaveRef(dbFor(ALICE), 'l1'), leave(ALICE)));
    await assertSucceeds(updateDoc(leaveRef(dbFor(ALICE), 'l1'), { endDate: '2027-04-12', kind: 'sick', updatedAt: serverTimestamp() }));
    await assertSucceeds(deleteDoc(leaveRef(dbFor(ALICE), 'l1')));
  });

  it('lets the partner read it but not write it', async () => {
    await seed(leaveRef, 'l1', leave(ALICE, seedTs));
    await assertSucceeds(getDoc(leaveRef(dbFor(BOB), 'l1')));
    await assertSucceeds(getDocs(col(dbFor(BOB), 'leaves')));
    await assertFails(updateDoc(leaveRef(dbFor(BOB), 'l1'), { note: 'mine now', updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(leaveRef(dbFor(BOB), 'l1')));
  });

  it('does not let someone create leave for the partner', async () => {
    await assertFails(setDoc(leaveRef(dbFor(ALICE), 'l1'), leave(BOB)));
  });

  it('accepts a single-day block and rejects an end before the start', async () => {
    await assertSucceeds(setDoc(leaveRef(dbFor(ALICE), 'l1'), leave(ALICE, { startDate: '2027-04-05', endDate: '2027-04-05' })));
    await assertFails(setDoc(leaveRef(dbFor(ALICE), 'l2'), leave(ALICE, { startDate: '2027-04-05', endDate: '2027-04-04' })));
  });

  it('compares dates across a year change correctly', async () => {
    await assertSucceeds(setDoc(leaveRef(dbFor(ALICE), 'l1'), leave(ALICE, { startDate: '2026-12-28', endDate: '2027-01-03' })));
    await assertFails(setDoc(leaveRef(dbFor(ALICE), 'l2'), leave(ALICE, { startDate: '2027-01-03', endDate: '2026-12-28' })));
  });

  it('rejects an unknown kind, a bad date, a long note and extra fields', async () => {
    await assertFails(setDoc(leaveRef(dbFor(ALICE), 'l1'), leave(ALICE, { kind: 'holiday' })));
    await assertFails(setDoc(leaveRef(dbFor(ALICE), 'l2'), leave(ALICE, { startDate: 'tomorrow' })));
    await assertFails(setDoc(leaveRef(dbFor(ALICE), 'l3'), leave(ALICE, { note: 'x'.repeat(201) })));
    await assertSucceeds(setDoc(leaveRef(dbFor(ALICE), 'l4'), leave(ALICE, { note: 'x'.repeat(200) })));
    await assertFails(setDoc(leaveRef(dbFor(ALICE), 'l5'), leave(ALICE, { extra: 1 })));
  });

  it('keeps uid and createdAt immutable, and requires a fresh updatedAt', async () => {
    await seed(leaveRef, 'l1', leave(ALICE, seedTs));
    await assertFails(updateDoc(leaveRef(dbFor(ALICE), 'l1'), { uid: BOB, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(leaveRef(dbFor(ALICE), 'l1'), { createdAt: Timestamp.fromMillis(1), updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(leaveRef(dbFor(ALICE), 'l1'), { note: 'x', updatedAt: Timestamp.fromMillis(1) }));
  });

  it('lets a member delete leave that is not there (a harmless no-op), but not an outsider', async () => {
    await assertSucceeds(deleteDoc(leaveRef(dbFor(ALICE), 'missing')));
    await assertFails(deleteDoc(leaveRef(dbFor(CAROL), 'missing')));
  });

  it('keeps outsiders out', async () => {
    await seed(leaveRef, 'l1', leave(ALICE, seedTs));
    await assertFails(getDoc(leaveRef(dbFor(CAROL), 'l1')));
    await assertFails(getDocs(col(dbFor(CAROL), 'leaves')));
    await assertFails(setDoc(leaveRef(dbFor(CAROL), 'l2'), leave(CAROL)));
  });

  it('accepts casual leave, and a custom name on an "other" leave', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(leaveRef(db, 'c1'), leave(ALICE, { kind: 'casual', typeName: '' })));
    await assertSucceeds(setDoc(leaveRef(db, 'c2'), leave(ALICE, { startDate: '2027-05-05', endDate: '2027-05-06', kind: 'other', typeName: 'Study leave' })));
    await assertSucceeds(setDoc(leaveRef(db, 'c3'), leave(ALICE, { startDate: '2027-06-05', endDate: '2027-06-06', kind: 'other', typeName: 'x'.repeat(30) })));
  });

  it('rejects a custom name that is too long or not text', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(leaveRef(db, 'a'), leave(ALICE, { kind: 'other', typeName: 'x'.repeat(31) })));
    await assertFails(setDoc(leaveRef(db, 'b'), leave(ALICE, { kind: 'other', typeName: 5 })));
    await assertFails(setDoc(leaveRef(db, 'c'), leave(ALICE, { kind: 'other', typeName: null })));
  });

  it('lets the owner rename an "other" leave, and edit leave saved before custom names existed', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(leaveRef(ctx.firestore(), 'old'), {
        uid: ALICE, startDate: '2027-04-05', endDate: '2027-04-09', kind: 'other', note: '',
        createdAt: Timestamp.now(), updatedAt: Timestamp.now(),
      });
    });
    await assertSucceeds(updateDoc(leaveRef(dbFor(ALICE), 'old'), { note: 'now noted', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(leaveRef(dbFor(ALICE), 'old'), { typeName: 'Maternity', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(leaveRef(dbFor(BOB), 'old'), { typeName: 'Mine now', updatedAt: serverTimestamp() }));
  });

  it('accepts bereavement and earned leave', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(leaveRef(db, 'b1'), leave(ALICE, { kind: 'bereavement' })));
    await assertSucceeds(setDoc(leaveRef(db, 'e1'), leave(ALICE, { startDate: '2027-05-05', endDate: '2027-05-06', kind: 'earned' })));
    await assertFails(setDoc(leaveRef(db, 'x1'), leave(ALICE, { startDate: '2027-06-05', endDate: '2027-06-06', kind: 'maternity' })));
  });

  it('accepts a half day only when it is a single day', async () => {
    const db = dbFor(ALICE);
    const oneDay = { startDate: '2027-04-05', endDate: '2027-04-05' };
    await assertSucceeds(setDoc(leaveRef(db, 'h1'), leave(ALICE, { ...oneDay, part: 'first' })));
    await assertSucceeds(setDoc(leaveRef(db, 'h2'), leave(ALICE, { ...oneDay, part: 'second' })));
    await assertSucceeds(setDoc(leaveRef(db, 'h3'), leave(ALICE, { part: 'full' }))); // a whole block is fine
    await assertFails(setDoc(leaveRef(db, 'h4'), leave(ALICE, { part: 'first' }))); // five days cannot be a half day
    await assertFails(setDoc(leaveRef(db, 'h5'), leave(ALICE, { ...oneDay, part: 'third' })));
    await assertFails(setDoc(leaveRef(db, 'h6'), leave(ALICE, { ...oneDay, part: 1 })));
  });

  it('lets the owner turn an older single-day leave into a half day, but not the partner', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(leaveRef(ctx.firestore(), 'old1'), {
        uid: ALICE, startDate: '2027-04-05', endDate: '2027-04-05', kind: 'annual', note: '',
        createdAt: Timestamp.now(), updatedAt: Timestamp.now(),
      });
    });
    await assertFails(updateDoc(leaveRef(dbFor(BOB), 'old1'), { part: 'first', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(leaveRef(dbFor(ALICE), 'old1'), { part: 'first', updatedAt: serverTimestamp() }));
    // ...and stretching it to several days while it is a half day is refused.
    await assertFails(updateDoc(leaveRef(dbFor(ALICE), 'old1'), { endDate: '2027-04-08', updatedAt: serverTimestamp() }));
  });
});

// ------------------------------------------------------------------------------------ quarter schedules

const schedRef = (db, id) => doc(db, 'couples', COUPLE, 'officeSchedules', id);

/** A valid schedule exactly as the app writes it (weeks are seven letters, Monday first: o office, h home, x off). */
function schedule(uid, startDate = '2027-04-01', overrides = {}) {
  return {
    uid, startDate, endDate: '2027-06-30', repeat: 2, anchor: 0,
    w1: 'oooohxx', w2: 'ooxhhxx', w3: 'xxxxxxx', w4: 'xxxxxxx',
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

describe('quarter schedules', () => {
  it('lets a person create their own schedule, and the partner read it', async () => {
    await assertSucceeds(setDoc(schedRef(dbFor(ALICE), 'alice_2027-04-01'), schedule(ALICE)));
    await assertSucceeds(getDoc(schedRef(dbFor(BOB), 'alice_2027-04-01')));
    await assertSucceeds(getDocs(col(dbFor(BOB), 'officeSchedules')));
  });

  it('requires the id to be uid_startDate, for the signer', async () => {
    await assertFails(setDoc(schedRef(dbFor(ALICE), 'alice_2027-07-01'), schedule(ALICE, '2027-04-01')));
    await assertFails(setDoc(schedRef(dbFor(ALICE), 'bob_2027-04-01'), schedule(BOB, '2027-04-01')));
    await assertFails(setDoc(schedRef(dbFor(ALICE), 'alice_2027-04-01'), schedule(BOB, '2027-04-01')));
    await assertSucceeds(setDoc(schedRef(dbFor(BOB), 'bob_2027-04-01'), schedule(BOB, '2027-04-01')));
  });

  it('accepts one to four weeks and an anchor inside the repeat', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(schedRef(db, 'alice_2027-04-01'), schedule(ALICE, '2027-04-01', { repeat: 1, anchor: 0 })));
    await assertSucceeds(setDoc(schedRef(db, 'alice_2027-05-03'), schedule(ALICE, '2027-05-03', { repeat: 4, anchor: 3 })));
    for (const [i, bad] of [{ repeat: 0 }, { repeat: 5 }, { repeat: 2, anchor: 2 }, { anchor: -1 }, { repeat: 1.5 }, { repeat: '2' }].entries()) {
      await assertFails(setDoc(schedRef(db, `alice_2028-0${i + 1}-01`), schedule(ALICE, `2028-0${i + 1}-01`, bad)));
    }
  });

  it('requires an end date that is a real date and not before the start', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(schedRef(db, 'alice_2027-04-01'), schedule(ALICE, '2027-04-01', { endDate: '2027-04-01' }))); // one day
    await assertFails(setDoc(schedRef(db, 'alice_2027-05-01'), schedule(ALICE, '2027-05-01', { endDate: '2027-04-30' })));
    await assertFails(setDoc(schedRef(db, 'alice_2027-06-01'), schedule(ALICE, '2027-06-01', { endDate: '30-06-2027' })));
    await assertFails(setDoc(schedRef(db, 'alice_2027-07-01'), schedule(ALICE, '2027-07-01', { endDate: 20270930 })));
    await assertFails(setDoc(schedRef(db, 'alice_2027-08-01'), schedule(ALICE, '2027-08-01', { endDate: null })));
  });

  it('still lets a schedule saved before end dates existed be read and edited', async () => {
    const { endDate, ...legacy } = schedule(ALICE, '2027-01-04', { updatedAt: Timestamp.now() });
    await seed(schedRef, 'alice_2027-01-04', legacy);
    await assertSucceeds(getDoc(schedRef(dbFor(BOB), 'alice_2027-01-04')));
    await assertSucceeds(updateDoc(schedRef(dbFor(ALICE), 'alice_2027-01-04'), { anchor: 1, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(schedRef(dbFor(ALICE), 'alice_2027-01-04'), { endDate: '2027-03-31', updatedAt: serverTimestamp() }));
  });

  it('requires every week to be exactly seven of the letters o, h and x', async () => {
    const db = dbFor(ALICE);
    for (const [i, bad] of [{ w1: 'ooooo' }, { w2: 'oooooxxx' }, { w3: 'ooooozz' }, { w4: 'OOOOOXX' }, { w1: 5 }, { w2: null }].entries()) {
      await assertFails(setDoc(schedRef(db, `alice_2028-0${i + 1}-01`), schedule(ALICE, `2028-0${i + 1}-01`, bad)));
    }
  });

  it('rejects a bad date, unknown and missing fields, and a client time', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(schedRef(db, 'alice_1-4-2027'), schedule(ALICE, '1-4-2027')));
    await assertFails(setDoc(schedRef(db, 'alice_2027-04-01'), schedule(ALICE, '2027-04-01', { extra: 1 })));
    await assertFails(setDoc(schedRef(db, 'alice_2027-04-01'), schedule(ALICE, '2027-04-01', { updatedAt: Timestamp.now() })));
    const { w4, ...missing } = schedule(ALICE);
    await assertFails(setDoc(schedRef(db, 'alice_2027-04-01'), missing));
  });

  it('lets the owner change the weeks, and nobody else; who and when never change', async () => {
    await seed(schedRef, 'alice_2027-04-01', schedule(ALICE, '2027-04-01', { updatedAt: Timestamp.now() }));
    await assertSucceeds(updateDoc(schedRef(dbFor(ALICE), 'alice_2027-04-01'), { w2: 'oooxxxx', anchor: 1, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(schedRef(dbFor(ALICE), 'alice_2027-04-01'), { endDate: '2027-06-15', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(schedRef(dbFor(ALICE), 'alice_2027-04-01'), { endDate: '2027-03-31', updatedAt: serverTimestamp() })); // before the start
    await assertFails(updateDoc(schedRef(dbFor(BOB), 'alice_2027-04-01'), { w2: 'oooxxxx', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(schedRef(dbFor(CAROL), 'alice_2027-04-01'), { w2: 'oooxxxx', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(schedRef(dbFor(ALICE), 'alice_2027-04-01'), { uid: BOB, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(schedRef(dbFor(ALICE), 'alice_2027-04-01'), { startDate: '2027-07-01', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(schedRef(dbFor(ALICE), 'alice_2027-04-01'), { w2: 'oooxxxx', updatedAt: Timestamp.now() }));
  });

  it('lets the owner delete it (or a missing one), not the partner or an outsider', async () => {
    await seed(schedRef, 'alice_2027-04-01', schedule(ALICE, '2027-04-01', { updatedAt: Timestamp.now() }));
    await assertFails(deleteDoc(schedRef(dbFor(BOB), 'alice_2027-04-01')));
    await assertFails(deleteDoc(schedRef(dbFor(CAROL), 'alice_2027-04-01')));
    await assertSucceeds(deleteDoc(schedRef(dbFor(ALICE), 'alice_2027-04-01')));
    await assertSucceeds(deleteDoc(schedRef(dbFor(ALICE), 'alice_2099-01-01')));
    await assertFails(deleteDoc(schedRef(dbFor(CAROL), 'alice_2099-01-01')));
  });

  it('keeps outsiders out', async () => {
    await seed(schedRef, 'alice_2027-04-01', schedule(ALICE, '2027-04-01', { updatedAt: Timestamp.now() }));
    await assertFails(getDoc(schedRef(dbFor(CAROL), 'alice_2027-04-01')));
    await assertFails(getDocs(col(dbFor(CAROL), 'officeSchedules')));
    await assertFails(setDoc(schedRef(dbFor(CAROL), 'carol_2027-04-01'), schedule(CAROL, '2027-04-01')));
  });
});

// -------------------------------------------------------------------------------------- leave allowances

describe('leave allowances', () => {
  it('lets a person create their own allowance for a year, and the partner read it', async () => {
    await assertSucceeds(setDoc(allowRef(dbFor(ALICE), 'alice_2027'), allowance(ALICE)));
    await assertSucceeds(getDoc(allowRef(dbFor(BOB), 'alice_2027')));
    await assertSucceeds(getDocs(col(dbFor(BOB), 'leaveAllowances')));
  });

  it('requires the id to be uid_year, for the signer', async () => {
    await assertFails(setDoc(allowRef(dbFor(ALICE), 'alice_2028'), allowance(ALICE, 2027)));
    await assertFails(setDoc(allowRef(dbFor(ALICE), 'bob_2027'), allowance(BOB, 2027)));
    await assertFails(setDoc(allowRef(dbFor(ALICE), 'alice_2027'), allowance(BOB, 2027)));
    await assertSucceeds(setDoc(allowRef(dbFor(BOB), 'bob_2027'), allowance(BOB, 2027)));
  });

  it('accepts whole hundredths up to 999.99 days and rejects anything else', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(allowRef(db, 'alice_2027'), allowance(ALICE, 2027, { annual: 1250, earned03: 125, sick: 99999 })));
    for (const bad of [{ annual: -1 }, { annual: 100000 }, { annual: 12.5 }, { annual: '12' }, { earned07: -100 }, { earned12: 100000 }, { casual: null }]) {
      await assertFails(setDoc(allowRef(db, 'alice_2028'), allowance(ALICE, 2028, bad)));
    }
  });

  it('rejects unknown, missing and badly typed fields, and a client time', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(allowRef(db, 'alice_2027'), allowance(ALICE, 2027, { extra: 1 })));
    await assertFails(setDoc(allowRef(db, 'alice_2027'), allowance(ALICE, 2027, { onEarned: 'yes' })));
    await assertFails(setDoc(allowRef(db, 'alice_2027'), allowance(ALICE, 2027, { year: 1999 })));
    await assertFails(setDoc(allowRef(db, 'alice_2027'), allowance(ALICE, 2027, { updatedAt: Timestamp.now() })));
    const { sick, ...missing } = allowance(ALICE, 2027);
    await assertFails(setDoc(allowRef(db, 'alice_2027'), missing));
  });

  it('lets the owner change it, and nobody else', async () => {
    await seed(allowRef, 'alice_2027', allowance(ALICE, 2027, { updatedAt: Timestamp.now() }));
    await assertSucceeds(updateDoc(allowRef(dbFor(ALICE), 'alice_2027'), { annual: 2000, earned03: 150, onEarned: true, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(allowRef(dbFor(BOB), 'alice_2027'), { annual: 2000, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(allowRef(dbFor(CAROL), 'alice_2027'), { annual: 2000, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(allowRef(dbFor(ALICE), 'alice_2027'), { uid: BOB, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(allowRef(dbFor(ALICE), 'alice_2027'), { year: 2028, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(allowRef(dbFor(ALICE), 'alice_2027'), { annual: 2000, updatedAt: Timestamp.now() }));
  });

  it('lets the owner delete it (or a missing one), not the partner or an outsider', async () => {
    await seed(allowRef, 'alice_2027', allowance(ALICE, 2027, { updatedAt: Timestamp.now() }));
    await assertFails(deleteDoc(allowRef(dbFor(BOB), 'alice_2027')));
    await assertFails(deleteDoc(allowRef(dbFor(CAROL), 'alice_2027')));
    await assertSucceeds(deleteDoc(allowRef(dbFor(ALICE), 'alice_2027')));
    await assertSucceeds(deleteDoc(allowRef(dbFor(ALICE), 'alice_2099')));
    await assertFails(deleteDoc(allowRef(dbFor(CAROL), 'alice_2099')));
  });

  it('keeps outsiders out', async () => {
    await seed(allowRef, 'alice_2027', allowance(ALICE, 2027, { updatedAt: Timestamp.now() }));
    await assertFails(getDoc(allowRef(dbFor(CAROL), 'alice_2027')));
    await assertFails(getDocs(col(dbFor(CAROL), 'leaveAllowances')));
    await assertFails(setDoc(allowRef(dbFor(CAROL), 'carol_2027'), allowance(CAROL, 2027)));
  });
});
