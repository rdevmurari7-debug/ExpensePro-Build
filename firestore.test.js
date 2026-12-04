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

test('Owner can manage warranty_items while other users and unauthenticated users are denied', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const bobDb = testEnv.authenticatedContext('bob').firestore();
  const unauthedDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date();

  const aliceItemRef = aliceDb.collection('users').doc('alice').collection('warranty_items').doc('war_1');
  await assertSucceeds(
    aliceItemRef.set({
      id: 'war_1',
      userId: 'alice',
      productName: 'LG Split AC 1.5T',
      category: 'Appliance',
      brandOrStore: 'Croma',
      purchaseDate: '2026-05-01',
      purchasePrice: 42500,
      warrantyDuration: '2Y',
      expiryDate: '2028-05-01',
      serialNumber: 'INV-9988',
      notes: 'Compressor 10y',
      localImageFileName: 'war_1.jpg',
      timestamp: 1777593600000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Update expiry date (extend warranty) succeeds for owner
  const later = new Date(now.getTime() + 1000);
  await assertSucceeds(
    aliceItemRef.set({
      id: 'war_1',
      userId: 'alice',
      productName: 'LG Split AC 1.5T',
      category: 'Appliance',
      brandOrStore: 'Croma',
      purchaseDate: '2026-05-01',
      purchasePrice: 42500,
      warrantyDuration: '3Y',
      expiryDate: '2029-05-01',
      serialNumber: 'INV-9988',
      notes: 'Extended 1 year',
      localImageFileName: 'war_1.jpg',
      timestamp: 1777593600000,
      createdAt: later,
      updatedAt: later,
    })
  );

  // Another signed-in user cannot read or overwrite Alice's warranty item
  const bobRef = bobDb.collection('users').doc('alice').collection('warranty_items').doc('war_1');
  await assertFails(bobRef.get());
  await assertFails(bobRef.delete());

  // Unauthenticated user cannot read
  await assertFails(
    unauthedDb.collection('users').doc('alice').collection('warranty_items').doc('war_1').get()
  );
});

test('Owner can manage investments, warranty_vault, credit_card_bills, and vehicle_docs', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const bobDb = testEnv.authenticatedContext('bob').firestore();
  const now = new Date();

  const invRef = aliceDb.collection('users').doc('alice').collection('investments').doc('inv_1');
  await assertSucceeds(
    invRef.set({
      id: 'inv_1',
      userId: 'alice',
      name: 'Nifty 50 SIP',
      type: 'SIP / Mutual Fund',
      principalAmount: 5000,
      frequency: 'Monthly',
      startDate: '2025-01-01',
      nextDueDate: '2026-12-05',
      maturityDate: '2030-01-01',
      expectedReturnPercent: 12,
      policyOrFolioNo: 'FOLIO-123',
      manualCurrentValue: 132000,
      notes: '',
      timestamp: 1777593600000,
      createdAt: now,
      updatedAt: now,
    })
  );

  const vaultRef = aliceDb.collection('users').doc('alice').collection('warranty_vault').doc('war_2');
  await assertSucceeds(
    vaultRef.set({
      id: 'war_2',
      userId: 'alice',
      productName: 'Samsung TV',
      category: 'Electronics',
      brandOrStore: 'Reliance Digital',
      purchaseDate: '2026-01-10',
      purchasePrice: 54000,
      warrantyDuration: '2Y',
      expiryDate: '2028-01-10',
      serialNumber: 'SN-101',
      notes: '',
      localImageFileName: 'war_2.jpg',
      timestamp: 1777593600000,
      createdAt: now,
      updatedAt: now,
    })
  );

  const ccRef = aliceDb.collection('users').doc('alice').collection('credit_card_bills').doc('cc_1');
  await assertSucceeds(
    ccRef.set({
      id: 'cc_1',
      userId: 'alice',
      cardName: 'HDFC Millennia',
      last4Digits: '4521',
      statementDate: '2026-12-01',
      dueDate: '2026-12-20',
      billAmount: 14500,
      minimumDue: 750,
      notes: '',
      lastPaidDate: '',
      timestamp: 1777593600000,
      createdAt: now,
      updatedAt: now,
    })
  );

  const docRef = aliceDb.collection('users').doc('alice').collection('vehicle_docs').doc('vd_1');
  await assertSucceeds(
    docRef.set({
      id: 'vd_1',
      userId: 'alice',
      title: 'Swift Dzire',
      docType: 'Insurance',
      vehicleOrDocNumber: 'GJ-03-AB-1234',
      expiryDate: '2027-03-15',
      providerOrGarage: 'HDFC Ergo',
      notes: '',
      timestamp: 1777593600000,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection('users').doc('alice').collection('investments').doc('inv_1').get());
  await assertFails(bobDb.collection('users').doc('alice').collection('warranty_vault').doc('war_2').get());
  await assertFails(bobDb.collection('users').doc('alice').collection('credit_card_bills').doc('cc_1').get());
  await assertFails(bobDb.collection('users').doc('alice').collection('vehicle_docs').doc('vd_1').get());
});

test('Admin can edit app_config, users plans, and payment_requests while regular users cannot self-escalate', async () => {
  const adminDb = testEnv.authenticatedContext('admin_uid', { email: 'rdevmurari7@gmail.com' }).firestore();
  const aliceDb = testEnv.authenticatedContext('alice', { email: 'alice@example.com' }).firestore();
  const now = new Date();

  // Admin writes app_config/subscription
  await assertSucceeds(
    adminDb.collection('app_config').doc('subscription').set({
      freeMaxAccounts: 2,
      adminUpiId: 'admin@upi',
    })
  );
  // Alice can read app_config/subscription but cannot write
  await assertSucceeds(aliceDb.collection('app_config').doc('subscription').get());
  await assertFails(aliceDb.collection('app_config').doc('subscription').set({ freeMaxAccounts: 99 }));

  // Alice creates her own FREE profile
  await assertSucceeds(
    aliceDb.collection('users').doc('alice').set({
      uid: 'alice',
      email: 'alice@example.com',
      displayName: 'Alice',
      plan: 'FREE',
    })
  );
  // Alice cannot self-upgrade to GOLD
  await assertFails(aliceDb.collection('users').doc('alice').update({ plan: 'GOLD' }));
  // Admin can upgrade Alice to GOLD
  await assertSucceeds(adminDb.collection('users').doc('alice').update({ plan: 'GOLD' }));

  // Alice creates a bill_split
  await assertSucceeds(
    aliceDb.collection('users').doc('alice').collection('bill_splits').doc('sp_1').set({
      id: 'sp_1',
      userId: 'alice',
      title: 'Goa Dinner',
      totalAmount: 2400,
      paidBy: 'Alice',
      splitMode: 'EQUAL',
      participants: [{ name: 'Alice', shareAmount: 1200 }, { name: 'Bob', shareAmount: 1200 }],
      date: '2026-12-03',
      addedToUdhaar: false,
      timestamp: 1777593600000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice creates a payment request, Admin approves it
  await assertSucceeds(
    aliceDb.collection('payment_requests').doc('pr_1').set({
      id: 'pr_1',
      userId: 'alice',
      userEmail: 'alice@example.com',
      userName: 'Alice',
      requestedPlan: 'GOLD',
      billingCycle: 'YEARLY',
      amount: 999,
      utrOrRef: 'UTR123456',
      status: 'PENDING',
      adminNote: '',
    })
  );
  await assertFails(aliceDb.collection('payment_requests').doc('pr_1').update({ status: 'APPROVED' }));
  await assertSucceeds(adminDb.collection('payment_requests').doc('pr_1').update({ status: 'APPROVED' }));
});

test('Family groups and invites support Email + 6-char WhatsApp invite, atomic accept, leave, and owner-only remove', async () => {
  const ownerDb = testEnv.authenticatedContext('owner_uid', { email: 'owner@example.com' }).firestore();
  const partnerDb = testEnv.authenticatedContext('partner_uid', { email: 'partner@example.com' }).firestore();
  const outsiderDb = testEnv.authenticatedContext('outsider_uid', { email: 'outsider@example.com' }).firestore();
  const unauthedDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date();

  const groupId = 'FAM-9021';
  const ownerMember = { uid: 'owner_uid', name: 'Rahul', email: 'owner@example.com', role: 'Owner', joinedAt: 1777593600000 };
  const partnerMember = { uid: 'partner_uid', name: 'Priya', email: 'partner@example.com', role: 'Member', joinedAt: 1777593700000 };

  // Owner creates family_groups/{groupId}
  await assertSucceeds(
    ownerDb.collection('family_groups').doc(groupId).set({
      groupId,
      name: 'Rahul Family',
      ownerUid: 'owner_uid',
      ownerName: 'Rahul',
      ownerEmail: 'owner@example.com',
      memberUids: ['owner_uid'],
      members: [ownerMember],
      createdAt: now,
    })
  );

  // Unauthenticated cannot read group or invite
  await assertFails(unauthedDb.collection('family_groups').doc(groupId).get());

  // Owner creates a 6-char WhatsApp invite (toEmail empty)
  await assertSucceeds(
    ownerDb.collection('family_invites').doc('inv_wa_1').set({
      inviteId: 'inv_wa_1',
      groupId,
      groupName: 'Rahul Family',
      fromUid: 'owner_uid',
      fromName: 'Rahul',
      fromEmail: 'owner@example.com',
      toEmail: '',
      inviteCode: 'AB7K9M',
      status: 'PENDING',
      createdAt: now,
    })
  );

  // Partner queries pending invite by 6-char inviteCode
  await assertSucceeds(
    partnerDb.collection('family_invites')
      .where('inviteCode', '==', 'AB7K9M')
      .where('status', '==', 'PENDING')
      .get()
  );

  // Partner accepts invite & joins family_groups
  await assertSucceeds(
    partnerDb.collection('family_invites').doc('inv_wa_1').update({
      status: 'ACCEPTED',
      acceptedByUid: 'partner_uid',
    })
  );
  await assertSucceeds(
    partnerDb.collection('family_groups').doc(groupId).update({
      memberUids: ['owner_uid', 'partner_uid'],
      members: [ownerMember, partnerMember],
    })
  );

  // Non-owner partner CANNOT remove owner
  await assertFails(
    partnerDb.collection('family_groups').doc(groupId).update({
      memberUids: ['partner_uid'],
      members: [partnerMember],
    })
  );

  // Partner CAN leave group (remove self only)
  await assertSucceeds(
    partnerDb.collection('family_groups').doc(groupId).update({
      memberUids: ['owner_uid'],
      members: [ownerMember],
    })
  );

  // Outsider cannot delete group or impersonate owner on create
  await assertFails(outsiderDb.collection('family_groups').doc(groupId).delete());
  await assertFails(
    outsiderDb.collection('family_invites').doc('inv_fake').set({
      inviteId: 'inv_fake',
      groupId,
      groupName: 'Fake',
      fromUid: 'owner_uid',
      fromName: 'Spoof',
      fromEmail: 'owner@example.com',
      toEmail: 'partner@example.com',
      inviteCode: 'ZZ1234',
      status: 'PENDING',
      createdAt: now,
    })
  );
});

test('Payment records and custom app_config/plans enforce admin-only verification and plan writes', async () => {
  const adminDb = testEnv.authenticatedContext('admin_uid', { email: 'rdevmurari7@gmail.com' }).firestore();
  const aliceDb = testEnv.authenticatedContext('alice', { email: 'alice@example.com' }).firestore();
  const bobDb = testEnv.authenticatedContext('bob', { email: 'bob@example.com' }).firestore();

  // Admin writes dynamic custom plans to app_config/plans
  await assertSucceeds(
    adminDb.collection('app_config').doc('plans').set({
      plans: [{ planId: 'PLATINUM', name: 'Platinum', monthlyPrice: 149, yearlyPrice: 1299, isActive: true }],
    })
  );
  await assertSucceeds(aliceDb.collection('app_config').doc('plans').get());
  await assertFails(aliceDb.collection('app_config').doc('plans').set({ plans: [] }));

  // Alice submits a PENDING payment_record
  await assertSucceeds(
    aliceDb.collection('payment_records').doc('pay_100').set({
      paymentId: 'pay_100',
      userId: 'alice',
      userEmail: 'alice@example.com',
      userName: 'Alice',
      planId: 'SILVER',
      planName: 'Silver',
      billingCycle: 'YEARLY',
      validityDays: 365,
      amount: 499,
      paymentDate: 1777593600000,
      paymentMode: 'UPI',
      utrOrRef: 'UTR99887766',
      status: 'PENDING',
      notes: '',
    })
  );

  // Alice cannot self-verify, Bob cannot read Alice's payment
  await assertFails(aliceDb.collection('payment_records').doc('pay_100').update({ status: 'VERIFIED' }));
  await assertFails(bobDb.collection('payment_records').doc('pay_100').get());

  // Admin verifies payment and updates Alice's planId & lastPaymentAmount
  await assertSucceeds(adminDb.collection('payment_records').doc('pay_100').update({ status: 'VERIFIED', notes: 'Checked UPI' }));
});



