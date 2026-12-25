package com.luna.cycletracker.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

sealed class CalendarAuthOutcome {
    data class Authorized(val accessToken: String) : CalendarAuthOutcome()
    data class NeedsResolution(val pendingIntent: PendingIntent) : CalendarAuthOutcome()
    data class Error(val message: String) : CalendarAuthOutcome()
}

class GoogleAuthManager(private val context: Context) {
    private val calendarScope = Scope("https://www.googleapis.com/auth/calendar")
    private val calendarReadOnlyScope = Scope("https://www.googleapis.com/auth/calendar.readonly")

    private val signInClient by lazy {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(calendarScope)
            .build()
        GoogleSignIn.getClient(context, gso)
    }

    fun getSignInIntent(): Intent = signInClient.signInIntent

    fun getSignedInEmail(): String? = GoogleSignIn.getLastSignedInAccount(context)?.email

    fun extractEmailFromResult(data: Intent?): Result<String> {
        return runCatching {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            val account = task.getResult(ApiException::class.java)
            account.email ?: throw IllegalStateException("Google account email not returned.")
        }.recoverCatching { err ->
            if (err is ApiException && err.statusCode == 10) {
                throw IllegalStateException(
                    "Google Sign-In is not configured yet for this app's SHA-1 fingerprint. See SETUP.md to register an OAuth Client ID."
                )
            }
            throw err
        }
    }

    suspend fun authorizeCalendar(readOnly: Boolean = false): CalendarAuthOutcome {
        return try {
            val scope = if (readOnly) calendarReadOnlyScope else calendarScope
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(scope))
                .build()

            val result = suspendCancellableCoroutine { cont ->
                Identity.getAuthorizationClient(context)
                    .authorize(request)
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }

            if (result.hasResolution()) {
                val pi = result.pendingIntent
                if (pi != null) {
                    CalendarAuthOutcome.NeedsResolution(pi)
                } else {
                    CalendarAuthOutcome.Error("Google authorization requires user consent, but no prompt was provided.")
                }
            } else {
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    CalendarAuthOutcome.Authorized(token)
                } else {
                    CalendarAuthOutcome.Error("Could not obtain Google Calendar access token.")
                }
            }
        } catch (e: Exception) {
            CalendarAuthOutcome.Error(e.message ?: "Google Calendar authorization failed.")
        }
    }

    fun getTokenFromAuthorizationResult(data: Intent?): String? {
        if (data == null) return null
        return runCatching {
            Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
                .accessToken
        }.getOrNull()
    }

    suspend fun signOut() {
        runCatching {
            suspendCancellableCoroutine { cont ->
                signInClient.signOut()
                    .addOnCompleteListener { cont.resume(Unit) }
            }
        }
    }
}
