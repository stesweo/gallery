package app.simplifymy.gallery.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun ThemeMode.isDark(): Boolean = isDark(isSystemInDarkTheme())

fun ThemeMode.isDark(systemDark: Boolean): Boolean = when (this) {
    ThemeMode.System -> systemDark
    ThemeMode.Light -> false
    ThemeMode.Dark, ThemeMode.Black -> true
}

private val LocalColors = staticCompositionLocalOf<GalleryColors> { error("No GalleryTheme") }
private val LocalType = staticCompositionLocalOf { galleryType(GalleryFont.SpaceGrotesk, TextScale.Default) }
private val LocalCorners = staticCompositionLocalOf { CornerStyle.Default }
private val LocalIconScale = staticCompositionLocalOf { TextScale.Default.iconFactor }
private val LocalDensityStyle = staticCompositionLocalOf { RowDensity.Comfortable }
private val LocalTouchFeedback = staticCompositionLocalOf { true }

object GalleryTheme {
    val colors: GalleryColors
        @Composable @ReadOnlyComposable get() = LocalColors.current
    val type: GalleryType
        @Composable @ReadOnlyComposable get() = LocalType.current
    val corners: CornerStyle
        @Composable @ReadOnlyComposable get() = LocalCorners.current
    val iconScale: Float
        @Composable @ReadOnlyComposable get() = LocalIconScale.current
    val hitTarget: Dp
        @Composable @ReadOnlyComposable get() = Spacing.hitTarget * LocalIconScale.current
    val touchFeedback: Boolean
        @Composable @ReadOnlyComposable get() = LocalTouchFeedback.current
    val density: RowDensity
        @Composable @ReadOnlyComposable get() = LocalDensityStyle.current
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryTheme(content: @Composable () -> Unit) {
    val colors = galleryColors(true, true, Color.White, Contrast.Normal)
    val type = remember { galleryType(GalleryFont.System, TextScale.Default) }

    CompositionLocalProvider(
        LocalColors provides colors,
        LocalType provides type,
        LocalCorners provides CornerStyle.Sharp,
        LocalIconScale provides TextScale.Default.iconFactor,
        LocalTouchFeedback provides true,
        LocalDensityStyle provides RowDensity.Comfortable,
        LocalRippleConfiguration provides RippleConfiguration(Color.White, PressGlow),
    ) {
        MaterialTheme(colorScheme = colors.toMaterial(true), typography = type.toMaterial()) {
            CompositionLocalProvider(LocalIndication provides KeypadIndication, content = content)
        }
    }
}

/** A white outline on whatever the keypad has selected, and a soft grey while pressed. */
private object KeypadIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = KeypadIndicationNode(interactionSource)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = -1
}

private class KeypadIndicationNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private var focused = false
    private var pressed = false

    override fun onAttach() {
        coroutineScope.launch {
            var focus = 0
            var press = 0
            source.interactions.collect { interaction ->
                when (interaction) {
                    is FocusInteraction.Focus -> focus++
                    is FocusInteraction.Unfocus -> focus--
                    is PressInteraction.Press -> press++
                    is PressInteraction.Release, is PressInteraction.Cancel -> press--
                }
                focused = focus > 0
                pressed = press > 0
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (pressed) drawRect(Color.White.copy(alpha = 0.12f))
        if (focused) {
            val line = 2.dp.toPx()
            drawRect(
                color = Color.White,
                topLeft = Offset(line / 2, line / 2),
                size = Size(size.width - line, size.height - line),
                style = Stroke(line),
            )
            val inner = 1.dp.toPx()
            drawRect(
                color = Color.Black,
                topLeft = Offset(line + inner / 2, line + inner / 2),
                size = Size(size.width - 2 * line - inner, size.height - 2 * line - inner),
                style = Stroke(inner),
            )
        }
    }
}

private val PressGlow = RippleAlpha(
    pressedAlpha = 0.16f,
    focusedAlpha = 0.28f,
    draggedAlpha = 0.12f,
    hoveredAlpha = 0.08f,
)

private fun GalleryColors.toMaterial(dark: Boolean) = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = accent,
    onPrimary = onAccent,
    background = background,
    onBackground = text,
    surface = surface,
    onSurface = text,
    surfaceVariant = surfaceAlt,
    onSurfaceVariant = textMuted,
    outline = hairline,
    outlineVariant = hairline,
)

private fun GalleryType.toMaterial() = Typography(
    titleLarge = title,
    titleMedium = title,
    bodyMedium = body,
    bodySmall = meta,
    labelMedium = label,
    labelSmall = section,
)
