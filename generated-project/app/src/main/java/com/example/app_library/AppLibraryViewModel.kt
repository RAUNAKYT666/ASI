package com.example.app_library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.compatibility.CompatibilityStatus
import com.example.data.AnalyzedAppRecord
import com.example.data.AnalyzedAppRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AppLibraryUiState(
    val records: List<AnalyzedAppRecord> = emptyList(),
    val searchQuery: String = "",
    val selectedFilter: CompatibilityStatus? = null
)

class AppLibraryViewModel(
    private val repository: AnalyzedAppRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow<CompatibilityStatus?>(null)

    val uiState: StateFlow<AppLibraryUiState> = combine(
        repository.allRecords,
        searchQuery,
        selectedFilter
    ) { records, query, filter ->
        val filtered = records.filter { item ->
            val matchesQuery = query.isBlank() ||
                item.displayName.contains(query, ignoreCase = true) ||
                (item.bundleIdentifier?.contains(query, ignoreCase = true) == true) ||
                item.fileName.contains(query, ignoreCase = true)

            val matchesFilter = filter == null ||
                item.compatibilityStatus == filter

            matchesQuery && matchesFilter
        }

        AppLibraryUiState(
            records = filtered,
            searchQuery = query,
            selectedFilter = filter
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppLibraryUiState()
    )

    // Return the database Flow directly.
    // This allows the navigation screen to detect its first real database result.
    fun observeRecord(id: Long): Flow<AnalyzedAppRecord?> {
        return repository.observeRecord(id)
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onFilterSelected(status: CompatibilityStatus?) {
        selectedFilter.value =
            if (selectedFilter.value == status) null else status
    }

    fun deleteRecord(id: Long) {
        viewModelScope.launch {
            repository.deleteRecord(id)
        }
    }

    class Factory(
        private val repository: AnalyzedAppRepository
    ) : ViewModelProvider.Factory {

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AppLibraryViewModel(repository) as T
        }
    }
}
