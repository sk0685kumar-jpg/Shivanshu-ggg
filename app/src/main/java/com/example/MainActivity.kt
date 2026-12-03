package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.data.local.AppSettings
import com.example.data.local.PreferencesRepository
import com.example.domain.ThemePreference
import com.example.ui.AuthScreen
import com.example.ui.AuthViewModel
import com.example.ui.ChatScreen
import com.example.ui.ChatViewModel
import com.example.ui.theme.ShivamIaioTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val prefsRepo = remember { PreferencesRepository(applicationContext) }
            val settings by prefsRepo.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AppSettings()
            )
            val authViewModel: AuthViewModel = viewModel()
            val authState by authViewModel.authState.collectAsStateWithLifecycle()

            val darkTheme = when (settings.themePreference) {
                ThemePreference.DARK -> true
                ThemePreference.LIGHT -> false
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
            }

            ShivamIaioTheme(darkTheme = darkTheme) {
                if (!authState.isUnlocked) {
                    AuthScreen(viewModel = authViewModel)
                } else {
                    val userKey = authState.currentEmail ?: "user"
                    key(userKey) {
                        val chatViewModel: ChatViewModel = viewModel(key = userKey)
                        ChatScreen(
                            viewModel = chatViewModel,
                            signedInEmail = authState.currentEmail.orEmpty(),
                            onSignOut = { authViewModel.signOut() }
                        )
                    }
                }
            }
        }
    }
}
