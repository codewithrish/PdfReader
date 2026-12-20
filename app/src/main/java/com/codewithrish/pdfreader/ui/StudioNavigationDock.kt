package com.codewithrish.pdfreader.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
import com.codewithrish.pdfreader.navigation.TopLevelDestination
import com.codewithrish.pdfreader.ui.theme.StudioPalette
import com.codewithrish.pdfreader.ui.theme.studioPalette

private val DockShape = RoundedCornerShape(percent = 50)
private val DestinationShape = RoundedCornerShape(percent = 50)

@Composable
internal fun StudioNavigationDock(
    destinations: List<TopLevelDestination>,
    selected: TopLevelDestination?,
    compact: Boolean,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = studioPalette()
    val selectedIndex = destinations.indexOf(selected)
    val light = palette.canvas.luminance() >= .42f
    val height by animateDpAsState(if (compact) 48.dp else 58.dp, label = "Dock height")
    val frost = if (light) .95f else .90f
    val finish = Brush.verticalGradient(
        listOf(
            lerp(palette.card, Color.White, if (light) .76f else .095f).copy(alpha = frost),
            palette.card.copy(alpha = frost),
            lerp(palette.card, palette.canvas, .48f).copy(alpha = frost + .06f),
        ),
    )
    val rim = Brush.verticalGradient(
        listOf(palette.ink.copy(alpha = if (light) .18f else .34f), palette.line.copy(alpha = .65f)),
    )
    val position by animateFloatAsState(
        targetValue = selectedIndex.coerceAtLeast(0).toFloat(),
        animationSpec = spring(dampingRatio = .82f, stiffness = 420f),
        label = "Dock indicator position",
    )
    val highlight by animateColorAsState(
        targetValue = selected?.dockAccent(palette) ?: palette.amberInk,
        label = "Dock indicator accent",
    )

    Surface(
        modifier = modifier,
        shape = DockShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, rim),
        shadowElevation = 8.dp,
    ) {
        Box {
            BoxWithConstraints(Modifier.background(finish).padding(5.dp)) {
                val tabWidth = maxWidth / destinations.size
                if (selectedIndex >= 0) {
                    Box(Modifier.matchParentSize()) {
                        Box(
                            Modifier.offset(x = tabWidth * position)
                                .width(tabWidth).fillMaxHeight().clip(DestinationShape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(highlight.copy(alpha = .26f), highlight.copy(alpha = .12f)),
                                    ),
                                )
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                    destinations.forEach { destination ->
                        val active = destination == selected
                        val label = stringResource(destination.iconTextId)
                        val tint by animateColorAsState(
                            if (active) destination.dockAccent(palette) else palette.muted,
                            label = "Dock icon and label",
                        )
                        val scale by animateFloatAsState(
                            if (active) 1.12f else 1f,
                            animationSpec = spring(dampingRatio = .68f, stiffness = 415f),
                            label = "Dock icon scale",
                        )
                        Column(
                            modifier = Modifier.weight(1f).heightIn(min = height)
                                .clip(DestinationShape)
                                .selectable(selected = active, role = Role.Tab, onClick = { onSelect(destination) })
                                .testTag("CwrNavItem")
                                .semantics { contentDescription = label }
                                .padding(horizontal = 3.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                        ) {
                            Icon(
                                if (active) destination.selectedIcon else destination.unselectedIcon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(21.dp).scale(scale),
                            )
                            AnimatedVisibility(
                                visible = !compact,
                                enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
                                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
                            ) {
                                Text(
                                    text = label,
                                    modifier = Modifier.clearAndSetSemantics { },
                                    style = MaterialTheme.typography.labelSmall,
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
    }
}

private fun TopLevelDestination.dockAccent(palette: StudioPalette): Color = when (this) {
    TopLevelDestination.HOME -> palette.amberInk
    TopLevelDestination.GALLERY -> palette.roseInk
    TopLevelDestination.TOOLS -> palette.mintInk
    TopLevelDestination.SETTINGS -> palette.violetInk
}
