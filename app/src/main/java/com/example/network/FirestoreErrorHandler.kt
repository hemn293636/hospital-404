package com.example.network

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONObject

enum class OperationType {
  CREATE,
  UPDATE,
  DELETE,
  LIST,
  GET,
  WRITE,
}

object FirestoreErrorHandler {
  private const val TAG = "Ward404Firestore"

  fun handleError(error: Exception, operationType: OperationType, path: String?): String {
    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val payload = JSONObject().apply {
      put("error", error.message ?: error.javaClass.simpleName)
      put("operationType", operationType.name)
      put("path", path ?: "unknown")
      put(
        "authInfo",
        JSONObject().apply {
          put("userId", currentUser?.uid ?: "unauthenticated")
          put("isAnonymous", currentUser?.isAnonymous ?: false)
          put("providerCount", currentUser?.providerData?.size ?: 0)
        },
      )
    }
    Log.e(TAG, payload.toString(), error)
    return payload.toString()
  }
}
