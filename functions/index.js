const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

const DATABASE_ID = "ai-studio-android-expensep-e06b6aa0-e4c2-45e4-8f93-fc783307d8a5";
const ADMIN_EMAIL = "rdevmurari7@gmail.com";

function getDb() {
  try {
    return getFirestore(DATABASE_ID);
  } catch (_) {
    return getFirestore();
  }
}

async function fetchTokensForUser(db, uid) {
  if (!uid) return [];
  const snap = await db.collection("users").doc(uid).collection("fcmTokens").get();
  const tokens = [];
  snap.forEach((doc) => {
    const t = doc.get("token");
    if (typeof t === "string" && t.trim().length > 0) {
      tokens.push({ id: doc.id, token: t.trim() });
    }
  });
  return tokens;
}

async function sendDataPushToUser(db, uid, dataPayload) {
  const tokenDocs = await fetchTokensForUser(db, uid);
  if (tokenDocs.length === 0) return;

  const messaging = getMessaging();
  const message = {
    tokens: tokenDocs.map((x) => x.token),
    data: Object.fromEntries(
      Object.entries(dataPayload).map(([k, v]) => [k, String(v ?? "")])
    ),
    android: {
      priority: "high",
    },
  };

  const resp = await messaging.sendEachForMulticast(message);
  const cleanupTasks = [];
  resp.responses.forEach((r, idx) => {
    if (!r.success && r.error) {
      const code = r.error.code || "";
      if (
        code.includes("registration-token-not-registered") ||
        code.includes("invalid-registration-token")
      ) {
        cleanupTasks.push(
          db.collection("users").doc(uid).collection("fcmTokens").doc(tokenDocs[idx].id).delete()
        );
      }
    }
  });
  if (cleanupTasks.length > 0) {
    await Promise.allSettled(cleanupTasks);
  }
}

async function findUserUidsByEmail(db, rawEmail) {
  const targetEmail = String(rawEmail || "").trim().toLowerCase();
  if (!targetEmail) return [];
  const snap = await db.collection("users").where("email", "==", targetEmail).get();
  const uids = new Set();
  snap.forEach((doc) => uids.add(doc.id));
  if (uids.size === 0) {
    // Fallback scan for mixed-case stored emails
    const allUsers = await db.collection("users").get();
    allUsers.forEach((doc) => {
      const em = String(doc.get("email") || "").trim().toLowerCase();
      if (em === targetEmail) uids.add(doc.id);
    });
  }
  return Array.from(uids);
}

/**
 * 1. Family Invite Created -> High-priority push to invited recipient email
 */
exports.onFamilyInviteCreated = onDocumentCreated(
  {
    document: "family_invites/{inviteId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const data = snap.data() || {};
    const inviteId = event.params.inviteId;
    const toEmail = data.toEmail || data.inviteeEmail || "";
    if (!toEmail) return;

    const db = getDb();
    const targetUids = await findUserUidsByEmail(db, toEmail);
    const payload = {
      type: "FAMILY_INVITE",
      inviteId,
      inviteCode: data.inviteCode || data.familyCode || "",
      fromName: data.fromName || data.senderName || "Family Member",
      groupName: data.groupName || data.familyName || "Family Group",
    };

    await Promise.allSettled(targetUids.map((uid) => sendDataPushToUser(db, uid, payload)));
  }
);

/**
 * 2. Payment Record Created -> High-priority push to Admin (rdevmurari7@gmail.com)
 */
exports.onPaymentRecordCreated = onDocumentCreated(
  {
    document: "payment_records/{paymentId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const data = snap.data() || {};
    const paymentId = event.params.paymentId;

    const db = getDb();
    const adminUids = await findUserUidsByEmail(db, ADMIN_EMAIL);
    const payload = {
      type: "PAYMENT_PENDING",
      paymentId,
      userName: data.userName || data.displayName || data.userEmail || "User",
      planName: data.planName || data.planId || "Plan",
      amount: data.amount ?? 0,
      utr: data.utr || data.referenceNumber || "",
    };

    await Promise.allSettled(adminUids.map((uid) => sendDataPushToUser(db, uid, payload)));
  }
);

/**
 * 3. Payment Record Updated (VERIFIED / REJECTED) -> High-priority push to paying user
 */
exports.onPaymentRecordUpdated = onDocumentUpdated(
  {
    document: "payment_records/{paymentId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const before = event.data?.before?.data() || {};
    const after = event.data?.after?.data() || {};
    const prevStatus = String(before.status || "").trim().toUpperCase();
    const nextStatus = String(after.status || "").trim().toUpperCase();

    if (prevStatus === nextStatus) return;
    if (nextStatus !== "VERIFIED" && nextStatus !== "APPROVED" && nextStatus !== "REJECTED") {
      return;
    }

    const paymentId = event.params.paymentId;
    const targetUid = after.userId || after.uid || "";
    if (!targetUid) return;

    const db = getDb();
    const payload = {
      type: "PAYMENT_STATUS",
      paymentId,
      status: nextStatus,
      planName: after.planName || after.planId || "Plan",
      amount: after.amount ?? 0,
      adminNote: after.adminNote || "",
    };

    await sendDataPushToUser(db, targetUid, payload);
  }
);

/**
 * 4. Admin Test Push Created -> Send diagnostic FCM push to target user and update status
 */
exports.onAdminTestPushCreated = onDocumentCreated(
  {
    document: "admin_push_tests/{testId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const data = snap.data() || {};
    const targetUid = String(data.targetUid || "").trim();
    const docRef = snap.ref;

    if (!targetUid) {
      await docRef.set(
        {
          status: "FAILED",
          errorMessage: "Missing targetUid",
          sentAt: Date.now(),
        },
        { merge: true }
      );
      return;
    }

    const db = getDb();
    try {
      const tokenDocs = await fetchTokensForUser(db, targetUid);
      if (tokenDocs.length === 0) {
        await docRef.set(
          {
            status: "NO_TOKEN",
            tokenCount: 0,
            successCount: 0,
            failureCount: 0,
            errorMessage: "No registered FCM token found for this user.",
            sentAt: Date.now(),
          },
          { merge: true }
        );
        return;
      }

      const messaging = getMessaging();
      const message = {
        tokens: tokenDocs.map((x) => x.token),
        data: {
          type: "ADMIN_TEST_PUSH",
          testId: event.params.testId,
          title: String(data.title || "ExpensePro Test Notification"),
          body: String(data.body || "Push notifications are working on your device."),
        },
        android: {
          priority: "high",
        },
      };

      const resp = await messaging.sendEachForMulticast(message);
      const cleanupTasks = [];
      let firstError = "";
      resp.responses.forEach((r, idx) => {
        if (!r.success && r.error) {
          if (!firstError) {
            firstError = r.error.message || r.error.code || "Unknown FCM error";
          }
          const code = r.error.code || "";
          if (
            code.includes("registration-token-not-registered") ||
            code.includes("invalid-registration-token")
          ) {
            cleanupTasks.push(
              db.collection("users").doc(targetUid).collection("fcmTokens").doc(tokenDocs[idx].id).delete()
            );
          }
        }
      });
      if (cleanupTasks.length > 0) {
        await Promise.allSettled(cleanupTasks);
      }

      await docRef.set(
        {
          status: resp.successCount > 0 ? "SENT" : "FAILED",
          tokenCount: tokenDocs.length,
          successCount: resp.successCount,
          failureCount: resp.failureCount,
          errorMessage: resp.successCount > 0 ? "" : firstError,
          sentAt: Date.now(),
        },
        { merge: true }
      );
    } catch (err) {
      await docRef.set(
        {
          status: "FAILED",
          errorMessage: String((err && err.message) || err || "Unknown error"),
          sentAt: Date.now(),
        },
        { merge: true }
      );
    }
  }
);

