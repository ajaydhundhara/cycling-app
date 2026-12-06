package com.velo.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.velo.app.ui.VeloApp
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.ThemePreference
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainActivityViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Keep the splash until preferences load, so the wrong theme never flashes.
        splash.setKeepOnScreenCondition { viewModel.uiState.value is MainActivityUiState.Loading }
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val ready = uiState as? MainActivityUiState.Ready ?: return@setContent
            VeloTheme(darkTheme = ready.theme.isDark()) {
                VeloApp()
            }
        }
    }
}

@Composable
private fun ThemePreference.isDark(): Boolean = resolveDarkTheme(this, systemInDarkTheme = isSystemInDarkTheme())

/** Resolves the user's theme choice against the current system setting. */
internal fun resolveDarkTheme(preference: ThemePreference, systemInDarkTheme: Boolean): Boolean = when (preference) {
    ThemePreference.SYSTEM -> systemInDarkTheme
    ThemePreference.LIGHT -> false
    ThemePreference.DARK -> true
}
