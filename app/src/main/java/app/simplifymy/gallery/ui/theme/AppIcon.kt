package app.simplifymy.gallery.ui.theme

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import app.simplifymy.gallery.R

enum class AppIcon(@StringRes val labelRes: Int, val background: Color) {
    Carbon(R.string.icon_carbon, Color(0xFF000000)),
    ;

    val enabledByDefault: Boolean get() = this == Carbon
}
