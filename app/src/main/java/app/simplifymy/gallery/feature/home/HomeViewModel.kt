package app.simplifymy.gallery.feature.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.simplifymy.gallery.core.data.MediaRepository
import app.simplifymy.gallery.core.model.MediaFilter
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

data class AutoCovers(val screenshots: Uri? = null, val videos: Uri? = null)

@HiltViewModel
class HomeViewModel @Inject constructor(repository: MediaRepository) : ViewModel() {
    val covers: StateFlow<AutoCovers> = combine(
        repository.mediaIn(SCREENSHOTS_BUCKET_ID, MediaFilter.All),
        repository.mediaIn(VIDEOS_BUCKET_ID, MediaFilter.All),
    ) { screenshots, videos ->
        AutoCovers(screenshots.maxByOrNull { it.dateTaken }?.uri, videos.maxByOrNull { it.dateTaken }?.uri)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AutoCovers())
}
