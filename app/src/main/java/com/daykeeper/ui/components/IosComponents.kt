package com.daykeeper.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daykeeper.ui.theme.KuttappiRadius
import com.daykeeper.ui.theme.KuttappiSpacing
import com.daykeeper.ui.theme.KuttappiType

/**
 * Specular glass highlight border matching light/dark surfaces.
 */
@Composable
fun glassBorder(
    isAccent: Boolean = false,
    width: Dp = 0.9.dp
): BorderStroke {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val top = when {
        isAccent -> Color.White.copy(alpha = if (isDark) 0.42f else 0.65f)
        isDark -> Color.White.copy(alpha = 0.24f)
        else -> Color.White.copy(alpha = 0.85f)
    }
    val bottom = when {
        isAccent -> Color.White.copy(alpha = 0.14f)
        isDark -> Color.White.copy(alpha = 0.08f)
        else -> Color.Black.copy(alpha = 0.08f)
    }
    return BorderStroke(width, Brush.verticalGradient(listOf(top, bottom)))
}

/**
 * Top-lit translucent glass sheen gradient over [baseColor], preserving [baseColor]'s alpha.
 */
@Composable
fun glassGradient(baseColor: Color, isAccent: Boolean = false): Brush {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val topOverlay = if (isAccent) 0.22f else if (isDark) 0.14f else 0.38f
    val bottomOverlay = if (isAccent) 0.0f else if (isDark) 0.0f else 0.02f
    val baseAlpha = baseColor.alpha
    val topAlpha = (baseAlpha * if (isAccent) 0.94f else if (isDark) 0.80f else 0.86f).coerceIn(0f, 1f)
    val bottomAlpha = (baseAlpha * if (isAccent) 0.88f else if (isDark) 0.62f else 0.70f).coerceIn(0f, 1f)
    val topColor = Color(
        red = (baseColor.red + (1f - baseColor.red) * topOverlay).coerceIn(0f, 1f),
        green = (baseColor.green + (1f - baseColor.green) * topOverlay).coerceIn(0f, 1f),
        blue = (baseColor.blue + (1f - baseColor.blue) * topOverlay).coerceIn(0f, 1f),
        alpha = topAlpha
    )
    val bottomColor = Color(
        red = (baseColor.red * (1f - bottomOverlay)).coerceIn(0f, 1f),
        green = (baseColor.green * (1f - bottomOverlay)).coerceIn(0f, 1f),
        blue = (baseColor.blue * (1f - bottomOverlay)).coerceIn(0f, 1f),
        alpha = bottomAlpha
    )
    return Brush.verticalGradient(listOf(topColor, bottomColor))
}

/**
 * Lightweight iOS-inspired frosted glass button with vertical sheen, bright specular border,
 * and soft ambient shadow.
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(16.dp),
    containerColor: Color = MaterialTheme.colorScheme.primary,
    isAccent: Boolean = true,
    elevation: Dp = 3.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val effectiveAlpha = if (enabled) 1f else 0.5f
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.shadow(
            elevation = if (enabled) elevation else 0.dp,
            shape = shape,
            ambientColor = if (isAccent) containerColor.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f),
            spotColor = if (isAccent) containerColor.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.09f)
        ),
        shape = shape,
        color = Color.Transparent,
        border = glassBorder(isAccent = isAccent)
    ) {
        Box(
            modifier = Modifier
                .background(glassGradient(containerColor.copy(alpha = effectiveAlpha), isAccent = isAccent))
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

/**
 * Circular frosted glass icon button for toolbars and secondary controls.
 */
@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    isAccent: Boolean = false,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = 2.dp,
                shape = CircleShape,
                ambientColor = if (isAccent) containerColor.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.06f),
                spotColor = if (isAccent) containerColor.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.08f)
            ),
        shape = CircleShape,
        color = Color.Transparent,
        border = glassBorder(isAccent = isAccent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(glassGradient(containerColor, isAccent = isAccent)),
            contentAlignment = Alignment.Center
        ) {
            IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
                content()
            }
        }
    }
}

/**
 * Elevated iOS inset grouped card with subtle ambient shadow on light/dark grouped canvas.
 */
@Composable
fun IosCard(
    modifier: Modifier = Modifier,
    radius: Dp = 20.dp,
    contentPadding: Dp = KuttappiSpacing.lg,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 2.dp,
                shape = RoundedCornerShape(radius),
                ambientColor = Color.Black.copy(alpha = 0.06f),
                spotColor = Color.Black.copy(alpha = 0.06f)
            ),
        shape = RoundedCornerShape(radius),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Uppercase iOS section header sitting cleanly above an inset grouped card.
 */
@Composable
fun IosSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = KuttappiType.sectionHeading.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        ),
        modifier = modifier.padding(
            start = KuttappiSpacing.sm,
            top = KuttappiSpacing.sm,
            bottom = 6.dp
        )
    )
}

/**
 * Crisp 0.5dp iOS hairline separator.
 */
@Composable
fun IosHairlineDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

/**
 * Authentic iOS-style two-option segmented control with a smooth sliding glass thumb.
 */
@Composable
fun IosSegmentedToggle(
    firstLabel: String,
    secondLabel: String,
    isSecondSelected: Boolean,
    onSelectFirst: () -> Unit,
    onSelectSecond: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(KuttappiRadius.control))
            .background(trackColor)
            .border(glassBorder(isAccent = false, width = 0.6.dp), RoundedCornerShape(KuttappiRadius.control))
            .padding(3.dp)
    ) {
        val segmentWidth = maxWidth / 2f
        val thumbOffset by animateDpAsState(
            targetValue = if (isSecondSelected) segmentWidth else 0.dp,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
            label = "segmentThumbOffset"
        )

        // Sliding frosted glass thumb
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = 3.dp,
                    shape = RoundedCornerShape(9.dp),
                    ambientColor = Color.Black.copy(alpha = 0.10f),
                    spotColor = Color.Black.copy(alpha = 0.12f)
                )
                .clip(RoundedCornerShape(9.dp))
                .background(glassGradient(MaterialTheme.colorScheme.surface, isAccent = false))
                .border(glassBorder(isAccent = false, width = 0.7.dp), RoundedCornerShape(9.dp))
        )

        Row(modifier = Modifier.fillMaxSize()) {
            SegmentItem(
                label = firstLabel,
                selected = !isSecondSelected,
                onClick = onSelectFirst,
                modifier = Modifier.weight(1f)
            )
            SegmentItem(
                label = secondLabel,
                selected = isSecondSelected,
                onClick = onSelectSecond,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SegmentItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "segmentFg"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = KuttappiType.buttonLabel.copy(
                color = fg,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        )
    }
}
