package app.simplifymy.gallery.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.simplifymy.gallery.core.data.MediaRepository
import app.simplifymy.gallery.core.model.Folder
import app.simplifymy.gallery.core.model.MediaFilter
import app.simplifymy.gallery.core.model.Medium
import app.simplifymy.gallery.core.model.SCREENSHOTS_BUCKET_ID
import app.simplifymy.gallery.core.model.VIDEOS_BUCKET_ID
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Screenshots and Videos, gathered from every folder. An album with nothing in it is left out. */
data class AutoAlbums(val screenshots: Folder? = null, val videos: Folder? = null)

@HiltViewModel
class HomeViewModel @Inject constructor(repository: MediaRepository) : ViewModel() {
    val albums: StateFlow<AutoAlbums> = combine(
        repository.mediaIn(SCREENSHOTS_BUCKET_ID, MediaFilter.All),
        repository.mediaIn(VIDEOS_BUCKET_ID, MediaFilter.All),
    ) { screenshots, videos ->
        AutoAlbums(screenshots.asAlbum(SCREENSHOTS_BUCKET_ID), videos.asAlbum(VIDEOS_BUCKET_ID))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AutoAlbums())
}

private fun List<Medium>.asAlbum(bucketId: Long): Folder? {
    val newest = maxByOrNull { it.dateTaken } ?: return null
    return Folder(
        bucketId = bucketId,
        name = "",
        itemCount = size,
        size = sumOf { it.size },
        dateTaken = newest.dateTaken,
        dateModified = 0,
        coverId = newest.id,
        coverType = newest.type.ordinal,
    )
}
