package com.example.runtime

import androidx.lifecycle.ViewModel
import com.example.bridge.NativeRuntimeBridge
import com.example.bridge.NativeRuntimeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class NativeRuntimeViewModel : ViewModel() {

    private val _runtimeState = MutableStateFlow(NativeRuntimeBridge.inspectRuntimeState())
    val runtimeState: StateFlow<NativeRuntimeState> = _runtimeState.asStateFlow()

    fun recheckBridge() {
        _runtimeState.value = NativeRuntimeBridge.inspectRuntimeState()
    }
}
