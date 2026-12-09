package app.huashan.reedflow

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import app.huashan.reedflow.ui.ReedFlowRoute
import app.huashan.reedflow.ui.ReedFlowViewModel
import app.huashan.reedflow.ui.home.ReedFlowRootApp
import app.huashan.reedflow.ui.reader.LocalReaderFontPreviews
import app.huashan.reedflow.ui.reader.ReaderFontPreviews
import app.huashan.reedflow.ui.theme.AppearanceMode
import app.huashan.reedflow.ui.theme.ReedFlowTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: ReedFlowViewModel = viewModel()
            val state by vm.uiState.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isModalSheetOpen = state.route == ReedFlowRoute.SettingsAndSync ||
                state.route is ReedFlowRoute.AddAndAccounts ||
                state.route is ReedFlowRoute.ConnectMiniflux ||
                state.route == ReedFlowRoute.PrivacyAndLicenses
            val useDarkThemeBars = when (state.preferences.appearanceMode) {
                AppearanceMode.SYSTEM -> systemDark
                AppearanceMode.LIGHT -> false
                AppearanceMode.MATTE_DARK, AppearanceMode.PURE_OLED -> true
            }
            val useDarkStatusBar = useDarkThemeBars || isModalSheetOpen

            LaunchedEffect(useDarkStatusBar, useDarkThemeBars) {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkStatusBar) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (useDarkThemeBars) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            val fontPreviews = remember(vm) {
                ReaderFontPreviews(vm::previewFontFamily, vm::previewImportedFontFamily)
            }
            ReedFlowTheme(appearanceMode = state.preferences.appearanceMode) {
                CompositionLocalProvider(LocalReaderFontPreviews provides fontPreviews) {
                    ReedFlowRootApp(viewModel = vm)
                }
            }
        }
    }
}
