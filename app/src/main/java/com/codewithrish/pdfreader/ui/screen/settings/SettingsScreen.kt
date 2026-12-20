package com.codewithrish.pdfreader.ui.screen.settings

import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.codewithrish.pdfreader.BuildConfig
import com.codewithrish.pdfreader.core.designsystem.component.CwrAlertDialog
import com.codewithrish.pdfreader.core.designsystem.component.CwrContentBox
import com.codewithrish.pdfreader.ui.util.launchCustomTab
import com.codewithrish.pdfreader.ui.util.openPlayStoreForRating
import com.codewithrish.pdfreader.ui.util.shareApp

@Composable
fun SettingsScreen(
    state: SettingsUiState = SettingsUiState(),
    onEvent: (SettingsUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    goToThemeSettings: () -> Unit,
    goToLanguageSettings: () -> Unit,
) {
    TrackScreenViewEvent("settings")
    val context = LocalContext.current

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
        content = { paddingValues ->
            CwrContentBox(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                state.appVersion?.let { appVersion ->
                    CwrAlertDialog(
                        title = "App Version",
                        description = "Version $appVersion Build ${BuildConfig.VERSION_CODE}",
                        confirmButtonText = "OK",
                        cancelButtonText = "Cancel",
                        positiveClick = {
                            onEvent(SettingsUiEvent.AppVersionClick(appVersion = null))
                        }
                    )
                }
                SettingsContent(
                    goToThemeSettings = goToThemeSettings,
                    goToLanguageSettings = goToLanguageSettings,
                    openPlayStoreForRating = {
                        context.openPlayStoreForRating()
                        onEvent(SettingsUiEvent.RateUsClick)
                    },
                    shareAppClick = {
                        context.shareApp()
                        onEvent(SettingsUiEvent.ShareAppClick)
                    },
                    privacyPolicyClick = {
                        context.launchCustomTab("https://www.google.com")
                        onEvent(SettingsUiEvent.PrivacyPolicyClick)
                    },
                    appVersionClick = {
                        onEvent(SettingsUiEvent.AppVersionClick(appVersion = BuildConfig.VERSION_NAME))
                    }
                )
            }
        },
    )
}
