package com.codewithrish.pdfreader.ui.screen.settings.theme_settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.designsystem.component.CwrCardView
import com.codewithrish.pdfreader.core.designsystem.component.CwrHorizontalDivider
import com.codewithrish.pdfreader.core.designsystem.component.CwrPreviews
import com.codewithrish.pdfreader.core.designsystem.component.CwrText
import com.codewithrish.pdfreader.core.model.DarkThemeConfig
import com.codewithrish.pdfreader.ui.screen.settings.SettingsUiEvent
import com.codewithrish.pdfreader.ui.screen.settings.SettingsUiState
import com.codewithrish.pdfreader.ui.screen.settings.firstItemRoundedCornerShape
import com.codewithrish.pdfreader.ui.screen.settings.lastItemRoundedCornerShape
import com.codewithrish.pdfreader.ui.screen.settings.middleItemRoundedCornerShape
import com.codewithrish.pdfreader.ui.theme.materialColor
import com.codewithrish.pdfreader.ui.theme.materialTextStyle
import com.codewithrish.pdfreader.ui.theme.studioPalette
import com.codewithrish.pdfreader.ui.theme.supportsDynamicTheming

@Composable
fun ThemeSettingsContent(
    state: SettingsUiState = SettingsUiState(),
    onEvent: (SettingsUiEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        CwrText(
            text = stringResource(R.string.select_theme),
            style = materialTextStyle().titleMedium,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        ThemeSettingItem(
            title = stringResource(R.string.light),
            isSelected = state.darkThemeConfig == DarkThemeConfig.LIGHT,
            onClick = { onEvent(SettingsUiEvent.UpdateDarkThemeConfig(DarkThemeConfig.LIGHT)) },
            shape = firstItemRoundedCornerShape()
        )
        ThemeSettingItem(
            title = stringResource(R.string.dark),
            isSelected = state.darkThemeConfig == DarkThemeConfig.DARK,
            onClick = { onEvent(SettingsUiEvent.UpdateDarkThemeConfig(DarkThemeConfig.DARK)) }
        )
        ThemeSettingItem(
            title = stringResource(R.string.system_default),
            isSelected = state.darkThemeConfig == DarkThemeConfig.FOLLOW_SYSTEM,
            onClick = { onEvent(SettingsUiEvent.UpdateDarkThemeConfig(DarkThemeConfig.FOLLOW_SYSTEM)) },
            shape = lastItemRoundedCornerShape()
        )
        if (supportsDynamicTheming()) {
            CwrHorizontalDivider(
                color = materialColor().surface,
            )
            CwrText(
                text = stringResource(R.string.use_dynamic_theme),
                style = materialTextStyle().titleMedium,
            )
            CwrText(
                text = stringResource(R.string.matches_your_wallpaper_colors),
                style = materialTextStyle().bodySmall,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            ThemeSettingItem(
                title = stringResource(R.string.yes),
                isSelected = state.useDynamicColor,
                onClick = { onEvent(SettingsUiEvent.UpdateDynamicColorPreference(true)) },
                shape = firstItemRoundedCornerShape()
            )
            ThemeSettingItem(
                title = stringResource(R.string.no),
                isSelected = !state.useDynamicColor,
                onClick = { onEvent(SettingsUiEvent.UpdateDynamicColorPreference(false)) },
                shape = lastItemRoundedCornerShape()
            )
        }
    }
}

@Composable
fun ThemeSettingItem(
    title: String,
    isSelected: Boolean,
    textStyle: TextStyle = materialTextStyle().bodyLarge,
    shape: RoundedCornerShape = middleItemRoundedCornerShape(),
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = studioPalette()
    CwrCardView(
        colors = CardDefaults.cardColors(containerColor = if (isSelected) palette.violet else palette.card),
        borderColor = if (isSelected) palette.indigo else palette.line,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 0.dp, end = 0.dp, bottom = 1.dp),
        shape = shape,
        onClick = onClick
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
        ) {
            CwrText(
                text = title,
                style = textStyle,
                modifier = modifier
                    .wrapContentHeight()
                    .weight(1f)
            )
            RadioButton(
                selected = isSelected,
                onClick = onClick,
                modifier = modifier
            )
        }
    }
}

@CwrPreviews
@Composable
private fun ThemeSettingItemPreview() {
    ThemeSettingItem(title = "Light", isSelected = true)
}
