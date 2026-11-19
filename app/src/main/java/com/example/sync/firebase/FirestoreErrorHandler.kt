package com.example.sync.firebase

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONObject

enum class OperationType {
    CREATE, UPDATE, DELETE, LIST, GET, WRITE
}

data class FirestoreErrorInfo(
    val error: String,
    val operationType: OperationType,
    val path: String?,
    val uid: String?,
    val email: String?
)

fun handleFirestoreError(
    e: Exception,
    operationType: OperationType,
    path: String?,
    auth: FirebaseAuth
): Nothing {
    val user = auth.currentUser
    val json = JSONObject().apply {
        put("error", e.message ?: "Unknown Firestore error")
        put("operationType", operationType.name)
        put("path", path ?: "")
        put("uid", user?.uid ?: "")
        put("email", user?.email ?: "")
    }.toString()
    Log.e("MRShopFirestore", "Firestore Error: $json", e)
    throw IllegalStateException(json, e)
}
