package com.codewithrish.pdfreader.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codewithrish.pdfreader.multiplatform.MobileDesignTokens
import com.codewithrish.pdfreader.navigation.TopLevelDestination
import com.codewithrish.pdfreader.ui.theme.rememberStudioHaptics
import com.codewithrish.pdfreader.ui.theme.studioPalette

@Composable
internal fun StudioNavigationDock(
    destinations: List<TopLevelDestination>,
    selected: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = studioPalette()
    val haptics = rememberStudioHaptics()
    val tokens = MobileDesignTokens
    val selectedIndex = destinations.indexOf(selected)
    val position by animateFloatAsState(
        targetValue = selectedIndex.coerceAtLeast(0).toFloat(),
        animationSpec = spring(dampingRatio = .82f, stiffness = 420f),
        label = "Dock indicator position",
    )
    val shape = RoundedCornerShape(tokens.cardRadius.dp)
    val itemShape = RoundedCornerShape(tokens.buttonRadius.dp)
    val dark = palette.canvas.luminance() < .42f

    Surface(
        modifier = modifier,
        shape = shape,
        color = if (dark) Color(tokens.cardRaised).copy(alpha = .94f) else palette.card.copy(alpha = .94f),
        border = BorderStroke(1.dp, palette.line),
        shadowElevation = 6.dp,
    ) {
        BoxWithConstraints(Modifier.padding(tokens.dockPadding.dp)) {
            val tabWidth = maxWidth / destinations.size
            if (selectedIndex >= 0) {
                Box(Modifier.matchParentSize()) {
                    Box(
                        Modifier.offset(x = tabWidth * position)
                            .width(tabWidth).fillMaxHeight().clip(itemShape)
                            .background(Color(tokens.secondary).copy(alpha = if (dark) .30f else .16f)),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                destinations.forEach { destination ->
                    val active = destination == selected
                    val label = stringResource(destination.iconTextId)
                    val tint = if (active) palette.ink else palette.muted
                    Column(
                        modifier = Modifier.weight(1f).heightIn(min = tokens.tabMinimumHeight.dp)
                            .clip(itemShape)
                            .selectable(selected = active, role = Role.Tab, onClick = {
                                haptics.select()
                                onSelect(destination)
                            })
                            .testTag("CwrNavItem")
                            .semantics { contentDescription = label }
                            .padding(horizontal = 2.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    ) {
                        Icon(
                            if (active) destination.selectedIcon else destination.unselectedIcon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(tokens.tabIconSize.dp),
                        )
                        Text(
                            text = label,
                            modifier = Modifier.clearAndSetSemantics { },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = tokens.tabLabelSize.sp),
                            color = tint,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
