package com.fridgewise.app.feature.foundation

sealed interface FoundationUiState {
    data object Loading : FoundationUiState

    data class Ready(
        val title: String,
        val subtitle: String,
    ) : FoundationUiState

    data class Error(
        val message: String,
    ) : FoundationUiState
}
