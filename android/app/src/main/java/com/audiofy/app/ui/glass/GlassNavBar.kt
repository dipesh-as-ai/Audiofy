package com.audiofy.app.ui.glass

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.audiofy.app.ui.theme.Aqua

data class NavItem(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

/**
 * Floating glass tab bar. The selected tab sits in a raised glass bubble that slides between tabs
 * (layout-phase offset only, so it never recomposes the bar; LITE effects snap instead).
 */
@Composable
fun GlassNavBar(
    items: List<NavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = Aqua
    val effects = LocalEffects.current
    val barShape = RoundedCornerShape(32.dp)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .height(66.dp)
            .glass(barShape, water = 0.2f, seed = 17)
            .padding(4.dp)
    ) {
        val itemWidth = maxWidth / items.size
        val bubbleX by animateDpAsState(
            targetValue = itemWidth * selectedIndex,
            animationSpec = if (effects.motion) spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow) else snap(),
            label = "navBubble"
        )
        // Raised glass bubble behind the selected tab
        val bubbleShape = RoundedCornerShape(30.dp)
        Box(
            Modifier
                .offset { IntOffset(bubbleX.roundToPx(), 0) }
                .width(itemWidth)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = if (palette.isLight) 0.34f else 0.10f), bubbleShape)
                .glass(bubbleShape, water = 0.34f, seed = 23, motion = 1.4f)
        )
        Row(Modifier.fillMaxSize()) {
            items.forEachIndexed { i, item ->
                val selected = i == selectedIndex
                val press = remember { MutableInteractionSource() }
                val pressed by press.collectIsPressedAsState()
                // Micro-animations: the icon pops when its tab is chosen and dips while pressed
                val pop by animateFloatAsState(
                    targetValue = when { pressed -> 0.86f; selected -> 1.12f; else -> 1f },
                    animationSpec = if (effects.motion) spring(dampingRatio = 0.42f, stiffness = 520f) else snap(),
                    label = "navIcon"
                )
                Column(
                    modifier = Modifier
                        .width(itemWidth)
                        .fillMaxHeight()
                        .clip(bubbleShape)
                        .clickable(
                            interactionSource = press,
                            indication = null,
                            role = Role.Tab
                        ) { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) {
                    Icon(
                        if (selected) item.selectedIcon else item.icon,
                        contentDescription = null,
                        tint = if (selected) palette.accentGlow else palette.textPrimary,
                        modifier = Modifier.size(24.dp).graphicsLayer { scaleX = pop; scaleY = pop }
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = palette.textPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
