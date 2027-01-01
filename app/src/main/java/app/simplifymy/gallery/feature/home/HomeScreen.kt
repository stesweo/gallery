package app.simplifymy.gallery.feature.home

import android.net.Uri
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.simplifymy.gallery.R
import app.simplifymy.gallery.core.model.FAVOURITES_BUCKET_ID
import app.simplifymy.gallery.core.model.Medium
import app.simplifymy.gallery.core.model.RECENT_BUCKET_ID
import app.simplifymy.gallery.core.model.SCREENSHOTS_BUCKET_ID
import app.simplifymy.gallery.core.model.VIDEOS_BUCKET_ID
import app.simplifymy.gallery.feature.folders.FoldersScreen
import app.simplifymy.gallery.feature.folders.FoldersViewModel
import app.simplifymy.gallery.feature.media.MediaScreen
import app.simplifymy.gallery.feature.media.PickRequest
import app.simplifymy.gallery.ui.component.GalleryIcons
import app.simplifymy.gallery.ui.component.MediaThumbnail
import app.simplifymy.gallery.ui.component.OnKeypadKey
import app.simplifymy.gallery.ui.theme.GalleryTheme

private const val PHOTOS = 0
private const val FOLDERS = 1

private data class StripFolder(val bucketId: Long, val name: String, val cover: Uri?)

@Composable
fun HomeScreen(
    onOpenFolder: (bucketId: Long, name: String) -> Unit,
    onNewFolder: (name: String, path: String) -> Unit,
    onOpenMedium: (Medium) -> Unit,
    onEdit: (Medium) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenIgnored: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenPrivate: () -> Unit,
    pick: PickRequest?,
    onPick: (List<Medium>) -> Unit,
    viewedId: Long?,
    onViewedShown: () -> Unit,
    foldersModel: FoldersViewModel = hiltViewModel(),
    homeModel: HomeViewModel = hiltViewModel(),
) {
    var tab by rememberSaveable { mutableIntStateOf(PHOTOS) }
    var selecting by remember { mutableStateOf(false) }
    val folders by foldersModel.state.collectAsStateWithLifecycle()
    val covers by homeModel.covers.collectAsStateWithLifecycle()
    val screenshots = stringResource(R.string.folder_screenshots)
    val videos = stringResource(R.string.folder_videos)
    val favourites = stringResource(R.string.folder_favourites)

    val show: (Int) -> Unit = { selecting = false; tab = it }
    val tabFocus = remember { List(2) { FocusRequester() } }
    BackHandler(enabled = tab == FOLDERS && !selecting) { show(PHOTOS) }
    OnKeypadKey { event ->
        when {
            selecting -> false
            event.keyCode == KeyEvent.KEYCODE_1 -> { show(PHOTOS); tabFocus[PHOTOS].requestFocus(); true }
            event.keyCode == KeyEvent.KEYCODE_3 -> { show(FOLDERS); tabFocus[FOLDERS].requestFocus(); true }
            event.keyCode == KeyEvent.KEYCODE_STAR -> { onOpenSearch(); true }
            else -> false
        }
    }

    Column(Modifier.fillMaxSize().background(GalleryTheme.colors.background)) {
        Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars)) {
            if (tab == PHOTOS) {
                val strip = listOf(
                    StripFolder(SCREENSHOTS_BUCKET_ID, screenshots, covers.screenshots),
                    StripFolder(VIDEOS_BUCKET_ID, videos, covers.videos),
                ) + folders.folders
                    // The automatic Screenshots folder already covers the phone's own one.
                    .filter { it.bucketId != RECENT_BUCKET_ID && !it.name.equals("Screenshots", ignoreCase = true) }
                    .map { StripFolder(it.bucketId, it.name, it.coverUri) }
                MediaScreen(
                    onBack = {},
                    onOpenMedium = onOpenMedium,
                    onEdit = onEdit,
                    onOpenSearch = onOpenSearch,
                    onOpenSettings = onOpenSettings,
                    onFolderRenamed = {},
                    pick = pick,
                    onPick = onPick,
                    viewedId = viewedId,
                    onViewedShown = onViewedShown,
                    home = { FolderStrip(strip) { onOpenFolder(it.bucketId, it.name) } },
                    onSelecting = { selecting = it },
                )
            } else {
                FoldersScreen(
                    onOpenFolder = { onOpenFolder(it.bucketId, it.name) },
                    onNewFolder = onNewFolder,
                    onOpenSearch = onOpenSearch,
                    onOpenSettings = onOpenSettings,
                    onOpenIgnored = onOpenIgnored,
                    onOpenTrash = onOpenTrash,
                    onOpenPrivate = onOpenPrivate,
                    tab = true,
                    onOpenFavourites = { onOpenFolder(FAVOURITES_BUCKET_ID, favourites) },
                    onSelecting = { selecting = it },
                    viewModel = foldersModel,
                )
            }
        }
        if (!selecting) {
            Row(Modifier.fillMaxWidth().background(GalleryTheme.colors.surface).navigationBarsPadding()) {
                Tab(GalleryIcons.TabPhotos, stringResource(R.string.tab_photos), tab == PHOTOS, Modifier.weight(1f).focusRequester(tabFocus[PHOTOS])) { show(PHOTOS) }
                Tab(GalleryIcons.TabFolders, stringResource(R.string.tab_folders), tab == FOLDERS, Modifier.weight(1f).focusRequester(tabFocus[FOLDERS])) { show(FOLDERS) }
            }
        }
    }
}

@Composable
private fun FolderStrip(folders: List<StripFolder>, onOpen: (StripFolder) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        items(folders, key = { it.bucketId }) { folder ->
            Column(Modifier.width(64.dp).clickable { onOpen(folder) }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MediaThumbnail(model = folder.cover, modifier = Modifier.width(64.dp))
                Text(
                    folder.name,
                    style = GalleryTheme.type.meta,
                    color = GalleryTheme.colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun Tab(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = GalleryTheme.colors
    val tint = if (selected) Color.White else colors.textMuted
    Column(
        modifier = modifier.clickable(onClick = onClick).padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            Modifier
                .background(if (selected) colors.surfaceAlt else Color.Transparent, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 3.dp),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.width(18.dp))
        }
        Text(label, style = GalleryTheme.type.label, color = tint)
    }
}
