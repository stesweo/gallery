package app.simplifymy.gallery.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import app.simplifymy.gallery.R
import app.simplifymy.gallery.ui.theme.ControlRadius
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.simplifymy.gallery.core.model.BarAction
import app.simplifymy.gallery.core.model.BarLayout
import app.simplifymy.gallery.ui.theme.GalleryTheme

val BarAction.icon: ImageVector
    get() = when (this) {
        BarAction.Share -> GalleryIcons.Share
        BarAction.Favorite -> GalleryIcons.Heart
        BarAction.Edit -> GalleryIcons.Edit
        BarAction.SetAs -> GalleryIcons.SetAs
        BarAction.Wallpaper -> GalleryIcons.Wallpaper
        BarAction.Copy -> GalleryIcons.Duplicate
        BarAction.Move -> GalleryIcons.Move
        BarAction.Rename -> GalleryIcons.Rename
        BarAction.CopyPath -> GalleryIcons.Link
        BarAction.Metadata -> GalleryIcons.Tag
        BarAction.Private -> GalleryIcons.Lock
        BarAction.Delete -> GalleryIcons.Trash
    }

@Composable
fun ActionBar(
    layout: BarLayout,
    onAction: (BarAction) -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = GalleryTheme.colors.text,
    favorite: Boolean = false,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val fitted = layout.fitting((maxWidth / 60.dp).toInt())
        var menu by remember { mutableStateOf(false) }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            fitted.bar.forEach { action ->
                BarButton(
                    icon = if (action == BarAction.Favorite && favorite) GalleryIcons.HeartFilled else action.icon,
                    label = stringResource(action.labelRes),
                    tint = tint,
                    modifier = Modifier.weight(1f),
                ) { onAction(action) }
            }
            if (fitted.menu.isNotEmpty()) {
                Box(Modifier.weight(1f)) {
                    OnKeypadKey { event -> event.asksForMenu().also { if (it) menu = true } }
                    BarButton(GalleryIcons.More, stringResource(R.string.bar_more), tint, Modifier.fillMaxWidth()) { menu = true }
                    DropdownMenu(
                        expanded = menu,
                        onDismissRequest = { menu = false },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = GalleryTheme.colors.surface,
                        border = BorderStroke(1.dp, GalleryTheme.colors.hairline),
                    ) {
                        fitted.menu.forEach { action ->
                            MenuEntry(stringResource(action.labelRes), icon = action.icon) { menu = false; onAction(action) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(ControlRadius)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.iconSize(20.dp))
        Text(label, style = GalleryTheme.type.meta, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
