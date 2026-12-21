package com.codewithrish.pdfreader.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.ui.theme.StudioButton
import com.codewithrish.pdfreader.ui.theme.StudioPanel
import com.codewithrish.pdfreader.ui.theme.studioPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MobileOnboarding() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("mobile_intro", 0) }
    var seen by rememberSaveable { mutableStateOf(prefs.getBoolean("completed", false)) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    if (seen) return
    val palette = studioPalette()
    val complete = {
        prefs.edit().putBoolean("completed", true).apply()
        seen = true
    }
    TrackScreenViewEvent("mobile_onboarding")
    BasicAlertDialog(onDismissRequest = complete) {
        StudioPanel(Modifier.widthIn(max = 440.dp).fillMaxWidth()) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.onboard_progress, page + 1), Modifier.weight(1f), color = palette.muted)
                    TextButton(onClick = complete) { Text(stringResource(R.string.onboard_skip)) }
                }
                Crossfade(page, label = "onboarding page") { step ->
                    val (title, copy, icon) = when (step) {
                        0 -> Triple(R.string.onboard_private_title, R.string.onboard_private_body, Icons.Outlined.Shield)
                        1 -> Triple(R.string.onboard_form_title, R.string.onboard_form_body, Icons.Outlined.Description)
                        else -> Triple(R.string.onboard_pin_title, R.string.onboard_pin_body, Icons.Outlined.PushPin)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(icon, null, Modifier.size(36.dp), tint = palette.indigo)
                        Text(stringResource(title), style = MaterialTheme.typography.headlineSmall, color = palette.ink)
                        Text(stringResource(copy), style = MaterialTheme.typography.bodyMedium, color = palette.muted)
                    }
                }
                StudioButton(onClick = { if (page < 2) page++ else complete() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (page == 2) R.string.onboard_done else R.string.onboard_next), color = com.codewithrish.pdfreader.ui.theme.StudioOnPrimary)
                }
            }
        }
    }
}
