package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalAuthState
import com.example.data.local.LocalAuthStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AuthViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val authStore = LocalAuthStore(application)
    private val initial = authStore.loadInitialState()

    private val _authState = MutableStateFlow(initial)
    val authState: StateFlow<LocalAuthState> = _authState.asStateFlow()

    private val _isSignUpMode = MutableStateFlow(!initial.hasRegisteredAccount)
    val isSignUpMode: StateFlow<Boolean> = _isSignUpMode.asStateFlow()

    private val _emailInput = MutableStateFlow(initial.lastEmail)
    val emailInput: StateFlow<String> = _emailInput.asStateFlow()

    private val _nameInput = MutableStateFlow("")
    val nameInput: StateFlow<String> = _nameInput.asStateFlow()

    private val _passwordInput = MutableStateFlow("")
    val passwordInput: StateFlow<String> = _passwordInput.asStateFlow()

    private val _confirmPasswordInput = MutableStateFlow("")
    val confirmPasswordInput: StateFlow<String> = _confirmPasswordInput.asStateFlow()

    private val _staySignedIn = MutableStateFlow(initial.staySignedIn)
    val staySignedIn: StateFlow<Boolean> = _staySignedIn.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var failedAttempts = 0
    private var lockoutUntilMs = 0L

    fun setSignUpMode(signUp: Boolean) {
        _isSignUpMode.value = signUp
        _errorMessage.value = null
        _passwordInput.value = ""
        _confirmPasswordInput.value = ""
    }

    fun onEmailChanged(value: String) {
        _emailInput.value = value
        _errorMessage.value = null
    }

    fun onNameChanged(value: String) {
        _nameInput.value = value
        _errorMessage.value = null
    }

    fun onPasswordChanged(value: String) {
        _passwordInput.value = value
        _errorMessage.value = null
    }

    fun onConfirmPasswordChanged(value: String) {
        _confirmPasswordInput.value = value
        _errorMessage.value = null
    }

    fun onStaySignedInChanged(checked: Boolean) {
        _staySignedIn.value = checked
    }

    fun submit() {
        val now = System.currentTimeMillis()
        if (now < lockoutUntilMs) {
            val remainingSec = ((lockoutUntilMs - now) / 1000L).coerceAtLeast(1)
            _errorMessage.value = "Too many failed attempts. Please wait ${remainingSec}s and try again."
            return
        }

        val email = _emailInput.value
        val name = _nameInput.value
        val password = _passwordInput.value
        val confirm = _confirmPasswordInput.value
        val keepSignedIn = _staySignedIn.value
        val signUp = _isSignUpMode.value

        if (signUp && password != confirm) {
            _errorMessage.value = "Passwords do not match."
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                val result = withContext(Dispatchers.Default) {
                    if (signUp) {
                        authStore.signUp(name, email, password, keepSignedIn)
                    } else {
                        authStore.signIn(email, password, keepSignedIn)
                    }
                }
                result.fold(
                    onSuccess = { nextState ->
                        failedAttempts = 0
                        lockoutUntilMs = 0L
                        _passwordInput.value = ""
                        _confirmPasswordInput.value = ""
                        _authState.value = nextState
                    },
                    onFailure = { err ->
                        if (!signUp) {
                            failedAttempts++
                            if (failedAttempts >= 5) {
                                lockoutUntilMs = System.currentTimeMillis() + 15_000L
                                failedAttempts = 0
                            }
                        }
                        _errorMessage.value = err.localizedMessage ?: "Authentication failed."
                    }
                )
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun signOut() {
        val next = authStore.signOut()
        _authState.value = next
        _isSignUpMode.value = !next.hasRegisteredAccount
        _emailInput.value = next.lastEmail
        _passwordInput.value = ""
        _confirmPasswordInput.value = ""
        _staySignedIn.value = false
        _errorMessage.value = null
    }

    fun resetForgottenAccount() {
        viewModelScope.launch {
            val next = authStore.resetAccount(_emailInput.value)
            _authState.value = next
            _isSignUpMode.value = !next.hasRegisteredAccount
            _emailInput.value = next.lastEmail
            _passwordInput.value = ""
            _confirmPasswordInput.value = ""
            _errorMessage.value = null
        }
    }
}
