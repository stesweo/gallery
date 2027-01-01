package app.simplifymy.gallery.feature.home

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import app.simplifymy.gallery.ui.component.OnKeypadKey
import app.simplifymy.gallery.ui.theme.GalleryTheme

private const val PHOTOS = 0
private const val FOLDERS = 1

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
    val auto by homeModel.albums.collectAsStateWithLifecycle()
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
                    home = true,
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
                    albums = listOfNotNull(
                        auto.screenshots?.copy(name = screenshots),
                        auto.videos?.copy(name = videos),
                    ),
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
