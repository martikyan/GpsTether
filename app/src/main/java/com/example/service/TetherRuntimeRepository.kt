package com.example.service

import com.example.model.TetherRuntimeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-wide reactive holder connecting TetherForegroundService with the Compose ViewModel
 * so UI updates immediately across activity recreations and background/lock-screen transitions.
 */
object TetherRuntimeRepository {
    private val _state = MutableStateFlow(TetherRuntimeState())
    val state: StateFlow<TetherRuntimeState> = _state.asStateFlow()

    fun update(transform: (TetherRuntimeState) -> TetherRuntimeState) {
        _state.update(transform)
    }

    fun appendNmeaLine(line: String) {
        _state.update { current ->
            val updated = (listOf(line) + current.recentNmeaLines).take(30)
            current.copy(recentNmeaLines = updated)
        }
    }

    fun resetToIdle() {
        _state.update { current ->
            current.copy(
                activeMode = com.example.model.TetherMode.NONE,
                connectionState = com.example.model.ConnectionState.IDLE,
                connectedClientsCount = 0,
                remoteEndpointLabel = "",
                errorMessage = null,
            )
        }
    }
}
