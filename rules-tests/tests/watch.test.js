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
const itemRef = (db, id) => doc(db, 'couples', COUPLE, 'watchItems', id);
const itemsCol = (db) => collection(db, 'couples', COUPLE, 'watchItems');
const sharedQuery = (db) => query(itemsCol(db), where('scope', '==', 'shared'));
const personalQuery = (db, uid) =>
  query(itemsCol(db), where('scope', '==', 'personal'), where('ownerUid', '==', uid));

/** A valid shared watchlist entry exactly as the app writes it (still "want to watch"). */
function item(uid, overrides = {}) {
  return {
    scope: 'shared',
    ownerUid: uid,
    title: 'The Grand Budapest Hotel',
    type: 'movie',
    genre: 'Comedy',
    language: 'English',
    platform: 'Netflix',
    releaseYear: 2014,
    description: '',
    notes: '',
    status: 'want',
    rating: 0,
    watchedOn: null,
    createdBy: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

/** Seeds an entry bypassing the rules, to test reads/updates in isolation. */
async function seed(id, uid, overrides = {}) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(itemRef(ctx.firestore(), id), item(uid, {
      createdAt: Timestamp.now(), updatedAt: Timestamp.now(), ...overrides,
    }));
  });
}

describe('creating watchlist entries', () => {
  it('lets either partner create a shared entry', async () => {
    await assertSucceeds(setDoc(itemRef(dbFor(ALICE), 'w1'), item(ALICE)));
    await assertSucceeds(setDoc(itemRef(dbFor(BOB), 'w2'), item(BOB)));
  });

  it('lets a partner create a personal entry that they own', async () => {
    await assertSucceeds(setDoc(itemRef(dbFor(ALICE), 'w1'), item(ALICE, { scope: 'personal' })));
  });

  it('rejects non-members and unauthenticated users', async () => {
    await assertFails(setDoc(itemRef(dbFor(CAROL), 'x'), item(CAROL)));
    await assertFails(setDoc(itemRef(env.unauthenticatedContext().firestore(), 'x'), item(ALICE)));
  });

  it('rejects forged ownership: createdBy and ownerUid must be the caller', async () => {
    await assertFails(setDoc(itemRef(dbFor(ALICE), 'x'), item(ALICE, { createdBy: BOB })));
    await assertFails(setDoc(itemRef(dbFor(ALICE), 'y'), item(ALICE, { ownerUid: BOB })));
    await assertFails(setDoc(itemRef(dbFor(ALICE), 'z'), item(ALICE, { scope: 'personal', ownerUid: BOB })));
  });

  it('rejects client-chosen timestamps for createdAt/updatedAt', async () => {
    const db = dbFor(ALICE);
    await assertFails(setDoc(itemRef(db, 'x'), item(ALICE, { createdAt: Timestamp.now() })));
    await assertFails(setDoc(itemRef(db, 'y'), item(ALICE, { updatedAt: Timestamp.fromMillis(0) })));
  });

  it('validates field types and limits', async () => {
    const db = dbFor(ALICE);
    const bad = [
      { scope: 'friends' },
      { scope: null },
      { ownerUid: 5 },
      { title: '' },
      { title: 'x'.repeat(101) },
      { title: 42 },
      { type: 'anime' },
      { type: null },
      { genre: 'x'.repeat(41) },
      { genre: null },
      { language: 'x'.repeat(41) },
      { language: 5 },
      { platform: 'x'.repeat(41) },
      { platform: null },
      { releaseYear: 1887 },
      { releaseYear: 2101 },
      { releaseYear: 2014.5 },
      { releaseYear: '2014' },
      { description: 'x'.repeat(501) },
      { description: 5 },
      { notes: 'x'.repeat(2001) },
      { notes: 5 },
      { status: 'maybe' },
      { status: null },
      { rating: 'high' },
      { rating: 2.5 },
      { rating: -1 },
      { rating: 6 },
      { status: 'watched', watchedOn: '2027-7-1' },
      { status: 'watched', watchedOn: '01/07/2027' },
      { status: 'watched', watchedOn: '2027-13-01' },
      { status: 'watched', watchedOn: Timestamp.now() },
      { status: 'watched', watchedOn: 20270701 },
      { extraField: true },
    ];
    for (const [i, overrides] of bad.entries()) {
      await assertFails(setDoc(itemRef(db, `bad${i}`), item(ALICE, overrides)));
    }
  });

  it('accepts the documented boundary values, every type and every status', async () => {
    const db = dbFor(ALICE);
    await assertSucceeds(setDoc(itemRef(db, 'ok1'), item(ALICE, {
      title: 'x'.repeat(100), genre: 'g'.repeat(40), language: 'l'.repeat(40), platform: 'p'.repeat(40),
      description: 'd'.repeat(500), notes: 'z'.repeat(2000), releaseYear: 1888,
    })));
    await assertSucceeds(setDoc(itemRef(db, 'ok2'), item(ALICE, { releaseYear: 2100 })));
    await assertSucceeds(setDoc(itemRef(db, 'ok3'), item(ALICE, { releaseYear: null })));
    for (const type of ['movie', 'series', 'web_series', 'documentary', 'other']) {
      await assertSucceeds(setDoc(itemRef(db, `t-${type}`), item(ALICE, { type })));
    }
    for (const status of ['watching', 'on_hold', 'dropped']) {
      await assertSucceeds(setDoc(itemRef(db, `s-${status}`), item(ALICE, { status, rating: 2 })));
    }
    await assertSucceeds(setDoc(itemRef(db, 's-watched'), item(ALICE, { status: 'watched', rating: 5, watchedOn: '2027-05-04' })));
    await assertSucceeds(setDoc(itemRef(db, 's-watched-nodate'), item(ALICE, { status: 'watched' })));
  });

  it('rejects a title still to watch that carries a rating', async () => {
    await assertFails(setDoc(itemRef(dbFor(ALICE), 'x'), item(ALICE, { status: 'want', rating: 3 })));
  });

  it('rejects a watched date on any status other than watched', async () => {
    const db = dbFor(ALICE);
    for (const status of ['want', 'watching', 'on_hold', 'dropped']) {
      await assertFails(setDoc(itemRef(db, `x-${status}`), item(ALICE, { status, watchedOn: '2027-05-04' })));
    }
  });

  it('rejects a document missing a required field', async () => {
    const db = dbFor(ALICE);
    const { platform, ...withoutPlatform } = item(ALICE);
    await assertFails(setDoc(itemRef(db, 'x'), withoutPlatform));
    const { releaseYear, ...withoutYear } = item(ALICE);
    await assertFails(setDoc(itemRef(db, 'y'), withoutYear));
    const { watchedOn, ...withoutDate } = item(ALICE);
    await assertFails(setDoc(itemRef(db, 'z'), withoutDate));
    const { scope, ...withoutScope } = item(ALICE);
    await assertFails(setDoc(itemRef(db, 'w'), withoutScope));
  });
});

describe('reading watchlist entries', () => {
  it('lets both partners read shared entries', async () => {
    await seed('w1', ALICE);
    await assertSucceeds(getDoc(itemRef(dbFor(ALICE), 'w1')));
    await assertSucceeds(getDoc(itemRef(dbFor(BOB), 'w1')));
    await assertSucceeds(getDocs(sharedQuery(dbFor(BOB))));
  });

  it('lets the partner read and list a personal entry too', async () => {
    await seed('w1', ALICE, { scope: 'personal' });
    await assertSucceeds(getDoc(itemRef(dbFor(ALICE), 'w1')));
    await assertSucceeds(getDoc(itemRef(dbFor(BOB), 'w1')));
    await assertSucceeds(getDocs(personalQuery(dbFor(BOB), ALICE)));
  });

  it('lets a member list the whole collection with no filter, but not an outsider', async () => {
    await seed('w1', ALICE, { scope: 'personal' });
    const all = await assertSucceeds(getDocs(itemsCol(dbFor(BOB))));
    if (all.size !== 1) throw new Error(`expected 1 entry, got ${all.size}`);
    await assertFails(getDocs(itemsCol(dbFor(CAROL))));
  });

  it('keeps everything from non-members', async () => {
    await seed('w1', ALICE);
    await assertFails(getDoc(itemRef(dbFor(CAROL), 'w1')));
    await assertFails(getDocs(sharedQuery(dbFor(CAROL))));
  });
});

describe('updating and deleting watchlist entries', () => {
  it('lets either partner change a shared entry, such as its status', async () => {
    await seed('w1', ALICE);
    await assertSucceeds(updateDoc(itemRef(dbFor(BOB), 'w1'), {
      status: 'watched', watchedOn: '2027-05-04', rating: 4, notes: 'Lovely', updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(itemRef(dbFor(ALICE), 'w1'), {
      status: 'want', watchedOn: null, rating: 0, updatedAt: serverTimestamp(),
    }));
  });

  it('keeps a partner from editing or deleting a personal entry, even if they ask', async () => {
    await seed('w1', ALICE, { scope: 'personal' });
    await assertFails(updateDoc(itemRef(dbFor(BOB), 'w1'), { title: 'Mine now', updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(itemRef(dbFor(BOB), 'w1')));
    await assertSucceeds(updateDoc(itemRef(dbFor(ALICE), 'w1'), { title: 'Renamed', updatedAt: serverTimestamp() }));
  });

  it('rejects changes to identity fields', async () => {
    await seed('w1', ALICE);
    const ref = itemRef(dbFor(ALICE), 'w1');
    await assertFails(updateDoc(ref, { scope: 'personal', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref, { ownerUid: BOB, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref, { createdBy: BOB, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref, { createdAt: Timestamp.now(), updatedAt: serverTimestamp() }));
  });

  it('requires updatedAt to be the server time', async () => {
    await seed('w1', ALICE);
    await assertFails(updateDoc(itemRef(dbFor(ALICE), 'w1'), { title: 'x', updatedAt: Timestamp.now() }));
    await assertFails(updateDoc(itemRef(dbFor(ALICE), 'w1'), { title: 'x' }));
  });

  it('rejects an update that breaks the status rules', async () => {
    await seed('w1', ALICE, { status: 'watched', rating: 4, watchedOn: '2027-05-04' });
    const ref = itemRef(dbFor(ALICE), 'w1');
    // back to want without clearing the rating / date
    await assertFails(updateDoc(ref, { status: 'want', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref, { status: 'dropped', updatedAt: serverTimestamp() })); // still has a watched date
    await assertSucceeds(updateDoc(ref, { status: 'dropped', watchedOn: null, updatedAt: serverTimestamp() }));
  });

  it('deletes a shared entry only after the other partner asked, and never for an outsider', async () => {
    await seed('w1', ALICE);
    await assertFails(deleteDoc(itemRef(dbFor(BOB), 'w1')));
    await askToDelete(env, COUPLE, 'watchItems', 'w1', ALICE);
    await assertSucceeds(deleteDoc(itemRef(dbFor(BOB), 'w1')));
    await assertFails(deleteDoc(itemRef(dbFor(CAROL), 'w1')));
  });

  it('lets members delete an entry that is already gone, but not outsiders', async () => {
    await assertSucceeds(deleteDoc(itemRef(dbFor(ALICE), 'never-existed')));
    await assertFails(deleteDoc(itemRef(dbFor(CAROL), 'never-existed')));
  });
});
