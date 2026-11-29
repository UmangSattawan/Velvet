/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignitrondev.umangsattawan.core.auth.SessionManager
import com.ignitrondev.umangsattawan.domain.auth.AuthRepository
import com.ignitrondev.umangsattawan.domain.auth.AuthState
import com.ignitrondev.umangsattawan.domain.update.AppInfo
import com.ignitrondev.umangsattawan.provider.api.ProviderSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val appInfo: AppInfo,
) : ViewModel() {
    val authState: StateFlow<AuthState> = auth.state
    val installedVersion: String get() = appInfo.versionName

    private val _isCheckingSubscription = MutableStateFlow(false)
    val isCheckingSubscription: StateFlow<Boolean> = _isCheckingSubscription.asStateFlow()

    fun checkSubscription() {
        if (_isCheckingSubscription.value) return
        viewModelScope.launch {
            _isCheckingSubscription.value = true
            try {
                auth.refreshAccount()
            } finally {
                _isCheckingSubscription.value = false
            }
        }
    }

    fun signOut() {
        viewModelScope.launch { auth.signOut() }
    }
}

/** Sign-in flow state: the WebView, then checking the captured session, then a result. */
sealed interface SignInState {
    data object Browsing : SignInState
    data object Checking : SignInState
    data object Failed : SignInState
    data object Done : SignInState
}

@HiltViewModel
class SignInViewModel @Inject constructor(
    private val sessions: SessionManager,
) : ViewModel() {
    private val _state = MutableStateFlow<SignInState>(SignInState.Browsing)
    val state: StateFlow<SignInState> = _state.asStateFlow()

    fun onSession(session: ProviderSession) {
        if (_state.value != SignInState.Browsing) return
        _state.value = SignInState.Checking
        viewModelScope.launch {
            _state.value = if (sessions.completeSignIn(session)) SignInState.Done else SignInState.Failed
        }
    }

    fun retry() {
        _state.value = SignInState.Browsing
    }
}
