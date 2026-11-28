const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require('@firebase/rules-unit-testing');

const PROJECT_ID = 'demo-expense-pro-test';

let testEnv;

test.before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync('firestore.rules', 'utf8'),
    },
  });
});

test.after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

test.beforeEach(async () => {
  await testEnv.clearFirestore();
});

test('Unauthenticated users cannot read or write user subcollections', async () => {
  const unauthedDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthedDb.collection('users').doc('user_1').collection('transactions').doc('tx_1').get()
  );
  await assertFails(
    unauthedDb.collection('users').doc('user_1').collection('udhaar_entries').doc('ud_1').get()
  );
});

test('Authenticated owner can create and update Transaction with timestamp', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const now = new Date();
  const txRef = aliceDb.collection('users').doc('alice').collection('transactions').doc('tx_1');

  await assertSucceeds(
    txRef.set({
      id: 'tx_1',
      userId: 'alice',
      amount: 1500,
      type: 'Income',
      category: 'Salary',
      account: 'Bank',
      date: '2026-10-17',
      timestamp: 1729160000000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Subsequent set() with updated serverTimestamp must also succeed without failing createdAt check
  const later = new Date(now.getTime() + 1000);
  await assertSucceeds(
    txRef.set({
      id: 'tx_1',
      userId: 'alice',
      amount: 2000,
      type: 'Income',
      category: 'Salary',
      account: 'Bank',
      date: '2026-10-17',
      timestamp: 1729160000000,
      createdAt: later,
      updatedAt: later,
    })
  );
});

test('Authenticated family members can share and read family_groups transactions', async () => {
  const husbandDb = testEnv.authenticatedContext('husband_uid').firestore();
  const wifeDb = testEnv.authenticatedContext('wife_uid').firestore();
  const now = new Date();

  const sharedTxRef = husbandDb
    .collection('family_groups')
    .doc('EXP-7749')
    .collection('shared_transactions')
    .doc('tx_shared_1');

  await assertSucceeds(
    sharedTxRef.set({
      id: 'tx_shared_1',
      userId: 'husband_uid',
      amount: 3500,
      type: 'Expense',
      category: 'Groceries',
      account: 'Bank',
      date: '2026-10-17',
      scope: 'shared',
      addedByName: 'Ravi',
      familyCode: 'EXP-7749',
      timestamp: 1729160000000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Wife can read the shared transaction in the same familyCode group
  const wifeReadRef = wifeDb
    .collection('family_groups')
    .doc('EXP-7749')
    .collection('shared_transactions')
    .doc('tx_shared_1');
  await assertSucceeds(wifeReadRef.get());
});
