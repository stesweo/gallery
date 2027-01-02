package app.simplifymy.gallery.feature.home

import app.simplifymy.gallery.ui.theme.HighlightCorner
import app.simplifymy.gallery.ui.component.KeypadKeys
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.simplifymy.gallery.R
import app.simplifymy.gallery.core.model.FAVOURITES_BUCKET_ID
import app.simplifymy.gallery.core.model.Medium
import app.simplifymy.gallery.core.model.SCREENSHOTS_BUCKET_ID
import app.simplifymy.gallery.core.model.VIDEOS_BUCKET_ID
import app.simplifymy.gallery.feature.folders.FoldersScreen
import app.simplifymy.gallery.feature.folders.FoldersViewModel
import app.simplifymy.gallery.feature.media.MediaScreen
import app.simplifymy.gallery.feature.media.PickRequest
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
    BackHandler(enabled = tab == FOLDERS && !selecting) { show(PHOTOS) }
    OnKeypadKey { event ->
        when {
            selecting -> false
            event.keyCode == KeyEvent.KEYCODE_1 -> { show(PHOTOS); true }
            event.keyCode == KeyEvent.KEYCODE_3 -> { show(FOLDERS); true }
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
            KeyHints(
                listOf(
                    KeyHint("1", stringResource(R.string.hint_home), tab == PHOTOS) { show(PHOTOS) },
                    KeyHint("3", stringResource(R.string.tab_folders), tab == FOLDERS) { show(FOLDERS) },
                    KeyHint("*", stringResource(R.string.hint_search), false, onOpenSearch),
                    KeyHint("hold #", stringResource(R.string.hint_menu), false) { KeypadKeys.openMenu() },
                ),
            )
        }
    }
}

private class KeyHint(val key: String, val label: String, val current: Boolean, val onClick: () -> Unit)

/** What the number keys do here, in one rounded box. Each entry can also be tapped. */
@Composable
private fun KeyHints(hints: List<KeyHint>) {
    val colors = GalleryTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(HighlightCorner))
            .background(colors.surface)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        hints.forEach { hint ->
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White)) { append(hint.key) }
                    append(": " + hint.label)
                },
                style = GalleryTheme.type.meta,
                color = if (hint.current) Color.White else colors.textMuted,
                maxLines = 1,
                modifier = Modifier.clickable(onClick = hint.onClick).padding(horizontal = 6.dp, vertical = 8.dp),
            )
        }
    }
}
