package com.rahuldevmurari.expensepro.util

import android.util.Log
import com.rahuldevmurari.expensepro.auth.AuthManager
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Exception, operationType: OperationType, path: String?): String {
    return try {
        val currentUser = AuthManager.currentUser

        val providerInfoList = currentUser?.providerData?.map { provider ->
            JSONObject().apply {
                put("providerId", provider.providerId)
                put("email", provider.email)
            }
        } ?: emptyList()

        val authInfoJson = JSONObject().apply {
            put("userId", currentUser?.uid)
            put("email", currentUser?.email)
            put("emailVerified", currentUser?.isEmailVerified)
            put("tenantId", currentUser?.tenantId)
            put("providerInfo", JSONArray(providerInfoList))
        }

        val errorInfoJson = JSONObject().apply {
            put("error", exception.message ?: exception.toString())
            put("operationType", operationType.value)
            put("path", path)
            put("authInfo", authInfoJson)
        }

        val jsonString = errorInfoJson.toString()
        StartupSafety.recordException("FirestoreError", "Firestore Error: $jsonString", exception)
        jsonString
    } catch (t: Throwable) {
        Log.e("FirestoreError", "Firestore Error (${operationType.value} on $path): ${exception.message}", exception)
        Log.w("FirestoreError", "Secondary error building Firestore error payload: ${t.message}")
        exception.message ?: exception.toString()
    }
}
