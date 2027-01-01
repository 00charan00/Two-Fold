import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { after, before, beforeEach, describe, it } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { Timestamp, deleteDoc, deleteField, doc, getDoc, getDocs, collection, serverTimestamp, setDoc, updateDoc } from 'firebase/firestore';

// Periods and health records. Both partners read everything; only the owner writes; periods and the cycle length
// additionally need the writer to be a Girl (on the shared member record). Alice is the girl, Bob the boy.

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
    await setDoc(doc(db, 'couples', COUPLE, 'members', ALICE), { displayName: 'Alice', joinedAt: Timestamp.now(), gender: 'GIRL' });
    await setDoc(doc(db, 'couples', COUPLE, 'members', BOB), { displayName: 'Bob', joinedAt: Timestamp.now(), gender: 'BOY' });
  });
});

const dbFor = (uid) => env.authenticatedContext(uid).firestore();
const ref = (db, col, id) => doc(db, 'couples', COUPLE, col, id);
const stamps = () => ({ createdAt: serverTimestamp(), updatedAt: serverTimestamp() });

const period = (uid, o = {}) => ({
  ownerUid: uid, start: '2026-12-01', end: '2026-12-05', flow: 'MEDIUM', spotting: false, notes: '',
  dailyFlow: { '2026-12-01': 'HEAVY' }, ...stamps(), ...o,
});
const settings = (uid, o = {}) => ({ ownerUid: uid, avgCycleLength: 28, avgPeriodLength: 5, updatedAt: serverTimestamp(), ...o });
const weight = (uid, o = {}) => ({ ownerUid: uid, date: '2026-12-01', kg: 61.5, ...stamps(), ...o });
const height = (uid, o = {}) => ({ ownerUid: uid, date: '2026-12-01', cm: 165, ...stamps(), ...o });
const medication = (uid, o = {}) => ({
  ownerUid: uid, name: 'Vitamin D', dosage: '1 tablet', time: '08:00', startDate: '2026-12-01', endDate: null,
  repeat: 'DAILY', notes: '', ...stamps(), ...o,
});
const log = (uid, medId, date, o = {}) => ({
  ownerUid: uid, medicationId: medId, date, status: 'TAKEN', time: '08:05', ...stamps(), ...o,
});

/** Writes a document as if it had always been there (bypassing the rules). */
async function seed(col, id, data) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(ref(ctx.firestore(), col, id), { ...data, createdAt: Timestamp.now(), updatedAt: Timestamp.now() });
  });
}

describe('periods', () => {
  it('lets the girl create, change and delete her own period', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(ref(db, 'periods', 'p1'), period(ALICE)));
    await assertSucceeds(updateDoc(ref(db, 'periods', 'p1'), { end: '2026-12-06', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(ref(db, 'periods', 'p1'), { dailyFlow: { '2026-12-01': 'HEAVY', '2026-12-02': 'LIGHT' }, updatedAt: serverTimestamp() }));
    await assertSucceeds(deleteDoc(ref(db, 'periods', 'p1')));
  });

  it('accepts a period that is still in progress (end is null)', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'periods', 'open'), period(ALICE, { end: null, dailyFlow: {} })));
  });

  it('refuses the boy writing a period, even in his own name', async () => {
    const db = dbFor(BOB);
    await assertFails(setDoc(ref(db, 'periods', 'p1'), period(BOB)));
    await assertFails(setDoc(ref(db, 'periods', 'p2'), period(ALICE)));
  });

  it('refuses the girl writing a period in the boy\'s name', async () => {
    await assertFails(setDoc(ref(dbFor(ALICE), 'periods', 'p1'), period(BOB)));
  });

  it('refuses a person whose member record has no gender yet', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), 'couples', COUPLE, 'members', ALICE), { displayName: 'Alice', joinedAt: Timestamp.now() });
    });
    await assertFails(setDoc(ref(dbFor(ALICE), 'periods', 'p1'), period(ALICE)));
  });

  it('lets both partners read her periods and nobody else', async () => {
    await seed('periods', 'p1', period(ALICE, { createdAt: undefined, updatedAt: undefined }));
    await assertSucceeds(getDoc(ref(dbFor(ALICE), 'periods', 'p1')));
    await assertSucceeds(getDoc(ref(dbFor(BOB), 'periods', 'p1')));
    await assertSucceeds(getDocs(collection(dbFor(BOB), 'couples', COUPLE, 'periods')));
    await assertFails(getDoc(ref(dbFor(CAROL), 'periods', 'p1')));
    await assertFails(getDocs(collection(dbFor(CAROL), 'couples', COUPLE, 'periods')));
  });

  it('never lets the boy change or delete her periods', async () => {
    await seed('periods', 'p1', period(ALICE, { createdAt: undefined, updatedAt: undefined }));
    const db = dbFor(BOB);
    await assertFails(updateDoc(ref(db, 'periods', 'p1'), { end: '2026-12-09', updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(ref(db, 'periods', 'p1')));
    await assertFails(updateDoc(ref(db, 'periods', 'p1'), { ownerUid: BOB, updatedAt: serverTimestamp() }));
  });

  it('keeps the owner fixed and the times honest', async () => {
    await seed('periods', 'p1', period(ALICE, { createdAt: undefined, updatedAt: undefined }));
    const db = dbFor(ALICE);
    await assertFails(updateDoc(ref(db, 'periods', 'p1'), { ownerUid: BOB, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref(db, 'periods', 'p1'), { end: '2026-12-06', updatedAt: Timestamp.fromMillis(1000) }));
    await assertFails(updateDoc(ref(db, 'periods', 'p1'), { end: '2026-12-06', createdAt: serverTimestamp(), updatedAt: serverTimestamp() }));
    await assertFails(setDoc(ref(db, 'periods', 'p9'), period(ALICE, { createdAt: Timestamp.fromMillis(1000) })));
  });

  it('rejects malformed periods', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { start: '1 Dec 2026' }, { start: '2026-13-01' }, { end: '2026-11-30' }, { end: 'soon' },
      { flow: 'NONE' }, { flow: 'heavy' }, { spotting: 'yes' }, { notes: 'x'.repeat(201) }, { notes: 5 },
      { dailyFlow: 'HEAVY' }, { dailyFlow: Object.fromEntries(Array.from({ length: 15 }, (_, i) => [`2026-12-${String(i + 1).padStart(2, '0')}`, 'LIGHT'])) },
      { isAdmin: true },
    ];
    for (const [i, o] of bad.entries()) await assertFails(setDoc(ref(db, 'periods', `bad${i}`), period(ALICE, o)));
    await assertFails(setDoc(ref(db, 'periods', 'missing'), { ownerUid: ALICE, start: '2026-12-01', ...stamps() }));
  });

  it('treats deleting a period that is already gone as harmless', async () => {
    await assertSucceeds(deleteDoc(ref(dbFor(BOB), 'periods', 'never-existed')));
  });
});

describe('cycle settings (her usual lengths)', () => {
  it('lets the girl write her own and both read it', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'cycleSettings', ALICE), settings(ALICE)));
    await assertSucceeds(updateDoc(ref(dbFor(ALICE), 'cycleSettings', ALICE), { avgCycleLength: 30, updatedAt: serverTimestamp() }));
    await assertSucceeds(getDoc(ref(dbFor(BOB), 'cycleSettings', ALICE)));
    await assertFails(getDoc(ref(dbFor(CAROL), 'cycleSettings', ALICE)));
  });

  it('refuses the boy, and refuses writing under someone else\'s id', async () => {
    await assertFails(setDoc(ref(dbFor(BOB), 'cycleSettings', BOB), settings(BOB)));
    await assertFails(setDoc(ref(dbFor(BOB), 'cycleSettings', ALICE), settings(ALICE)));
    await assertFails(setDoc(ref(dbFor(ALICE), 'cycleSettings', BOB), settings(BOB)));
    await assertFails(setDoc(ref(dbFor(ALICE), 'cycleSettings', ALICE), settings(BOB)));
  });

  it('keeps the lengths in range and whole numbers', async () => {
    const db = dbFor(ALICE);
    for (const o of [{ avgCycleLength: 14 }, { avgCycleLength: 61 }, { avgCycleLength: 28.5 }, { avgPeriodLength: 0 }, { avgPeriodLength: 15 }, { avgPeriodLength: '5' }, { extra: 1 }]) {
      await assertFails(setDoc(ref(db, 'cycleSettings', ALICE), settings(ALICE, o)));
    }
    await assertSucceeds(setDoc(ref(db, 'cycleSettings', ALICE), settings(ALICE, { avgCycleLength: 15, avgPeriodLength: 1 })));
    await assertSucceeds(setDoc(ref(db, 'cycleSettings', ALICE), settings(ALICE, { avgCycleLength: 60, avgPeriodLength: 14 })));
  });
});

describe('cycle settings: her safe-days switch (shown to both)', () => {
  it('lets her write a true or false switch, and lets him read it but not change it', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'cycleSettings', ALICE), settings(ALICE, { safeDays: true })));
    await assertSucceeds(updateDoc(ref(dbFor(ALICE), 'cycleSettings', ALICE), { safeDays: false, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(ref(dbFor(ALICE), 'cycleSettings', ALICE), { safeDays: true, updatedAt: serverTimestamp() }));
    const seen = await assertSucceeds(getDoc(ref(dbFor(BOB), 'cycleSettings', ALICE)));
    assert.equal(seen.data().safeDays, true);
    await assertFails(updateDoc(ref(dbFor(BOB), 'cycleSettings', ALICE), { safeDays: false, updatedAt: serverTimestamp() }));
    await assertFails(getDoc(ref(dbFor(CAROL), 'cycleSettings', ALICE)));
  });

  it('accepts settings without the switch (older ones) and refuses a switch that is not true or false', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'cycleSettings', ALICE), settings(ALICE)));
    for (const safeDays of ['yes', 1, null]) {
      await assertFails(setDoc(ref(dbFor(ALICE), 'cycleSettings', ALICE), settings(ALICE, { safeDays })));
    }
  });
});

describe('weights and heights (each person logs their own)', () => {
  it('lets each partner log their own and read the other\'s', async () => {
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'weights', 'wa'), weight(ALICE)));
    await assertSucceeds(setDoc(ref(dbFor(BOB), 'weights', 'wb'), weight(BOB, { kg: 78 })));
    await assertSucceeds(getDoc(ref(dbFor(BOB), 'weights', 'wa')));
    await assertSucceeds(getDoc(ref(dbFor(ALICE), 'weights', 'wb')));
    await assertFails(getDoc(ref(dbFor(CAROL), 'weights', 'wa')));
    await assertSucceeds(setDoc(ref(dbFor(BOB), 'heights', 'hb'), height(BOB, { cm: 178 })));
    await assertSucceeds(setDoc(ref(dbFor(ALICE), 'heights', 'ha'), height(ALICE)));
  });

  it('refuses writing in the partner\'s name', async () => {
    await assertFails(setDoc(ref(dbFor(BOB), 'weights', 'w1'), weight(ALICE)));
    await assertFails(setDoc(ref(dbFor(ALICE), 'weights', 'w1'), weight(BOB)));
    await assertFails(setDoc(ref(dbFor(BOB), 'heights', 'h1'), height(ALICE)));
  });

  it('never lets one partner change or delete the other\'s records', async () => {
    await seed('weights', 'wa', weight(ALICE, { createdAt: undefined, updatedAt: undefined }));
    await seed('heights', 'ha', height(ALICE, { createdAt: undefined, updatedAt: undefined }));
    const bob = dbFor(BOB);
    await assertFails(updateDoc(ref(bob, 'weights', 'wa'), { kg: 70, updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(ref(bob, 'weights', 'wa')));
    await assertFails(updateDoc(ref(bob, 'weights', 'wa'), { ownerUid: BOB, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref(bob, 'heights', 'ha'), { cm: 150, updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(ref(bob, 'heights', 'ha')));
    const alice = dbFor(ALICE);
    await assertSucceeds(updateDoc(ref(alice, 'weights', 'wa'), { kg: 60, updatedAt: serverTimestamp() }));
    await assertSucceeds(deleteDoc(ref(alice, 'weights', 'wa')));
    await assertSucceeds(deleteDoc(ref(alice, 'heights', 'ha')));
  });

  it('keeps weight and height in a sensible range', async () => {
    const db = dbFor(BOB);
    for (const kg of [19.9, 400.1, -5, '70', null]) await assertFails(setDoc(ref(db, 'weights', 'w'), weight(BOB, { kg })));
    for (const cm of [99, 231, 0, '170']) await assertFails(setDoc(ref(db, 'heights', 'h'), height(BOB, { cm })));
    await assertSucceeds(setDoc(ref(db, 'weights', 'w'), weight(BOB, { kg: 20 })));
    await assertSucceeds(setDoc(ref(db, 'heights', 'h'), height(BOB, { cm: 230 })));
    await assertFails(setDoc(ref(db, 'weights', 'w2'), weight(BOB, { date: '01/12/2026' })));
    await assertFails(setDoc(ref(db, 'weights', 'w3'), weight(BOB, { note: 'x' })));
  });
});

describe('medications and the taken log', () => {
  it('lets a person manage their own medications and the partner see them', async () => {
    const alice = dbFor(ALICE);
    await assertSucceeds(setDoc(ref(alice, 'medications', 'm1'), medication(ALICE)));
    await assertSucceeds(updateDoc(ref(alice, 'medications', 'm1'), { dosage: '2 tablets', endDate: '2027-01-31', updatedAt: serverTimestamp() }));
    await assertSucceeds(getDoc(ref(dbFor(BOB), 'medications', 'm1')));
    await assertFails(getDoc(ref(dbFor(CAROL), 'medications', 'm1')));
    await assertSucceeds(deleteDoc(ref(alice, 'medications', 'm1')));
  });

  it('refuses the partner changing, deleting or impersonating', async () => {
    await seed('medications', 'm1', medication(ALICE, { createdAt: undefined, updatedAt: undefined }));
    const bob = dbFor(BOB);
    await assertFails(updateDoc(ref(bob, 'medications', 'm1'), { name: 'Other', updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(ref(bob, 'medications', 'm1')));
    await assertFails(setDoc(ref(bob, 'medications', 'm2'), medication(ALICE)));
    await assertSucceeds(setDoc(ref(bob, 'medications', 'm3'), medication(BOB)));
  });

  it('rejects malformed medications', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { name: '' }, { name: 'x'.repeat(61) }, { dosage: 'x'.repeat(61) }, { time: '8:00' }, { time: '25:00' }, { time: '08:60' },
      { startDate: 'today' }, { endDate: '2026-11-30' }, { endDate: 'later' }, { repeat: 'HOURLY' }, { notes: 'x'.repeat(201) }, { extra: 1 },
    ];
    for (const [i, o] of bad.entries()) await assertFails(setDoc(ref(db, 'medications', `bad${i}`), medication(ALICE, o)));
    for (const repeat of ['DAILY', 'WEEKLY', 'ONCE']) await assertSucceeds(setDoc(ref(db, 'medications', repeat), medication(ALICE, { repeat })));
  });

  it('records taken or skipped once per day, under a fixed id', async () => {
    const alice = dbFor(ALICE);
    await seed('medications', 'm1', medication(ALICE, { createdAt: undefined, updatedAt: undefined }));
    await assertSucceeds(setDoc(ref(alice, 'medicationLogs', 'm1_2026-12-02'), log(ALICE, 'm1', '2026-12-02')));
    await assertSucceeds(updateDoc(ref(alice, 'medicationLogs', 'm1_2026-12-02'), { status: 'SKIPPED', time: '', updatedAt: serverTimestamp() }));
    await assertSucceeds(getDoc(ref(dbFor(BOB), 'medicationLogs', 'm1_2026-12-02')));
    await assertFails(setDoc(ref(alice, 'medicationLogs', 'wrong-id'), log(ALICE, 'm1', '2026-12-03')));
    await assertFails(setDoc(ref(alice, 'medicationLogs', 'm1_2026-12-04'), log(ALICE, 'm1', '2026-12-05')));
    await assertFails(setDoc(ref(alice, 'medicationLogs', 'm1_2026-12-06'), log(ALICE, 'm1', '2026-12-06', { status: 'MAYBE' })));
    await assertFails(setDoc(ref(alice, 'medicationLogs', 'm1_2026-12-07'), log(ALICE, 'm1', '2026-12-07', { time: '7pm' })));
    await assertSucceeds(deleteDoc(ref(alice, 'medicationLogs', 'm1_2026-12-02')));
  });

  it('only allows a log for the writer\'s own existing medication', async () => {
    await seed('medications', 'ma', medication(ALICE, { createdAt: undefined, updatedAt: undefined }));
    await assertFails(setDoc(ref(dbFor(BOB), 'medicationLogs', 'ma_2026-12-02'), log(BOB, 'ma', '2026-12-02')));
    await assertFails(setDoc(ref(dbFor(BOB), 'medicationLogs', 'ma_2026-12-02'), log(ALICE, 'ma', '2026-12-02')));
    await assertFails(setDoc(ref(dbFor(ALICE), 'medicationLogs', 'ghost_2026-12-02'), log(ALICE, 'ghost', '2026-12-02')));
  });

  it('never lets the partner change or delete a log, or move one to another day', async () => {
    await seed('medications', 'm1', medication(ALICE, { createdAt: undefined, updatedAt: undefined }));
    await seed('medicationLogs', 'm1_2026-12-02', log(ALICE, 'm1', '2026-12-02', { createdAt: undefined, updatedAt: undefined }));
    await assertFails(updateDoc(ref(dbFor(BOB), 'medicationLogs', 'm1_2026-12-02'), { status: 'SKIPPED', updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(ref(dbFor(BOB), 'medicationLogs', 'm1_2026-12-02')));
    await assertFails(updateDoc(ref(dbFor(ALICE), 'medicationLogs', 'm1_2026-12-02'), { date: '2026-12-03', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref(dbFor(ALICE), 'medicationLogs', 'm1_2026-12-02'), { medicationId: 'm2', updatedAt: serverTimestamp() }));
  });
});

describe('outsiders and the shape of the space', () => {
  it('denies a person who is not in the couple every read and write', async () => {
    const carol = dbFor(CAROL);
    await assertFails(setDoc(ref(carol, 'weights', 'w'), weight(CAROL)));
    await assertFails(setDoc(ref(carol, 'periods', 'p'), period(CAROL)));
    await assertFails(setDoc(ref(carol, 'medications', 'm'), medication(CAROL)));
    for (const col of ['periods', 'cycleSettings', 'weights', 'heights', 'medications', 'medicationLogs']) {
      await assertFails(getDocs(collection(carol, 'couples', COUPLE, col)));
    }
  });

  it('denies signed-out access', async () => {
    const anon = env.unauthenticatedContext().firestore();
    await assertFails(getDocs(collection(anon, 'couples', COUPLE, 'weights')));
    await assertFails(setDoc(ref(anon, 'weights', 'w'), weight(ALICE)));
  });

  it('does not let a gender be removed from the member record to dodge the girl check', async () => {
    // The members rules make gender write-once; removing it is refused even for the owner.
    await assertFails(updateDoc(doc(dbFor(ALICE), 'couples', COUPLE, 'members', ALICE), { gender: deleteField() }));
  });
});
