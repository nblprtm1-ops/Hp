package com.example.research

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class LockedResearchContext(
    val modelId: Long? = null,
    val variantId: Long? = null,
    val conditionId: Long? = null,
    val displayLabel: String = "",
    val isManualLock: Boolean = false
)

data class ResearchUiState(
    val isResearchModeOn: Boolean = false,
    val isCapturing: Boolean = false,
    val activeContext: LockedResearchContext? = null,
    val lastStatusText: String = "",
    val totalCapturedInSession: Int = 0
)

/**
 * State global ringan antara Activity/ViewModel, ResearchCaptureService, dan Quick Settings Tile.
 */
object ResearchSessionState {
    private val _state = MutableStateFlow(ResearchUiState())
    val state: StateFlow<ResearchUiState> = _state.asStateFlow()

    fun setActive(active: Boolean) {
        _state.update {
            it.copy(
                isResearchModeOn = active,
                isCapturing = if (!active) false else it.isCapturing,
                lastStatusText = if (active) "Mode Riset aktif — siap menangkap layar Facebook." else "Mode Riset nonaktif.",
                totalCapturedInSession = if (!active) 0 else it.totalCapturedInSession
            )
        }
    }

    fun setCapturing(capturing: Boolean, statusText: String? = null) {
        _state.update {
            it.copy(
                isCapturing = capturing,
                lastStatusText = statusText ?: it.lastStatusText
            )
        }
    }

    fun incrementCaptured() {
        _state.update {
            it.copy(totalCapturedInSession = it.totalCapturedInSession + 1)
        }
    }

    fun setContext(context: LockedResearchContext?) {
        _state.update { it.copy(activeContext = context) }
    }

    fun updateAutoDetectedContext(brand: String, modelName: String, storageVariant: String) {
        val current = _state.value.activeContext
        // Jangan menimpa konteks apabila pengguna mengunci model secara manual!
        if (current?.isManualLock == true) return
        val label = listOf(brand, modelName, storageVariant).filter { it.isNotBlank() }.joinToString(" ")
        if (label.isBlank()) return
        _state.update {
            it.copy(
                activeContext = LockedResearchContext(
                    displayLabel = label,
                    isManualLock = false
                )
            )
        }
    }

    fun setStatusText(message: String) {
        _state.update { it.copy(lastStatusText = message) }
    }
}
