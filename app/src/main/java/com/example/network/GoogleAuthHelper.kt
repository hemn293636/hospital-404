package com.example.network

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface AuthResult {
  data class Success(val user: FirebaseUser) : AuthResult
  data object Cancelled : AuthResult
  data object NoCredential : AuthResult
  data class Error(val messageKurdish: String) : AuthResult
}

fun Context?.findActivity(): Activity? {
  var ctx = this
  while (ctx is ContextWrapper) {
    if (ctx is Activity) return ctx
    ctx = ctx.baseContext
  }
  return null
}

object GoogleAuthHelper {

  suspend fun attemptAutoSignIn(context: Context): AuthResult {
    val existing = Firebase.auth.currentUser
    if (existing != null) return AuthResult.Success(existing)

    val activity = context.findActivity() ?: return AuthResult.NoCredential
    val serverClientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()
    if (serverClientId.isNullOrBlank()) return AuthResult.NoCredential

    val credentialManager = CredentialManager.create(activity)
    return try {
      val option = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(serverClientId)
        .setAutoSelectEnabled(true)
        .build()
      val request = GetCredentialRequest.Builder()
        .addCredentialOption(option)
        .build()
      val response = credentialManager.getCredential(activity, request)
      handleCredentialResponse(response.credential)
    } catch (e: CancellationException) {
      throw e
    } catch (_: GetCredentialCancellationException) {
      AuthResult.Cancelled
    } catch (_: NoCredentialException) {
      AuthResult.NoCredential
    } catch (_: Exception) {
      AuthResult.NoCredential
    }
  }

  suspend fun signInWithGoogle(context: Context): AuthResult {
    val activity = context.findActivity()
      ?: return AuthResult.Error("پەنجەرەی سەرەکی نەدۆزرایەوە.")
    val serverClientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()
    if (serverClientId.isNullOrBlank()) {
      return AuthResult.Error("ڕێکخستنی چوونەژوورەوەی گووگڵ ئامادە نییە.")
    }

    val credentialManager = CredentialManager.create(activity)
    return try {
      val option = GetSignInWithGoogleOption.Builder(serverClientId).build()
      val request = GetCredentialRequest.Builder()
        .addCredentialOption(option)
        .build()
      val response = credentialManager.getCredential(activity, request)
      handleCredentialResponse(response.credential)
    } catch (e: CancellationException) {
      throw e
    } catch (_: GetCredentialCancellationException) {
      AuthResult.Cancelled
    } catch (_: NoCredentialException) {
      AuthResult.Error("هیچ هەژمارێکی گووگڵ لەسەر ئامێرەکە نەدۆزرایەوە.")
    } catch (e: GetCredentialException) {
      AuthResult.Error("هەڵەی چوونەژوورەوە: ${e.message ?: "دووبارە هەوڵبدەرەوە"}")
    } catch (e: Exception) {
      AuthResult.Error("نەتوانرا چوونەژوورەوە تەواوبکرێت: ${e.message ?: "هەڵەی نەزانراو"}")
    }
  }

  private suspend fun handleCredentialResponse(credential: androidx.credentials.Credential): AuthResult {
    if (credential is CustomCredential &&
      credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
      return try {
        val tokenCred = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCred = GoogleAuthProvider.getCredential(tokenCred.idToken, null)
        val authResult = Firebase.auth.signInWithCredential(firebaseCred).await()
        val user = authResult.user
        if (user != null) {
          AuthResult.Success(user)
        } else {
          AuthResult.Error("هەژمارەکە نەدۆزرایەوە، دووبارە هەوڵبدەرەوە.")
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: GoogleIdTokenParsingException) {
        AuthResult.Error("کێشە لە خوێندنەوەی ناسنامەی گووگڵ هەیە.")
      } catch (e: Exception) {
        AuthResult.Error("نەتوانرا لەگەڵ سێرڤەر پەیوەندی بکرێت: ${e.message ?: ""}")
      }
    }
    return AuthResult.Error("جۆری چوونەژوورەوەکە پاڵپشتی ناکرێت.")
  }

  suspend fun signOut(context: Context) {
    withContext(NonCancellable) {
      runCatching {
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
      }
      Firebase.auth.signOut()
    }
  }
}
