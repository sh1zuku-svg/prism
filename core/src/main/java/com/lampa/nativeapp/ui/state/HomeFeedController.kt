package com.lampa.nativeapp.ui.state

import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class HomeFeedState(
    val rows: List<ContentRow> = emptyList(),
    val heroItems: List<MediaItem> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)

class HomeFeedController(private val container: AppContainer) {
    private val _state = MutableStateFlow(HomeFeedState())
    val state: StateFlow<HomeFeedState> = _state.asStateFlow()

    suspend fun load(refresh: Boolean = false) {
        _state.update {
            it.copy(
                isLoading = if (refresh) it.isLoading else true,
                isRefreshing = refresh,
                errorMessage = null
            )
        }
        runCatching {
            container.repository.loadHomeScreenRows()
        }.onSuccess { loaded ->
            val hero = loaded.firstOrNull()?.items
                ?.filter { !it.backdropPath.isNullOrBlank() }
                ?.take(6)
                .orEmpty()
            _state.update {
                it.copy(
                    rows = loaded,
                    heroItems = hero,
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = if (loaded.isEmpty()) "Не удалось загрузить каталог" else null
                )
            }
        }.onFailure { e ->
            _state.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = e.localizedMessage ?: "Ошибка сети"
                )
            }
        }
    }
}
