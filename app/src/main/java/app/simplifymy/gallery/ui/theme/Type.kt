package app.simplifymy.gallery.ui.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.simplifymy.gallery.R

@OptIn(ExperimentalTextApi::class)
private fun variable(resId: Int, weight: Int) = Font(
    resId = resId,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

private fun family(resId: Int) =
    FontFamily(variable(resId, 400), variable(resId, 500), variable(resId, 600), variable(resId, 700))

enum class GalleryFont(val label: String, @StringRes val labelRes: Int? = null) {
    SpaceGrotesk("Space Grotesk"),
    Outfit("Outfit"),
    PlexSans("IBM Plex Sans"),
    System("System", R.string.follow_system),
    ;

    val family: FontFamily by lazy {
        when (this) {
            SpaceGrotesk -> family(R.font.space_grotesk)
            Outfit -> family(R.font.outfit)
            PlexSans -> family(R.font.ibm_plex_sans)
            System -> FontFamily.SansSerif
        }
    }
}

enum class TextScale(val label: String, val factor: Float, val iconFactor: Float) {
    Small("S", 0.9f, 1f),
    Default("M", 1f, 1f),
    Large("L", 1.12f, 1.2f),
    Huge("XL", 1.26f, 1.4f),
    Giant("XXL", 1.42f, 1.6f),
}

private val SfPro = FontFamily(
    Font(R.font.sf_medium, FontWeight.Normal),
    Font(R.font.sf_medium, FontWeight.Medium),
    Font(R.font.sf_bold, FontWeight.SemiBold),
    Font(R.font.sf_bold, FontWeight.Bold),
)

@Immutable
data class GalleryType(
    val display: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val label: TextStyle,
    val meta: TextStyle,
    val section: TextStyle,
)

@Suppress("UNUSED_PARAMETER")
fun galleryType(font: GalleryFont, scale: TextScale): GalleryType = GalleryType(
    display = TextStyle(fontFamily = SfPro, fontSize = 19.sp, fontWeight = FontWeight.Bold),
    title = TextStyle(fontFamily = SfPro, fontSize = 16.sp, fontWeight = FontWeight.Bold),
    body = TextStyle(fontFamily = SfPro, fontSize = 14.sp, fontWeight = FontWeight.Medium),
    label = TextStyle(fontFamily = SfPro, fontSize = 13.sp, fontWeight = FontWeight.Medium),
    meta = TextStyle(fontFamily = SfPro, fontSize = 11.sp, fontWeight = FontWeight.Medium),
    section = TextStyle(fontFamily = SfPro, fontSize = 12.sp, fontWeight = FontWeight.Bold),
)
