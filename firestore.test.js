import { test, before, after, beforeEach } from 'node:test';
import fs from 'node:fs';
import {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} from '@firebase/rules-unit-testing';
import {
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  query,
  where,
  getDocs,
  serverTimestamp,
  arrayUnion,
  arrayRemove,
} from 'firebase/firestore';

const PROJECT_ID = 'gen-lang-client-0616859751';
const DB_ID = 'ai-studio-android-ea0548a6-ae8c-4490-b5fb-7fd1c9eccff1';
const RULES = fs.readFileSync('firestore.rules', 'utf8');

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: RULES,
      host: '127.0.0.1',
      port: 8085,
    },
  });
});

after(async () => {
  await testEnv?.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

function makeRoomData(hostId, roomCode = 'AB12CD') {
  return {
    hostId,
    roomCode,
    status: 'waiting',
    memberUids: [hostId],
    unlockedDoors: [],
    openedDrawers: [],
    collectedKeys: [],
    breakerOn: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
}

function makePlayerData(userId, displayName = 'ئارام') {
  return {
    userId,
    displayName,
    x: 0,
    y: 0,
    z: 10.5,
    yaw: 0,
    pitch: 0,
    flashOn: true,
    crouching: false,
    updatedAt: serverTimestamp(),
  };
}

test('unauthenticated users cannot read or write rooms', async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(getDoc(doc(unauth, 'rooms', 'AB12CD')));
  await assertFails(setDoc(doc(unauth, 'rooms', 'AB12CD'), makeRoomData('u1')));
});

test('signed-in user can create valid room and rejects invalid code or extra id', async () => {
  const alice = testEnv.authenticatedContext('alice').firestore();
  await assertSucceeds(setDoc(doc(alice, 'rooms', 'AB12CD'), makeRoomData('alice', 'AB12CD')));
  // Lowercase / bad code rejected
  await assertFails(setDoc(doc(alice, 'rooms', 'ab12cd'), makeRoomData('alice', 'ab12cd')));
  // Extra "id" field rejected
  await assertFails(
    setDoc(doc(alice, 'rooms', 'ZX98YW'), { ...makeRoomData('alice', 'ZX98YW'), id: 'ZX98YW' })
  );
});

test('friend can join room by code, sync world state, and read/write players', async () => {
  const alice = testEnv.authenticatedContext('alice').firestore();
  const bob = testEnv.authenticatedContext('bob').firestore();
  const charlie = testEnv.authenticatedContext('charlie').firestore();

  await assertSucceeds(setDoc(doc(alice, 'rooms', 'WARD44'), makeRoomData('alice', 'WARD44')));

  // Non-member cannot list all rooms
  await assertFails(getDocs(collection(bob, 'rooms')));
  // Non-member can query only rooms where memberUids contains their uid (returns empty)
  await assertSucceeds(
    getDocs(query(collection(bob, 'rooms'), where('memberUids', 'array-contains', 'bob')))
  );
  // Non-member cannot sync world state before joining
  await assertFails(
    updateDoc(doc(bob, 'rooms', 'WARD44'), {
      openedDrawers: arrayUnion('d_rec_1'),
      updatedAt: serverTimestamp(),
    })
  );

  // Bob looks up room by exact code and joins
  await assertSucceeds(getDoc(doc(bob, 'rooms', 'WARD44')));
  await assertSucceeds(
    updateDoc(doc(bob, 'rooms', 'WARD44'), {
      memberUids: arrayUnion('bob'),
      updatedAt: serverTimestamp(),
    })
  );

  // Charlie (non-member) cannot read players inside WARD44
  await assertFails(getDocs(collection(charlie, 'rooms', 'WARD44', 'players')));

  // Alice and Bob write their own player docs
  await assertSucceeds(
    setDoc(doc(alice, 'rooms', 'WARD44', 'players', 'alice'), makePlayerData('alice', 'لارا'))
  );
  await assertSucceeds(
    setDoc(doc(bob, 'rooms', 'WARD44', 'players', 'bob'), makePlayerData('bob', 'کاروان'))
  );
  // Bob cannot overwrite Alice's player doc
  await assertFails(
    setDoc(doc(bob, 'rooms', 'WARD44', 'players', 'alice'), makePlayerData('alice', 'هاک'))
  );

  // Bob can read player list and sync a drawer + key
  await assertSucceeds(getDocs(collection(bob, 'rooms', 'WARD44', 'players')));
  await assertSucceeds(
    updateDoc(doc(bob, 'rooms', 'WARD44'), {
      openedDrawers: arrayUnion('d_rec_1'),
      collectedKeys: arrayUnion('key_or'),
      breakerOn: true,
      updatedAt: serverTimestamp(),
    })
  );

  // Bob cannot start/delete room as non-host
  await assertFails(deleteDoc(doc(bob, 'rooms', 'WARD44')));

  // Host can start game
  await assertSucceeds(
    updateDoc(doc(alice, 'rooms', 'WARD44'), {
      status: 'playing',
      updatedAt: serverTimestamp(),
    })
  );

  // Bob leaves cleanly
  await assertSucceeds(
    updateDoc(doc(bob, 'rooms', 'WARD44'), {
      memberUids: arrayRemove('bob'),
      updatedAt: serverTimestamp(),
    })
  );
});

test('future timestamps and oversized display names are rejected', async () => {
  const alice = testEnv.authenticatedContext('alice').firestore();
  await assertSucceeds(setDoc(doc(alice, 'rooms', 'RM1234'), makeRoomData('alice', 'RM1234')));
  await assertFails(
    setDoc(
      doc(alice, 'rooms', 'RM1234', 'players', 'alice'),
      makePlayerData('alice', 'ئ'.repeat(30))
    )
  );
  await assertFails(
    setDoc(doc(alice, 'rooms', 'RM1234', 'players', 'alice'), {
      ...makePlayerData('alice', 'ئارام'),
      updatedAt: new Date(Date.now() + 3600_000),
    })
  );
});
