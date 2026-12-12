package com.fridgewise.app.feature.foundation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.domain.usecase.GetFoundationMessageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FoundationViewModel
    @Inject
    constructor(
        private val getFoundationMessage: GetFoundationMessageUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<FoundationUiState>(FoundationUiState.Loading)
        val uiState: StateFlow<FoundationUiState> = _uiState.asStateFlow()

        init {
            refresh()
        }

        fun refresh() {
            viewModelScope.launch {
                _uiState.value = FoundationUiState.Loading
                _uiState.value =
                    try {
                        val message = getFoundationMessage()
                        FoundationUiState.Ready(message.title, message.subtitle)
                    } catch (exception: Exception) {
                        FoundationUiState.Error(exception.message ?: "Không thể tải dữ liệu")
                    }
            }
        }
    }
