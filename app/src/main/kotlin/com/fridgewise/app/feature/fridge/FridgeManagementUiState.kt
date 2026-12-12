package com.fridgewise.app.feature.fridge

import com.fridgewise.app.domain.model.Fridge
import java.time.Instant

sealed interface InviteState {
    data object Hidden : InviteState

    data object Loading : InviteState

    data class Ready(
        val code: String,
        val expiresAt: Instant?,
    ) : InviteState

    data object Missing : InviteState

    data class Error(
        val message: String,
    ) : InviteState
}

sealed interface FridgeDialogState {
    val errorMessage: String?

    data class Create(
        val nameInput: String = "",
        override val errorMessage: String? = null,
    ) : FridgeDialogState

    data class Details(
        val fridge: Fridge,
        val nameInput: String = fridge.name,
        override val errorMessage: String? = null,
        val invite: InviteState = InviteState.Hidden,
        val isRotating: Boolean = false,
        val showRotateConfirm: Boolean = false,
    ) : FridgeDialogState {
        val isEditable: Boolean
            get() = fridge.canRename
    }

    data class JoinByCode(
        val codeInput: String = "",
        override val errorMessage: String? = null,
    ) : FridgeDialogState
}

sealed interface FridgeManagementUiState {
    data object Loading : FridgeManagementUiState

    data class Empty(
        val isRefreshing: Boolean = false,
        val isSubmitting: Boolean = false,
        val dialog: FridgeDialogState? = null,
    ) : FridgeManagementUiState

    data class Content(
        val fridges: List<Fridge>,
        val activeFridgeId: String,
        val isRefreshing: Boolean = false,
        val isSubmitting: Boolean = false,
        val inviteCodeInput: String = "",
        val inviteErrorMessage: String? = null,
        val isJoiningByCode: Boolean = false,
        val dialog: FridgeDialogState? = null,
    ) : FridgeManagementUiState {
        val isBusy: Boolean
            get() = isSubmitting || isJoiningByCode
    }

    data class Error(
        val message: String,
    ) : FridgeManagementUiState
}

sealed interface FridgeUiEffect {
    data class ShowMessage(
        val message: String,
    ) : FridgeUiEffect
}
