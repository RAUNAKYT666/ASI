package com.example.installer

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.analyzer.IpaAnalysisProgress
import com.example.compatibility.CompatibilityReport
import com.example.data.AnalyzedAppRepository
import com.example.data.SettingsPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface IpaImportUiState {
    data object Idle : IpaImportUiState

    data class Analyzing(
        val fileName: String,
        val fileSizeBytes: Long,
        val progress: IpaAnalysisProgress
    ) : IpaImportUiState

    data class LoadingArchive(
        val fileName: String
    ) : IpaImportUiState

    data class Browsing(
        val fileName: String,
        val entries: List<IpaArchiveEntry>
    ) : IpaImportUiState

    data class Completed(
        val report: CompatibilityReport,
        val savedRecordId: Long?
    ) : IpaImportUiState

    data class Failed(
        val fileName: String?,
        val message: String
    ) : IpaImportUiState
}

class IpaImportViewModel(
    private val importManager: IpaImportManager,
    private val repository: AnalyzedAppRepository,
    private val settingsPreferences: SettingsPreferences
) : ViewModel() {

    private val _uiState =
        MutableStateFlow<IpaImportUiState>(IpaImportUiState.Idle)

    val uiState: StateFlow<IpaImportUiState> = _uiState.asStateFlow()

    fun browseSelectedUri(uri: Uri?) {
        if (uri == null) return

        viewModelScope.launch {
            var docName: String? = null

            try {
                val docInfo = importManager.queryDocumentMetadata(uri)
                docName = docInfo.displayName

                _uiState.value =
                    IpaImportUiState.LoadingArchive(docInfo.displayName)

                val entries = importManager.browseArchive(uri)

                _uiState.value = IpaImportUiState.Browsing(
                    fileName = docInfo.displayName,
                    entries = entries
                )
            } catch (e: SecurityException) {
                _uiState.value = IpaImportUiState.Failed(
                    fileName = docName,
                    message = "Permission denied: ${e.message ?: "Cannot read this file."}"
                )
            } catch (e: Exception) {
                _uiState.value = IpaImportUiState.Failed(
                    fileName = docName,
                    message = "Unable to browse IPA archive: ${e.message ?: "Unexpected error"}"
                )
            }
        }
    }

    fun handleSelectedUri(uri: Uri?) {
        if (uri == null) return

        viewModelScope.launch {
            var docName: String? = null

            try {
                val docInfo = importManager.queryDocumentMetadata(uri)
                docName = docInfo.displayName

                _uiState.value = IpaImportUiState.Analyzing(
                    fileName = docInfo.displayName,
                    fileSizeBytes = docInfo.sizeBytes,
                    progress = IpaAnalysisProgress(
                        "Preparing SAF stream…",
                        0,
                        0.02f
                    )
                )

                val report = importManager.inspectDocument(docInfo) { progress ->
                    _uiState.value = IpaImportUiState.Analyzing(
                        fileName = docInfo.displayName,
                        fileSizeBytes = docInfo.sizeBytes,
                        progress = progress
                    )
                }

                val autoSave =
                    settingsPreferences.settingsFlow.first().autoSaveToLibrary

                val savedId =
                    if (autoSave) repository.saveReport(report) else null

                _uiState.value = IpaImportUiState.Completed(
                    report = report,
                    savedRecordId = savedId
                )
            } catch (e: SecurityException) {
                _uiState.value = IpaImportUiState.Failed(
                    fileName = docName,
                    message = "Permission denied accessing the selected document: ${e.message ?: "SAF read error"}"
                )
            } catch (e: Exception) {
                _uiState.value = IpaImportUiState.Failed(
                    fileName = docName,
                    message = "Unable to inspect IPA archive: ${e.message ?: "unexpected error"}"
                )
            }
        }
    }

    fun saveCurrentReportToLibrary() {
        val current =
            _uiState.value as? IpaImportUiState.Completed ?: return

        if (current.savedRecordId != null) return

        viewModelScope.launch {
            val savedId = repository.saveReport(current.report)
            _uiState.value = current.copy(savedRecordId = savedId)
        }
    }

    fun reset() {
        _uiState.value = IpaImportUiState.Idle
    }

    class Factory(
        private val importManager: IpaImportManager,
        private val repository: AnalyzedAppRepository,
        private val settingsPreferences: SettingsPreferences
    ) : ViewModelProvider.Factory {

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return IpaImportViewModel(
                importManager,
                repository,
                settingsPreferences
            ) as T
        }
    }
}
