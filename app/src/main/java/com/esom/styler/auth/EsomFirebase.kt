package com.esom.styler.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.esom.styler.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/**
 * ESOM's Firebase project. These are public client identifiers (not secrets):
 * Firebase security comes from Auth, App Check and project rules, not from hiding these.
 */
object EsomFirebase {
    private const val API_KEY = "AIzaSyDOLTUJenMffmKSXZ6lgbMm8tH5p1y265Q"
    private const val APP_ID = "1:739357080888:android:44bb23ef9cac346b55d5cd"
    private const val PROJECT_ID = "esom-styler"
    private const val SENDER_ID = "739357080888"
    const val WEB_CLIENT_ID = "739357080888-r1j7k5uov63jaenrva7bbj9ahgbcjqsq.apps.googleusercontent.com"

    fun init(context: Context) {
        if (FirebaseApp.getApps(context).isNotEmpty()) return
        FirebaseApp.initializeApp(
            context,
            FirebaseOptions.Builder()
                .setApiKey(API_KEY)
                .setApplicationId(APP_ID)
                .setProjectId(PROJECT_ID)
                .setGcmSenderId(SENDER_ID)
                .setStorageBucket("$PROJECT_ID.firebasestorage.app")
                .build(),
        )
        installAppCheck(context)
    }

    /**
     * Test builds pass App Check with a debug token registered in the Firebase console.
     * The token is injected at build time from the APP_CHECK_DEBUG_TOKEN secret, never stored in the code.
     * For the Play Store release, switch to Play Integrity.
     */
    private fun installAppCheck(context: Context) {
        val token = BuildConfig.APP_CHECK_DEBUG_TOKEN
        if (token.isBlank()) return
        val app = FirebaseApp.getInstance()
        // The debug provider reads its secret from this store; seed it with the registered token.
        context.getSharedPreferences("com.google.firebase.appcheck.debug.store." + app.persistenceKey, Context.MODE_PRIVATE)
            .edit()
            .putString("com.google.firebase.appcheck.debug.DEBUG_SECRET", token)
            .commit()
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
    }
}

data class EsomUser(val uid: String, val email: String?, val name: String?, val photoUrl: String?)

class AuthException(message: String) : Exception(message)

/** Sign-in with Google or email for an ESOM account. */
class AuthManager(context: Context) {
    private val appContext = context.applicationContext
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private val _user = MutableStateFlow<EsomUser?>(null)
    val user: StateFlow<EsomUser?> = _user.asStateFlow()

    val isSignedIn: Boolean get() = auth.currentUser != null

    init {
        auth.addAuthStateListener { _user.value = it.currentUser?.toEsom() }
        _user.value = auth.currentUser?.toEsom()
    }

    private fun FirebaseUser.toEsom() = EsomUser(uid, email, displayName, photoUrl?.toString())

    suspend fun signInWithGoogle(activity: Activity) {
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(EsomFirebase.WEB_CLIENT_ID).build())
            .build()
        val result = try {
            CredentialManager.create(activity).getCredential(activity, request)
        } catch (e: GetCredentialCancellationException) {
            return
        } catch (e: GetCredentialException) {
            throw AuthException("Google sign-in didn't work: ${e.message ?: e.type}")
        }
        val cred = result.credential
        if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw AuthException("Unexpected sign-in result. Try again.")
        }
        val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
        firebase { auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await() }
    }

    suspend fun signInWithEmail(email: String, password: String) {
        validate(email, password)
        firebase { auth.signInWithEmailAndPassword(email.trim(), password).await() }
    }

    suspend fun createAccount(email: String, password: String) {
        validate(email, password)
        firebase {
            auth.createUserWithEmailAndPassword(email.trim(), password).await()
            runCatching { auth.currentUser?.sendEmailVerification()?.await() }
        }
    }

    suspend fun resetPassword(email: String) {
        if (email.isBlank()) throw AuthException("Type your email first.")
        firebase { auth.sendPasswordResetEmail(email.trim()).await() }
    }

    suspend fun signOut() {
        auth.signOut()
        runCatching { CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest()) }
    }

    private fun validate(email: String, password: String) {
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) throw AuthException("That email doesn't look right.")
        if (password.length < 6) throw AuthException("Password needs at least 6 characters.")
    }

    private suspend fun firebase(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: FirebaseAuthException) {
            throw AuthException(
                when (e.errorCode) {
                    "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" -> "Wrong email or password."
                    "ERROR_EMAIL_ALREADY_IN_USE" -> "That email already has an account. Sign in instead."
                    "ERROR_WEAK_PASSWORD" -> "Choose a stronger password."
                    "ERROR_TOO_MANY_REQUESTS" -> "Too many tries. Wait a few minutes."
                    else -> e.message ?: "Sign-in failed."
                },
            )
        } catch (e: com.google.firebase.FirebaseNetworkException) {
            throw AuthException("No internet connection.")
        }
    }
}
