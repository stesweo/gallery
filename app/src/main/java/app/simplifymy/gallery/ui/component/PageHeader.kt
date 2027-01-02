package app.simplifymy.gallery.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.simplifymy.gallery.ui.theme.GalleryTheme

/** Every page starts the same way: a title on the left, its actions on the right. */
@Composable
fun PageHeader(
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    // Back and Menu are real keys, so the arrows skip headers and go straight to the pictures.
    arrows: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = GalleryTheme.colors
    Row(
        modifier = Modifier
            .focusProperties { canFocus = arrows }
            .fillMaxWidth()
            .height(52.dp)
            .padding(start = if (leading == null) 12.dp else 2.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f).padding(start = if (leading == null) 0.dp else 4.dp)) {
            Text(
                title,
                style = if (leading == null) GalleryTheme.type.display else GalleryTheme.type.title,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(subtitle, style = GalleryTheme.type.meta, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        actions()
    }
}

/** A text button for a header, such as Select all. */
@Composable
fun HeaderButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        label,
        style = GalleryTheme.type.label,
        color = if (enabled) GalleryTheme.colors.text else GalleryTheme.colors.textMuted,
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp),
    )
}
