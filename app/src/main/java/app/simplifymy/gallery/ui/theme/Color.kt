package app.simplifymy.gallery.ui.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import app.simplifymy.gallery.R

enum class ThemeMode(@StringRes val labelRes: Int) {
    System(R.string.mode_auto),
    Light(R.string.mode_light),
    Dark(R.string.mode_dark),
    Black(R.string.mode_black),
}

enum class Contrast(@StringRes val labelRes: Int, val shift: Float) {
    Soft(R.string.contrast_soft, -0.12f),
    Normal(R.string.contrast_normal, 0f),
    High(R.string.contrast_high, 0.16f),
}

enum class Accent(val color: Color) {
    Indigo(Color(0xFF6E8BFF)),
    Amber(Color(0xFFE0A458)),
    Jade(Color(0xFF5FBF8F)),
    Rose(Color(0xFFD96A8B)),
    Violet(Color(0xFFA98BFF)),
}

val ViewerBackground = Color.Black

@Immutable
data class GalleryColors(
    val background: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val hairline: Color,
    val text: Color,
    val textMuted: Color,
    val textFaint: Color,
    val accent: Color,
    val onAccent: Color,
    val danger: Color,
)

private val Mono = GalleryColors(
    background = Color(0xFF000000),
    surface = Color(0xFF141416),
    surfaceAlt = Color(0xFF2C2C2E),
    hairline = Color(0xFF2C2C2E),
    text = Color(0xFFE5E5EA),
    textMuted = Color(0xFF8E8E93),
    textFaint = Color(0xFF7C7C80),
    accent = Color(0xFFFFFFFF),
    onAccent = Color(0xFF000000),
    danger = Color(0xFFE5E5EA),
)

/** The app has one look. Theme, accent and contrast choices are ignored on purpose. */
@Suppress("UNUSED_PARAMETER")
fun galleryColors(dark: Boolean, black: Boolean, accent: Color, contrast: Contrast): GalleryColors = Mono

private const val CAPTION_SHADE_FLOOR = 0.78f

fun captionShade(scrim: Float): Brush {
    val bottom = CAPTION_SHADE_FLOOR + (1f - CAPTION_SHADE_FLOOR) * scrim
    return Brush.verticalGradient(listOf(Color.Black.copy(alpha = bottom * scrim), Color.Black.copy(alpha = bottom)))
}
