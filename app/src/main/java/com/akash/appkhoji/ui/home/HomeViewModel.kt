package com.akash.appkhoji.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.akash.appkhoji.data.repository.AppRepository
import com.akash.appkhoji.domain.search.AppSearchEngine
import com.akash.appkhoji.domain.search.AppSearchItem
import com.akash.appkhoji.domain.search.SearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    val totalApps: Int = 0,
    val duplicateLabels: Set<String> = emptySet(),
    val results: List<SearchResult> = emptyList(),
)

class HomeViewModel(
    private val appRepository: AppRepository,
) : ViewModel() {

    // Synchronous Compose state prevents cursor jumping / reversed typing on IME input.
    var query by mutableStateOf("")
        private set

    val uiState: StateFlow<HomeUiState> = combine(
        snapshotFlow { query },
        appRepository.searchItems,
    ) { q, apps ->
        val dupes = apps
            .groupBy { it.label.trim().lowercase() }
            .filter { it.value.size > 1 }
            .keys
        val results = AppSearchEngine.search(q, apps)
        HomeUiState(
            isLoading = false,
            totalApps = apps.size,
            duplicateLabels = dupes,
            results = results,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeUiState(),
        )

    fun onQueryChange(newQuery: String) {
        query = newQuery
    }

    fun clearQuery() {
        query = ""
    }

    fun syncApps() {
        viewModelScope.launch {
            appRepository.syncInstalledApps()
        }
    }

    fun launchApp(item: AppSearchItem, onFailed: () -> Unit) {
        viewModelScope.launch {
            val ok = appRepository.launchApp(item)
            if (!ok) onFailed()
        }
    }

    fun saveAliases(item: AppSearchItem, aliases: List<String>, onDone: () -> Unit) {
        viewModelScope.launch {
            appRepository.saveAliases(item, aliases)
            onDone()
        }
    }

    class Factory(private val appRepository: AppRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(appRepository) as T
        }
    }
}
