package com.codewithrish.pdfreader.ui.screen.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.codewithrish.pdfreader.core.analytics.GrowthProviders
import com.codewithrish.pdfreader.ui.LocalDashboardDockClearance
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.BuildConfig
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.designsystem.component.CwrCardView
import com.codewithrish.pdfreader.core.designsystem.component.CwrHorizontalDivider
import com.codewithrish.pdfreader.core.designsystem.component.CwrIcon
import com.codewithrish.pdfreader.core.designsystem.component.CwrPreviews
import com.codewithrish.pdfreader.core.designsystem.component.CwrText
import com.codewithrish.pdfreader.core.designsystem.icon.CwrIcons
import com.codewithrish.pdfreader.ui.theme.StudioHero
import com.codewithrish.pdfreader.ui.theme.StudioTone
import com.codewithrish.pdfreader.ui.theme.StudioControlShape
import com.codewithrish.pdfreader.ui.theme.studioPalette
import com.codewithrish.pdfreader.ui.theme.materialColor
import com.codewithrish.pdfreader.ui.theme.materialTextStyle

val cornerRadius = 16.dp

@Composable
fun SettingsContent(
    goToThemeSettings: () -> Unit = {},
    goToLanguageSettings: () -> Unit = {},
    shareAppClick: () -> Unit = {},
    openPlayStoreForRating: () -> Unit = {},
    privacyPolicyClick: () -> Unit = {},
    appVersionClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollableState = rememberScrollState()
    var showPro by remember { mutableStateOf(false) }
    var proStatus by remember { mutableStateOf("") }
    var cacheBytes by remember { mutableLongStateOf(0L) }
    var cacheCleared by remember { mutableStateOf(false) }
    LaunchedEffect(context) {
        cacheBytes = withContext(Dispatchers.IO) { folderBytes(context.cacheDir) }
    }
    val previewNotice = stringResource(R.string.pro_preview_notice)

    if (showPro) {
        AlertDialog(
            onDismissRequest = { showPro = false; proStatus = "" },
            title = { Text(stringResource(R.string.pro_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.pro_subtitle))
                    Text(stringResource(R.string.pro_free_note), style = materialTextStyle().bodySmall)
                    Button(onClick = { proStatus = previewNotice }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.pro_lifetime))
                    }
                    OutlinedButton(onClick = { proStatus = previewNotice }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.pro_monthly))
                    }
                    TextButton(onClick = { proStatus = previewNotice }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.pro_restore))
                    }
                    if (proStatus.isNotEmpty()) {
                        Text(proStatus, style = materialTextStyle().bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPro = false; proStatus = "" }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollableState)
            .padding(bottom = LocalDashboardDockClearance.current)
            .padding(16.dp),
    ) {
        StudioHero(
            title = stringResource(R.string.settings),
            subtitle = stringResource(R.string.studio_settings_summary),
            tone = StudioTone.Violet,
            followTheme = true,
            modifier = Modifier.padding(bottom = 16.dp),
        )
        SettingItem(
            title = stringResource(R.string.pro_title),
            startIcon = Icons.Outlined.WorkspacePremium,
            iconTint = studioPalette().amberInk,
            endText = stringResource(R.string.pro_lifetime_short),
            endIcon = CwrIcons.ChevronRight,
            shape = singleItemRoundedCornerShape(),
            onClick = { showPro = true }
        )
        CwrHorizontalDivider(color = materialColor().surface)
        SettingItem(
            title = stringResource(R.string.theme),
            startIcon = CwrIcons.LightTheme,
            iconTint = studioPalette().violetInk,
            endIcon = CwrIcons.ChevronRight,
            shape = firstItemRoundedCornerShape(),
            onClick = goToThemeSettings
        )
        SettingItem(
            title = stringResource(R.string.language),
            startIcon = CwrIcons.Language,
            iconTint = studioPalette().mintInk,
            endIcon = CwrIcons.ChevronRight,
            shape = if (GrowthProviders.notificationsAvailable) RoundedCornerShape(0.dp) else lastItemRoundedCornerShape(),
            onClick = goToLanguageSettings
        )
        if (GrowthProviders.notificationsAvailable) NotificationSettingsItem()
        CwrHorizontalDivider(
            color = materialColor().surface
        )
        SettingItem(
            title = stringResource(R.string.settings_privacy),
            startIcon = Icons.Outlined.Shield,
            iconTint = studioPalette().mintInk,
            endText = stringResource(R.string.settings_offline_badge),
            shape = firstItemRoundedCornerShape(),
        )
        SettingItem(
            title = if (cacheCleared) stringResource(R.string.settings_cache_cleared) else stringResource(R.string.settings_clear_cache),
            startIcon = Icons.Outlined.CleaningServices,
            iconTint = studioPalette().indigo,
            endText = Formatter.formatShortFileSize(context, cacheBytes),
            shape = lastItemRoundedCornerShape(),
            onClick = {
                scope.launch {
                    val remaining = withContext(Dispatchers.IO) {
                        clearTempCache(context.cacheDir)
                        folderBytes(context.cacheDir)
                    }
                    cacheBytes = remaining
                    cacheCleared = true
                }
            }
        )
        CwrHorizontalDivider(
            color = materialColor().surface
        )
        SettingItem(
            title = stringResource(R.string.share_with_your_friends),
            startIcon = CwrIcons.Share,
            shape = firstItemRoundedCornerShape(),
            onClick = shareAppClick
        )
        SettingItem(
            title = stringResource(R.string.rate_us),
            startIcon = CwrIcons.StarRate,
            iconTint = studioPalette().amberInk,
            onClick = openPlayStoreForRating
        )
        SettingItem(
            title = stringResource(R.string.privacy_policy),
            startIcon = CwrIcons.PrivacyPolicy,
            iconTint = studioPalette().roseInk,
            endIcon = CwrIcons.Link,
            onClick = privacyPolicyClick
        )
        SettingItem(
            title = stringResource(R.string.app_version),
            startIcon = CwrIcons.AppVersion,
            endText = "v${BuildConfig.VERSION_NAME}",
            shape = lastItemRoundedCornerShape(),
            onClick = appVersionClick
        )

    }
}

@Composable
fun SettingItem(
    startIcon: ImageVector = CwrIcons.LightTheme,
    endIcon: ImageVector? = null,
    endText: String? = null,
    iconTint: Color = materialColor().onSurfaceVariant,
    shape: RoundedCornerShape = middleItemRoundedCornerShape(),
    title: String,
    textStyle: TextStyle = materialTextStyle().bodyLarge,
    onClick: () -> Unit = {},
) {

    val palette = studioPalette()
    CwrCardView(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 0.dp, end = 0.dp, bottom = 1.dp),
        shape = shape,
        borderColor = palette.line,
        onClick = onClick
    ) {

        Row(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Box(
                Modifier.size(40.dp).background(iconTint.copy(alpha = .14f), StudioControlShape),
                contentAlignment = Alignment.Center,
            ) {
                CwrIcon(imageVector = startIcon, tint = iconTint, contentDescription = null)
            }

            CwrText(
                text = title,
                style = textStyle,
                modifier = Modifier
                    .wrapContentHeight()
                    .weight(1f),
            )

            endIcon?.let {
                CwrIcon(
                    imageVector = endIcon,
                    tint = iconTint,
                    contentDescription = null
                )
            }

            endText?.let {
                CwrText(
                    text = endText,
                    style = textStyle,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }
    }
}

fun singleItemRoundedCornerShape(
    topStart: Dp = cornerRadius,
    topEnd: Dp = cornerRadius,
    bottomStart: Dp = cornerRadius,
    bottomEnd: Dp = cornerRadius
) = RoundedCornerShape(
    topStart = topStart,
    topEnd = topEnd,
    bottomStart = bottomStart,
    bottomEnd = bottomEnd
)

fun firstItemRoundedCornerShape(
    topStart: Dp = cornerRadius,
    topEnd: Dp = cornerRadius,
    bottomStart: Dp = 0.dp,
    bottomEnd: Dp = 0.dp
) = RoundedCornerShape(
    topStart = topStart,
    topEnd = topEnd,
    bottomStart = bottomStart,
    bottomEnd = bottomEnd
)

fun middleItemRoundedCornerShape(
    topStart: Dp = 0.dp,
    topEnd: Dp = 0.dp,
    bottomStart: Dp = 0.dp,
    bottomEnd: Dp = 0.dp
) = RoundedCornerShape(
    topStart = topStart,
    topEnd = topEnd,
    bottomStart = bottomStart,
    bottomEnd = bottomEnd
)

fun lastItemRoundedCornerShape(
    topStart: Dp = 0.dp,
    topEnd: Dp = 0.dp,
    bottomStart: Dp = cornerRadius,
    bottomEnd: Dp = cornerRadius
) = RoundedCornerShape(
    topStart = topStart,
    topEnd = topEnd,
    bottomStart = bottomStart,
    bottomEnd = bottomEnd
)

@CwrPreviews
@Composable
private fun SettingsContentPreview() {
    SettingsContent()
}

@CwrPreviews
@Composable
private fun SettingItemPreview() {
    Column {
        SettingItem(
            title = "Choose Your Vibe: Dark Side or Light Side?",
            startIcon = CwrIcons.DarkTheme,
            endIcon = CwrIcons.ChevronRight,
            textStyle = materialTextStyle().bodySmall,
            shape = firstItemRoundedCornerShape()
        )
        SettingItem(
            title = "Speak Your Mind (or Someone Else’s)",
            startIcon = CwrIcons.Language,
            endIcon = CwrIcons.ChevronRight,
            textStyle = materialTextStyle().bodySmall,
        )
        SettingItem(
            title = "Brag About This App to Your Friends",
            startIcon = CwrIcons.Share,
            endIcon = CwrIcons.ChevronRight,
            shape = lastItemRoundedCornerShape(),
            textStyle = materialTextStyle().bodySmall,
        )
    }
}

@Composable
private fun NotificationSettingsItem() {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val permission = Manifest.permission.POST_NOTIFICATIONS
    val promptHistory = context.getSharedPreferences("notification_permission", android.content.Context.MODE_PRIVATE)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) GrowthProviders.enablePush(context)
    }
    LifecycleResumeEffect(context) {
        if (promptHistory.getBoolean("asked", false)) GrowthProviders.enablePush(context)
        onPauseOrDispose {}
    }
    SettingItem(
        title = stringResource(R.string.app_notifications),
        startIcon = Icons.Outlined.Notifications,
        endIcon = CwrIcons.ChevronRight,
        shape = lastItemRoundedCornerShape(),
    ) {
        val canAsk = !promptHistory.getBoolean("asked", false) ||
            activity?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, permission) } == true
        if (Build.VERSION.SDK_INT >= 33 && canAsk &&
            ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
        ) {
            promptHistory.edit().putBoolean("asked", true).apply()
            launcher.launch(permission)
        } else {
            promptHistory.edit().putBoolean("asked", true).apply()
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
    }
}

private fun folderBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    return dir.walkTopDown().filter(File::isFile).sumOf(File::length)
}

private fun clearTempCache(dir: File?) {
    if (dir == null || !dir.exists()) return
    dir.listFiles()?.forEach { child ->
        runCatching { child.deleteRecursively() }
    }
}
