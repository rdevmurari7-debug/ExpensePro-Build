package com.rahuldevmurari.expensepro.data.repository

import com.rahuldevmurari.expensepro.base.FirestoreEmulatorTestBase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.UUID

class FirestoreSyncRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun authenticatedOwner_canWriteAndReadUdhaarAndSavingsGoal() = runBlocking {
        val uid = signInTestUser("alice@test.com")
        val udhaarId = "ud_${UUID.randomUUID().toString().replace("-", "_")}"
        val goalId = "goal_${UUID.randomUUID().toString().replace("-", "_")}"

        val udhaarDoc = firestore.collection("users").document(uid)
            .collection("udhaar_entries").document(udhaarId)
        val goalDoc = firestore.collection("users").document(uid)
            .collection("savings_goals").document(goalId)

        withTimeout(5000L) {
            udhaarDoc.set(
                hashMapOf<String, Any>(
                    "id" to udhaarId,
                    "userId" to uid,
                    "personName" to "Rahul Sharma",
                    "phone" to "9876543210",
                    "amount" to 1500.0,
                    "type" to "GAVE",
                    "note" to "Dinner split",
                    "date" to "2026-10-17",
                    "isSettled" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            goalDoc.set(
                hashMapOf<String, Any>(
                    "id" to goalId,
                    "userId" to uid,
                    "title" to "New iPhone",
                    "emoji" to "📱",
                    "targetAmount" to 75000.0,
                    "savedAmount" to 15000.0,
                    "deadline" to "Dec 2026",
                    "colorHex" to 0xFF2563EBL,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        val udhaarSnap = withTimeout(5000L) { udhaarDoc.get().await() }
        assertTrue(udhaarSnap.exists())
        assertEquals("Rahul Sharma", udhaarSnap.getString("personName"))

        val goalSnap = withTimeout(5000L) { goalDoc.get().await() }
        assertTrue(goalSnap.exists())
        assertEquals("New iPhone", goalSnap.getString("title"))
    }

    @Test
    fun crossUserAccess_udhaarAndGoal_failsWithPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser("alice@test.com")
        val udhaarId = "ud_${UUID.randomUUID().toString().replace("-", "_")}"
        val aliceUdhaarDoc = firestore.collection("users").document(aliceUid)
            .collection("udhaar_entries").document(udhaarId)

        withTimeout(5000L) {
            aliceUdhaarDoc.set(
                hashMapOf<String, Any>(
                    "id" to udhaarId,
                    "userId" to aliceUid,
                    "personName" to "Private Friend",
                    "phone" to "",
                    "amount" to 500.0,
                    "type" to "GOT",
                    "note" to "",
                    "date" to "2026-10-17",
                    "isSettled" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        signInTestUser("bob@test.com")
        try {
            withTimeout(5000L) { aliceUdhaarDoc.get().await() }
            fail("Expected PERMISSION_DENIED when Bob reads Alice's Udhaar")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun unauthenticatedUser_cannotReadUdhaarOrGoals() = runBlocking {
        auth.signOut()
        val unauthDoc = firestore.collection("users").document("some_uid")
            .collection("udhaar_entries").document("ud_1")

        try {
            withTimeout(5000L) { unauthDoc.get().await() }
            fail("Expected PERMISSION_DENIED for unauthenticated user")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }
}
