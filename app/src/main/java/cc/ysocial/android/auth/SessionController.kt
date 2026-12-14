package cc.ysocial.android.auth

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import cc.ysocial.shared.api.AppLogin
import cc.ysocial.shared.api.AppLoginResult
import cc.ysocial.shared.api.AuthApi
import cc.ysocial.shared.contract.Session
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import cc.ysocial.shared.contract.SessionUser
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.compose.runtime.mutableIntStateOf
import cc.ysocial.shared.contract.NavigationItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job

/** Where sign-in stands. The UI shows one screen per state. */
sealed interface AuthState {
    /** Reading the session from the API. */
    data object Loading : AuthState

    /** No session. [error] is why the last sign-in attempt failed, if it did. */
    data class SignedOut(val error: AuthError? = null) : AuthState

    /** Signed in, but no ysocial profile yet. */
    data class Onboarding(val session: Session.Onboarding) : AuthState

    /** Signed in with a profile. [Session.Active.termsCurrent] `false` means terms must be accepted again. */
    data class Active(val session: Session.Active) : AuthState

    /** There is a token, but the API couldn't be asked whether it's still valid. */
    data class Unreachable(val error: AuthError) : AuthState
}

/** An error to show: the API's code and the trace code people can report. */
data class AuthError(val code: String, val traceCode: String? = null) {
    companion object {
        fun from(error: ApiError) = AuthError(error.code, error.traceCode)
    }
}

/**
 * Signs in with the shared [AppLogin] flow and keeps the session state:
 *
 * 1. [signIn] opens the API's login page in a Custom Tab, with a PKCE challenge.
 * 2. The API redirects to [REDIRECT_URI]; MainActivity passes that to [handleRedirect], which trades
 *    the code for a session token (stored by [tokenStore]) and loads the session.
 *
 * A 401 on any request makes the shared client remove the token, which signs out here too.
 */
class SessionController(
    private val baseUrl: String,
    private val authApi: AuthApi,
    private val tokenStore: KeystoreTokenStore,
    private val scope: CoroutineScope,
    /** Saves whether the viewer's feed is tuned to them. */
    private val setPersonalized: suspend (Boolean) -> Unit,
    /** Remembers which accounts were on the waitlist, to welcome them once they aren't. */
    private val waitlist: SharedPreferences,
) {
    var state: AuthState by mutableStateOf(
        if (tokenStore.get() == null) AuthState.SignedOut() else AuthState.Loading,
    )
        private set

    /** Counts up whenever something about the account changed: see [reloadQuietly]. */
    var reloads by mutableIntStateOf(0)
        private set

    /** A sign-in step, onboarding or terms request is running. */
    var busy by mutableStateOf(false)
        private set

    /** Why the last onboarding or terms request failed. Cleared when the next one starts. */
    var actionError by mutableStateOf<AuthError?>(null)
        private set

    /** The account was let in since the last time: says so until [welcomed]. */
    var welcome by mutableStateOf(false)
        private set

    /** Who invited the person signing up, if someone did. */
    var invitedBy by mutableStateOf<String?>(null)
        private set

    init {
        tokenStore.onChange = { token ->
            // The shared client removed a token the API rejected: the session is over.
            if (token == null) scope.launch { if (state.isSignedIn) state = AuthState.SignedOut() }
        }
        if (state == AuthState.Loading) refresh()
    }

    /** Reads the session again, e.g. at start or after "Try again". */
    fun refresh() {
        if (tokenStore.get() == null) {
            state = AuthState.SignedOut()
            return
        }
        state = AuthState.Loading
        scope.launch { loadSession() }
    }

    /**
     * Reads the session again without showing the loading screen, e.g. after a live `account`
     * or `approval` event. Failures keep the current state; a rejected token signs out as usual.
     */
    fun reloadQuietly() {
        if (state !is AuthState.Active && state !is AuthState.Onboarding) return
        reloads++
        scope.launch {
            try {
                when (val session = authApi.sessionOnce()) {
                    Session.Anonymous -> {
                        tokenStore.set(null)
                        state = AuthState.SignedOut()
                    }
                    is Session.Onboarding -> state = AuthState.Onboarding(session)
                    is Session.Active -> state = active(session)
                }
            } catch (_: ApiError) {
            }
        }
    }

    /** With an [invite]'s code a new account gets in without waiting. */
    fun signIn(context: Context, invite: String? = null, inviter: String? = null) {
        invitedBy = inviter
        val login = AppLogin.start(baseUrl, REDIRECT_URI, invite)
        tokenStore.pendingVerifier = login.verifier
        state = AuthState.SignedOut()
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, login.url.toUri())
    }

    /** Handles the sign-in redirect. Returns `false` for any other link. */
    fun handleRedirect(uri: Uri): Boolean {
        if (uri.scheme != REDIRECT_SCHEME || uri.host != REDIRECT_HOST || uri.path != REDIRECT_PATH) return false
        val verifier = tokenStore.pendingVerifier
        tokenStore.pendingVerifier = null
        when (val result = AppLogin.parseRedirect(uri.toString())) {
            is AppLoginResult.Failure -> state = AuthState.SignedOut(AuthError(result.error))
            is AppLoginResult.Success -> {
                // Without the verifier the code can't be redeemed; this app didn't start that login.
                if (verifier == null) {
                    state = AuthState.SignedOut(AuthError("invalid_login_code"))
                    return true
                }
                state = AuthState.Loading
                scope.launch {
                    try {
                        authApi.exchangeLoginCode(result.code, verifier)
                    } catch (error: ApiError) {
                        state = AuthState.SignedOut(AuthError.from(error))
                        return@launch
                    }
                    loadSession()
                }
            }
        }
        return true
    }

    /** Finishes signing up, then runs [then]. */
    fun onboard(handle: String, pronouns: String, displayName: String, personalize: Boolean, then: () -> Unit) = action {
        authApi.onboard(handle, pronouns, displayName)
        // Asked again later if this didn't get through.
        try {
            setPersonalized(personalize)
        } catch (_: ApiError) {
        }
        invitedBy = null
        loadSession()
        then()
    }

    /** Deletes a sign-up that wasn't finished. */
    fun discardSignup() = action {
        authApi.discardSignup()
        invitedBy = null
        state = AuthState.SignedOut()
    }

    fun chooseFeed(personalize: Boolean) = action {
        setPersonalized(personalize)
        loadSession()
    }

    fun welcomed() {
        welcome = false
    }

    /** Notices when an account gets off the waitlist, also while the app was closed. */
    private fun active(session: Session.Active): AuthState {
        val id = session.user.id
        if (session.pendingApproval) {
            waitlist.edit { putBoolean(id, true) }
        } else if (session.ban == null && waitlist.contains(id)) {
            waitlist.edit { remove(id) }
            welcome = true
        }
        return AuthState.Active(session)
    }

    fun acceptTerms(version: String) = action {
        authApi.acceptTerms(version)
        loadSession()
    }

    /** Turning off other people's name paints, or their movement. Shown at once; put back if saving fails. */
    fun setNamePaintsDisabled(disabled: Boolean) =
        changeUser({ it.copy(namePaintsDisabled = disabled) }) { authApi.setNamePaintsDisabled(it, disabled) }

    fun setNamePaintAnimationsDisabled(disabled: Boolean) =
        changeUser({ it.copy(namePaintAnimationsDisabled = disabled) }) { authApi.setNamePaintAnimationsDisabled(it, disabled) }

    /**
     * Which shortcuts the navigation has, or null for the usual ones. Shown at once, and saved a
     * moment after the last change, since several often follow each other.
     */
    fun setNavigation(items: List<NavigationItem>?) {
        val user = (state as? AuthState.Active)?.session?.user ?: return
        show(user.id) { it.copy(navigation = items) }
        navigationJob?.cancel()
        navigationJob = scope.launch {
            delay(NAVIGATION_DEBOUNCE_MS)
            try {
                authApi.setNavigationItems(user.id, items)
            } catch (error: ApiError) {
                actionError = AuthError.from(error)
                reloadQuietly()
            }
        }
    }

    private var navigationJob: Job? = null

    private fun changeUser(change: (SessionUser) -> SessionUser, save: suspend (userId: String) -> Unit) {
        val before = (state as? AuthState.Active)?.session?.user ?: return
        action {
            show(before.id, change)
            try {
                save(before.id)
            } catch (error: ApiError) {
                show(before.id) { before }
                throw error
            }
        }
    }

    private fun show(userId: String, change: (SessionUser) -> SessionUser) {
        val active = state as? AuthState.Active ?: return
        if (active.session.user.id == userId) state = AuthState.Active(active.session.copy(user = change(active.session.user)))
    }

    fun signOut() {
        scope.launch {
            busy = true
            // Signed out locally either way; the server session ends at its expiry if this fails.
            try {
                authApi.logout()
            } catch (_: ApiError) {
            } finally {
                tokenStore.set(null)
                busy = false
                state = AuthState.SignedOut()
            }
        }
    }

    private fun action(block: suspend () -> Unit) {
        if (busy) return
        actionError = null
        busy = true
        scope.launch {
            try {
                block()
            } catch (error: ApiError) {
                actionError = AuthError.from(error)
            } finally {
                busy = false
            }
        }
    }

    private suspend fun loadSession() {
        state = try {
            when (val session = authApi.sessionOnce()) {
                Session.Anonymous -> {
                    tokenStore.set(null)
                    AuthState.SignedOut()
                }
                is Session.Onboarding -> AuthState.Onboarding(session)
                is Session.Active -> active(session)
            }
        } catch (error: ApiError) {
            if (error.status == 401) AuthState.SignedOut() else AuthState.Unreachable(AuthError.from(error))
        }
    }

    private val AuthState.isSignedIn get() = this is AuthState.Onboarding || this is AuthState.Active

    companion object {
        private const val NAVIGATION_DEBOUNCE_MS = 700L
        private const val REDIRECT_SCHEME = "ysocial"
        private const val REDIRECT_HOST = "auth"
        private const val REDIRECT_PATH = "/callback"

        /** Must be listed in the API's `APP_REDIRECT_URIS`, and matches the manifest's intent filter. */
        const val REDIRECT_URI = "$REDIRECT_SCHEME://$REDIRECT_HOST$REDIRECT_PATH"
    }
}
