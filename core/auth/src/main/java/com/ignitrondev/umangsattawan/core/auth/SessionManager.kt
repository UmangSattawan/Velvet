/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.core.auth

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import com.ignitrondev.umangsattawan.domain.auth.AuthRepository
import com.ignitrondev.umangsattawan.domain.auth.AuthState
import com.ignitrondev.umangsattawan.provider.api.AccountSessionProvider
import com.ignitrondev.umangsattawan.provider.api.ProviderSession
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the YouTube Music session (spec section 12.1). Restores a saved session at startup,
 * accepts a new one from the sign-in screen after checking that it works, and signs out
 * completely. The session only ever lives in [SessionVault] and in the provider's memory.
 */
@Singleton
class SessionManager @Inject constructor(
    @ApplicationContext context: Context,
    private val provider: AccountSessionProvider,
) : AuthRepository {

    private val vault = SessionVault(context)
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<AuthState>(AuthState.Restoring)
    override val state: StateFlow<AuthState> = _state.asStateFlow()

    init {
        scope.launch { restore() }
    }

    private suspend fun restore() {
        val stored = lock.withLock {
            val saved = vault.readStored()
            if (saved == null) {
                _state.value = AuthState.SignedOut
                return
            }
            provider.applySession(saved.toProviderSession())
            if (!saved.accountName.isNullOrBlank()) {
                // Immediately unblock Home feed loading on frame 0 using cached profile metadata
                _state.value = AuthState.SignedIn(
                    name = saved.accountName,
                    handle = saved.accountHandle,
                    avatarUrl = saved.accountAvatarUrl,
                    isPremium = saved.isPremium,
                )
            }
            saved
        }

        // Verify/refresh account metadata off the critical path so startup never waits on accountMenu
        val account = provider.currentAccount()
        lock.withLock {
            if (_state.value is AuthState.SignedOut) return@withLock
            if (account != null) {
                vault.write(
                    session = stored.toProviderSession(),
                    accountName = account.name,
                    accountHandle = account.handle,
                    accountAvatarUrl = account.avatarUrl,
                    isPremium = account.isPremium,
                )
                _state.value = AuthState.SignedIn(account.name, account.handle, account.avatarUrl, account.isPremium)
            } else if (stored.accountName.isNullOrBlank()) {
                // Keep it applied: the failure may be offline. The UI offers to sign in again.
                _state.value = AuthState.SessionExpired
            }
        }
    }

    /**
     * Uses [session] if it belongs to a real account, then stores it encrypted.
     * @return false when the session does not work (nothing is stored).
     */
    suspend fun completeSignIn(session: ProviderSession): Boolean = lock.withLock {
        withContext(Dispatchers.IO) {
            provider.applySession(session)
            val account = provider.currentAccount()
            if (account == null) {
                provider.applySession(vault.read())
                return@withContext false
            }
            vault.write(
                session = session,
                accountName = account.name,
                accountHandle = account.handle,
                accountAvatarUrl = account.avatarUrl,
                isPremium = account.isPremium,
            )
            _state.value = AuthState.SignedIn(account.name, account.handle, account.avatarUrl, account.isPremium)
            true
        }
    }

    override suspend fun refreshAccount() = lock.withLock {
        withContext(Dispatchers.IO) {
            val saved = vault.read() ?: return@withContext
            provider.applySession(saved)
            val account = provider.currentAccount() ?: return@withContext
            vault.write(
                session = saved,
                accountName = account.name,
                accountHandle = account.handle,
                accountAvatarUrl = account.avatarUrl,
                isPremium = account.isPremium,
            )
            _state.value = AuthState.SignedIn(account.name, account.handle, account.avatarUrl, account.isPremium)
        }
    }

    override suspend fun signOut() = lock.withLock {
        withContext(Dispatchers.IO) { vault.clear() }
        provider.applySession(null)
        withContext(Dispatchers.Main) { clearWebSession() }
        _state.value = AuthState.SignedOut
    }
}

/** Removes every cookie and web storage the sign-in WebView kept. Main thread only. */
internal fun clearWebSession() {
    CookieManager.getInstance().removeAllCookies(null)
    CookieManager.getInstance().flush()
    WebStorage.getInstance().deleteAllData()
}
