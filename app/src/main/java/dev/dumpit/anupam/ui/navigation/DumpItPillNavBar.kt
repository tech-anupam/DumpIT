package dev.dumpit.anupam.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dumpit.anupam.ui.theme.CrimsonBrandBar
import dev.dumpit.anupam.ui.theme.CrimsonBrandBarActive

private val DumpItBrandMarkVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "DumpItBrandMark",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(6f, 4f)
            lineTo(14.5f, 4f)
            lineTo(19f, 8.5f)
            lineTo(19f, 18f)
            quadTo(19f, 20f, 17f, 20f)
            lineTo(6f, 20f)
            quadTo(4f, 20f, 4f, 18f)
            lineTo(4f, 6f)
            quadTo(4f, 4f, 6f, 4f)
            close()
        }
    }.build()
}

@Composable
fun DumpItPillNavBar(
    selectedDestination: BottomNavDestination,
    useDynamicColors: Boolean,
    onBrandClick: () -> Unit,
    onSelectDestination: (BottomNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val barColor = if (useDynamicColors) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        CrimsonBrandBar
    }
    val activeTileColor = if (useDynamicColors) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    } else {
        CrimsonBrandBarActive
    }
    val contentActiveColor = if (useDynamicColors) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        Color.White
    }
    val contentMutedColor = if (useDynamicColors) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
    } else {
        Color.White.copy(alpha = 0.78f)
    }
    val badgeBgColor = if (useDynamicColors) {
        MaterialTheme.colorScheme.surface
    } else {
        Color.White
    }
    val badgeMarkColor = if (useDynamicColors) {
        MaterialTheme.colorScheme.primary
    } else {
        CrimsonBrandBar
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .shadow(10.dp, RoundedCornerShape(29.dp), ambientColor = Color.Black.copy(alpha = 0.28f)),
        shape = RoundedCornerShape(29.dp),
        color = barColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onBrandClick),
                shape = CircleShape,
                color = badgeBgColor
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = DumpItBrandMarkVector,
                        contentDescription = "DumpIT",
                        tint = badgeMarkColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(badgeBgColor)
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavDestination.entries.forEach { destination ->
                    val selected = destination == selectedDestination && destination.route != null
                    val interactionSource = remember { MutableInteractionSource() }
                    val tileBg by animateColorAsState(
                        targetValue = if (selected) activeTileColor else Color.Transparent,
                        animationSpec = tween(220),
                        label = "nav_tile_bg"
                    )
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) contentActiveColor else contentMutedColor,
                        animationSpec = tween(220),
                        label = "nav_icon_tint"
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (selected) contentActiveColor else Color.Transparent,
                        animationSpec = tween(220),
                        label = "nav_dot_color"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                            .background(tileBg)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab
                            ) {
                                onSelectDestination(destination)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) destination.selectedIcon else destination.icon,
                                contentDescription = destination.label,
                                tint = iconTint,
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                text = destination.label,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = iconTint,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .size(3.5.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                    }
                }
            }
        }
    }
}
