package com.example.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.bridge.NativeRuntimeBridge
import com.example.bridge.NativeRuntimeState
import com.example.data.AnalyzedAppRecord
import com.example.data.AnalyzedAppRepository
import com.example.data.DeviceTelemetry
import com.example.data.DeviceTelemetryProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class DashboardUiState(
    val projectName: String = "ASI Manager",
    val projectSubtitle: String = "Android Subsystem for iOS",
    val versionName: String = "0.1.0",
    val milestoneStatus: String = "Milestone 1 • Local IPA Inspector",
    val telemetry: DeviceTelemetry,
    val runtimeState: NativeRuntimeState,
    val latestRecord: AnalyzedAppRecord? = null,
    val totalLibraryCount: Int = 0
)

class DashboardViewModel(
    private val telemetryProvider: DeviceTelemetryProvider,
    repository: AnalyzedAppRepository
) : ViewModel() {

    private val refreshTick = MutableStateFlow(0)

    val uiState: StateFlow<DashboardUiState> = combine(
        repository.allRecords,
        refreshTick
    ) { records, _ ->
        DashboardUiState(
            telemetry = telemetryProvider.capture(),
            runtimeState = NativeRuntimeBridge.inspectRuntimeState(),
            latestRecord = records.firstOrNull(),
            totalLibraryCount = records.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState(
            telemetry = telemetryProvider.capture(),
            runtimeState = NativeRuntimeBridge.inspectRuntimeState()
        )
    )

    fun refreshTelemetry() {
        refreshTick.value += 1
    }

    class Factory(
        private val telemetryProvider: DeviceTelemetryProvider,
        private val repository: AnalyzedAppRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(telemetryProvider, repository) as T
        }
    }
}
