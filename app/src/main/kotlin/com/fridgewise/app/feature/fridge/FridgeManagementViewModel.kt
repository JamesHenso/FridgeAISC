package com.fridgewise.app.feature.fridge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.model.JoinFridgeResult
import com.fridgewise.app.domain.model.JoinFridgeStatus
import com.fridgewise.app.domain.usecase.CreateFridgeUseCase
import com.fridgewise.app.domain.usecase.GetFridgeInviteCodeUseCase
import com.fridgewise.app.domain.usecase.JoinFridgeByInviteCodeUseCase
import com.fridgewise.app.domain.usecase.LoadFridgeWorkspaceUseCase
import com.fridgewise.app.domain.usecase.RenameFridgeUseCase
import com.fridgewise.app.domain.usecase.RotateFridgeInviteCodeUseCase
import com.fridgewise.app.domain.usecase.SwitchActiveFridgeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FridgeManagementViewModel
    @Inject
    constructor(
        private val loadWorkspace: LoadFridgeWorkspaceUseCase,
        private val createFridge: CreateFridgeUseCase,
        private val renameFridge: RenameFridgeUseCase,
        private val switchActiveFridge: SwitchActiveFridgeUseCase,
        private val joinFridgeByInviteCode: JoinFridgeByInviteCodeUseCase,
        private val getInviteCode: GetFridgeInviteCodeUseCase,
        private val rotateInviteCode: RotateFridgeInviteCodeUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<FridgeManagementUiState>(FridgeManagementUiState.Loading)
        val uiState: StateFlow<FridgeManagementUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<FridgeUiEffect>(extraBufferCapacity = 4)
        val effects: SharedFlow<FridgeUiEffect> = _effects.asSharedFlow()

        init {
            refresh(fromPullToRefresh = false)
        }

        fun refresh(fromPullToRefresh: Boolean = false) {
            viewModelScope.launch {
                val previous = _uiState.value
                if (fromPullToRefresh) {
                    when (previous) {
                        is FridgeManagementUiState.Content -> {
                            if (previous.isRefreshing || previous.isBusy) return@launch
                            _uiState.update { state ->
                                (state as? FridgeManagementUiState.Content)?.copy(isRefreshing = true) ?: state
                            }
                        }

                        is FridgeManagementUiState.Empty -> {
                            if (previous.isRefreshing || previous.isSubmitting) return@launch
                            _uiState.update { state ->
                                (state as? FridgeManagementUiState.Empty)?.copy(isRefreshing = true) ?: state
                            }
                        }

                        else -> {
                            _uiState.value = FridgeManagementUiState.Loading
                        }
                    }
                } else {
                    _uiState.value = FridgeManagementUiState.Loading
                }

                loadWorkspace()
                    .onSuccess { workspace ->
                        if (workspace.fridges.isEmpty() || workspace.activeFridgeId == null) {
                            _uiState.update { current ->
                                val existingEmpty = current as? FridgeManagementUiState.Empty
                                FridgeManagementUiState.Empty(
                                    isRefreshing = false,
                                    isSubmitting = existingEmpty?.isSubmitting == true,
                                    dialog = existingEmpty?.dialog,
                                )
                            }
                        } else {
                            _uiState.update { current ->
                                val latestContent = current as? FridgeManagementUiState.Content
                                FridgeManagementUiState.Content(
                                    fridges = workspace.fridges,
                                    activeFridgeId = workspace.activeFridgeId,
                                    isRefreshing = false,
                                    isSubmitting = latestContent?.isSubmitting == true,
                                    inviteCodeInput = latestContent?.inviteCodeInput.orEmpty(),
                                    inviteErrorMessage = latestContent?.inviteErrorMessage,
                                    isJoiningByCode = latestContent?.isJoiningByCode == true,
                                    dialog = latestContent?.dialog,
                                )
                            }
                            if (workspace.fallbackFromUnavailableFridge) {
                                _effects.tryEmit(
                                    FridgeUiEffect.ShowMessage(
                                        "Tủ trước đó không còn khả dụng, đã tự động chuyển tủ.",
                                    ),
                                )
                            }
                        }
                    }.onFailure { error ->
                        val message = error.message ?: "Không thể tải danh sách tủ lạnh."
                        if (fromPullToRefresh) {
                            var handled = false
                            _uiState.update { current ->
                                when (current) {
                                    is FridgeManagementUiState.Content -> {
                                        handled = true
                                        current.copy(isRefreshing = false)
                                    }

                                    is FridgeManagementUiState.Empty -> {
                                        handled = true
                                        current.copy(isRefreshing = false)
                                    }

                                    else -> {
                                        current
                                    }
                                }
                            }
                            if (handled) {
                                _effects.tryEmit(FridgeUiEffect.ShowMessage(message))
                            } else {
                                _uiState.value = FridgeManagementUiState.Error(message = message)
                            }
                        } else {
                            _uiState.value = FridgeManagementUiState.Error(message = message)
                        }
                    }
            }
        }

        fun openCreateSheet() {
            _uiState.update { current ->
                when (current) {
                    is FridgeManagementUiState.Empty -> {
                        if (current.isSubmitting) current else current.copy(dialog = FridgeDialogState.Create())
                    }

                    is FridgeManagementUiState.Content -> {
                        if (current.isBusy) current else current.copy(dialog = FridgeDialogState.Create())
                    }

                    else -> {
                        current
                    }
                }
            }
        }

        fun openJoinSheet() {
            _uiState.update { current ->
                when (current) {
                    is FridgeManagementUiState.Empty -> {
                        if (current.isSubmitting) current else current.copy(dialog = FridgeDialogState.JoinByCode())
                    }

                    is FridgeManagementUiState.Content -> {
                        if (current.isBusy) current else current.copy(dialog = FridgeDialogState.JoinByCode())
                    }

                    else -> {
                        current
                    }
                }
            }
        }

        fun openDetailsSheet(fridge: Fridge) {
            val opened =
                FridgeDialogState.Details(
                    fridge = fridge,
                    invite = if (fridge.canRename) InviteState.Loading else InviteState.Hidden,
                )
            _uiState.update { current ->
                val content = current as? FridgeManagementUiState.Content ?: return@update current
                if (content.isBusy) {
                    content
                } else {
                    content.copy(dialog = opened)
                }
            }
            if (fridge.canRename) {
                loadInviteCode(fridge.id)
            }
        }

        fun retryInvite() {
            val dialog = currentDetailsDialog() ?: return
            updateDetailsDialog(dialog.fridge.id) { it.copy(invite = InviteState.Loading) }
            loadInviteCode(dialog.fridge.id)
        }

        fun requestRotateInvite() {
            val dialog = currentDetailsDialog() ?: return
            if (dialog.isRotating) return
            when (dialog.invite) {
                is InviteState.Ready -> {
                    updateDetailsDialog(dialog.fridge.id) { it.copy(showRotateConfirm = true) }
                }

                InviteState.Missing -> {
                    confirmRotateInvite()
                }

                else -> {
                    Unit
                }
            }
        }

        fun confirmRotateInvite() {
            val dialog = currentDetailsDialog() ?: return
            if (dialog.isRotating) return
            val fridgeId = dialog.fridge.id
            updateDetailsDialog(fridgeId) {
                it.copy(isRotating = true, showRotateConfirm = false)
            }
            viewModelScope.launch {
                rotateInviteCode(fridgeId)
                    .onSuccess { invite ->
                        updateDetailsDialog(fridgeId) {
                            it.copy(
                                isRotating = false,
                                invite =
                                    InviteState.Ready(
                                        code = invite.code.orEmpty(),
                                        expiresAt = invite.expiresAt,
                                    ),
                            )
                        }
                        _effects.tryEmit(FridgeUiEffect.ShowMessage("Đã tạo mã mời mới"))
                    }.onFailure { error ->
                        updateDetailsDialog(fridgeId) {
                            it.copy(
                                isRotating = false,
                                invite =
                                    InviteState.Error(
                                        error.message ?: "Không thể tạo mã mời mới.",
                                    ),
                            )
                        }
                    }
            }
        }

        fun dismissRotateConfirm() {
            val dialog = currentDetailsDialog() ?: return
            updateDetailsDialog(dialog.fridge.id) { it.copy(showRotateConfirm = false) }
        }

        fun notifyInviteCopied() {
            _effects.tryEmit(FridgeUiEffect.ShowMessage("Đã sao chép mã mời"))
        }

        private fun loadInviteCode(fridgeId: String) {
            viewModelScope.launch {
                getInviteCode(fridgeId)
                    .onSuccess { invite ->
                        updateDetailsDialog(fridgeId) {
                            it.copy(
                                invite =
                                    if (invite.code.isNullOrBlank() || invite.isExpired) {
                                        InviteState.Missing
                                    } else {
                                        InviteState.Ready(
                                            code = invite.code.orEmpty(),
                                            expiresAt = invite.expiresAt,
                                        )
                                    },
                            )
                        }
                    }.onFailure { error ->
                        updateDetailsDialog(fridgeId) {
                            it.copy(
                                invite =
                                    InviteState.Error(
                                        error.message ?: "Không thể tải mã mời.",
                                    ),
                            )
                        }
                    }
            }
        }

        private fun currentDetailsDialog(): FridgeDialogState.Details? =
            (_uiState.value as? FridgeManagementUiState.Content)
                ?.dialog as? FridgeDialogState.Details

        private fun updateDetailsDialog(
            fridgeId: String,
            transform: (FridgeDialogState.Details) -> FridgeDialogState.Details,
        ) {
            _uiState.update { current ->
                val content = current as? FridgeManagementUiState.Content ?: return@update current
                val dialog = content.dialog as? FridgeDialogState.Details ?: return@update current
                if (dialog.fridge.id != fridgeId) {
                    current
                } else {
                    content.copy(dialog = transform(dialog))
                }
            }
        }

        fun onSheetNameChange(newValue: String) {
            _uiState.update { current ->
                when (current) {
                    is FridgeManagementUiState.Empty -> {
                        val updatedDialog =
                            when (val dialog = current.dialog) {
                                is FridgeDialogState.Create -> {
                                    dialog.copy(nameInput = newValue, errorMessage = null)
                                }

                                is FridgeDialogState.JoinByCode -> {
                                    dialog.copy(
                                        codeInput = sanitizeInviteCodeInput(newValue),
                                        errorMessage = null,
                                    )
                                }

                                else -> {
                                    dialog
                                }
                            }
                        current.copy(dialog = updatedDialog)
                    }

                    is FridgeManagementUiState.Content -> {
                        val updatedDialog =
                            when (val dialog = current.dialog) {
                                is FridgeDialogState.Create -> {
                                    dialog.copy(nameInput = newValue, errorMessage = null)
                                }

                                is FridgeDialogState.Details -> {
                                    if (!dialog.isEditable) {
                                        dialog
                                    } else {
                                        dialog.copy(nameInput = newValue, errorMessage = null)
                                    }
                                }

                                is FridgeDialogState.JoinByCode -> {
                                    dialog.copy(
                                        codeInput = sanitizeInviteCodeInput(newValue),
                                        errorMessage = null,
                                    )
                                }

                                null -> {
                                    null
                                }
                            }
                        current.copy(dialog = updatedDialog)
                    }

                    else -> {
                        current
                    }
                }
            }
        }

        fun onInviteCodeChange(rawCode: String) {
            _uiState.update { current ->
                val content = current as? FridgeManagementUiState.Content ?: return@update current
                if (content.isBusy) {
                    content
                } else {
                    content.copy(
                        inviteCodeInput = sanitizeInviteCodeInput(rawCode),
                        inviteErrorMessage = null,
                    )
                }
            }
        }

        fun submitJoinByCode() {
            val snapshot = _uiState.value as? FridgeManagementUiState.Content ?: return
            if (snapshot.isBusy) return
            val rawCode = snapshot.inviteCodeInput

            viewModelScope.launch {
                _uiState.update { current ->
                    (current as? FridgeManagementUiState.Content)?.copy(
                        isJoiningByCode = true,
                        inviteErrorMessage = null,
                    ) ?: current
                }
                joinFridgeByInviteCode(rawCode)
                    .onSuccess { result ->
                        _uiState.update { current ->
                            val latest = current as? FridgeManagementUiState.Content
                            val base = latest ?: snapshot
                            val updatedList = upsertFridge(base.fridges, result.fridge)
                            base.copy(
                                fridges = updatedList,
                                activeFridgeId = if (result.activated) result.fridge.id else base.activeFridgeId,
                                inviteCodeInput = "",
                                inviteErrorMessage = null,
                                isJoiningByCode = false,
                                dialog = null,
                            )
                        }
                        _effects.tryEmit(FridgeUiEffect.ShowMessage(joinSuccessMessage(result)))
                    }.onFailure { error ->
                        _uiState.update { current ->
                            (current as? FridgeManagementUiState.Content)?.copy(
                                isJoiningByCode = false,
                                inviteErrorMessage = error.message ?: "Không thể tham gia tủ lạnh.",
                            ) ?: current
                        }
                    }
            }
        }

        fun dismissSheet() {
            _uiState.update { current ->
                when (current) {
                    is FridgeManagementUiState.Empty -> {
                        if (current.isSubmitting) current else current.copy(dialog = null)
                    }

                    is FridgeManagementUiState.Content -> {
                        if (current.isBusy) current else current.copy(dialog = null)
                    }

                    else -> {
                        current
                    }
                }
            }
        }

        fun submitSheet() {
            when (val current = _uiState.value) {
                is FridgeManagementUiState.Empty -> {
                    if (current.isSubmitting) return
                    when (val dialog = current.dialog) {
                        is FridgeDialogState.Create -> {
                            submitCreate(rawName = dialog.nameInput)
                        }

                        is FridgeDialogState.JoinByCode -> {
                            submitJoinFromSheet(rawCode = dialog.codeInput)
                        }

                        else -> {
                            Unit
                        }
                    }
                }

                is FridgeManagementUiState.Content -> {
                    if (current.isBusy) return
                    when (val dialog = current.dialog) {
                        is FridgeDialogState.Create -> {
                            submitCreate(rawName = dialog.nameInput)
                        }

                        is FridgeDialogState.Details -> {
                            if (!dialog.isEditable) return
                            submitRename(
                                fridge = dialog.fridge,
                                rawName = dialog.nameInput,
                            )
                        }

                        is FridgeDialogState.JoinByCode -> {
                            submitJoinFromSheet(rawCode = dialog.codeInput)
                        }

                        null -> {
                            Unit
                        }
                    }
                }

                else -> {
                    Unit
                }
            }
        }

        fun selectFridge(fridgeId: String) {
            val current = _uiState.value as? FridgeManagementUiState.Content ?: return
            if (current.activeFridgeId == fridgeId || current.isBusy) return

            viewModelScope.launch {
                _uiState.update { state ->
                    (state as? FridgeManagementUiState.Content)?.copy(isSubmitting = true) ?: state
                }
                switchActiveFridge(fridgeId)
                    .onSuccess { activeId ->
                        _uiState.update { state ->
                            (state as? FridgeManagementUiState.Content)?.copy(
                                activeFridgeId = activeId,
                                isSubmitting = false,
                            ) ?: state
                        }
                        _effects.tryEmit(FridgeUiEffect.ShowMessage("Đã chuyển tủ lạnh hiện tại"))
                    }.onFailure { error ->
                        _uiState.update { state ->
                            (state as? FridgeManagementUiState.Content)?.copy(isSubmitting = false) ?: state
                        }
                        _effects.tryEmit(
                            FridgeUiEffect.ShowMessage(
                                error.message ?: "Không thể chuyển tủ lạnh.",
                            ),
                        )
                        if (error is FridgeError.Forbidden || error is FridgeError.NotFound) {
                            refresh(fromPullToRefresh = true)
                        }
                    }
            }
        }

        private fun submitCreate(rawName: String) {
            viewModelScope.launch {
                val existingFridges =
                    (_uiState.value as? FridgeManagementUiState.Content)?.fridges.orEmpty()
                setSubmitting(true)
                createFridge(rawName = rawName, existingFridges = existingFridges)
                    .onSuccess { created ->
                        _uiState.update { current ->
                            val latestContent = current as? FridgeManagementUiState.Content
                            val baseList = latestContent?.fridges ?: existingFridges
                            FridgeManagementUiState.Content(
                                fridges = upsertFridge(baseList, created),
                                activeFridgeId = created.id,
                                isRefreshing = latestContent?.isRefreshing == true,
                                isSubmitting = false,
                                inviteCodeInput = latestContent?.inviteCodeInput.orEmpty(),
                                inviteErrorMessage = latestContent?.inviteErrorMessage,
                                isJoiningByCode = false,
                                dialog = null,
                            )
                        }
                        _effects.tryEmit(FridgeUiEffect.ShowMessage("Đã tạo tủ lạnh mới"))
                    }.onFailure { error ->
                        setDialogError(error.message ?: "Không thể tạo tủ lạnh.")
                    }
            }
        }

        private fun submitJoinFromSheet(rawCode: String) {
            viewModelScope.launch {
                val existingFridges =
                    (_uiState.value as? FridgeManagementUiState.Content)?.fridges.orEmpty()
                setSubmitting(true)
                joinFridgeByInviteCode(rawCode)
                    .onSuccess { result ->
                        var needsReconcileRefresh = false
                        _uiState.update { current ->
                            needsReconcileRefresh = false
                            val latestContent = current as? FridgeManagementUiState.Content
                            val baseList = latestContent?.fridges ?: existingFridges
                            val resolvedActiveId =
                                when {
                                    result.activated -> {
                                        result.fridge.id
                                    }

                                    latestContent != null -> {
                                        latestContent.activeFridgeId
                                    }

                                    else -> {
                                        needsReconcileRefresh = true
                                        result.fridge.id
                                    }
                                }
                            FridgeManagementUiState.Content(
                                fridges = upsertFridge(baseList, result.fridge),
                                activeFridgeId = resolvedActiveId,
                                isRefreshing = latestContent?.isRefreshing == true,
                                isSubmitting = false,
                                inviteCodeInput = "",
                                inviteErrorMessage = null,
                                isJoiningByCode = false,
                                dialog = null,
                            )
                        }
                        _effects.tryEmit(FridgeUiEffect.ShowMessage(joinSuccessMessage(result)))
                        if (needsReconcileRefresh) {
                            refresh(fromPullToRefresh = true)
                        }
                    }.onFailure { error ->
                        setDialogError(error.message ?: "Không thể tham gia tủ lạnh.")
                    }
            }
        }

        private fun submitRename(
            fridge: Fridge,
            rawName: String,
        ) {
            viewModelScope.launch {
                val existingFridges =
                    (_uiState.value as? FridgeManagementUiState.Content)?.fridges.orEmpty()
                setSubmitting(true)
                renameFridge(
                    fridge = fridge,
                    rawName = rawName,
                    existingFridges = existingFridges,
                ).onSuccess { renamed ->
                    _uiState.update { current ->
                        val latest = current as? FridgeManagementUiState.Content ?: return@update current
                        val updatedList =
                            latest.fridges.map { item ->
                                if (item.id == renamed.id) renamed else item
                            }
                        latest.copy(
                            fridges = updatedList,
                            isSubmitting = false,
                            dialog = null,
                        )
                    }
                    _effects.tryEmit(FridgeUiEffect.ShowMessage("Đã đổi tên tủ lạnh"))
                }.onFailure { error ->
                    setDialogError(error.message ?: "Không thể đổi tên tủ lạnh.")
                    if (error is FridgeError.Forbidden) {
                        refresh(fromPullToRefresh = true)
                    }
                }
            }
        }

        private fun setSubmitting(submitting: Boolean) {
            _uiState.update { current ->
                when (current) {
                    is FridgeManagementUiState.Empty -> current.copy(isSubmitting = submitting)
                    is FridgeManagementUiState.Content -> current.copy(isSubmitting = submitting)
                    else -> current
                }
            }
        }

        private fun setDialogError(message: String) {
            _uiState.update { current ->
                when (current) {
                    is FridgeManagementUiState.Empty -> {
                        val updatedDialog =
                            when (val dialog = current.dialog) {
                                is FridgeDialogState.Create -> dialog.copy(errorMessage = message)
                                is FridgeDialogState.JoinByCode -> dialog.copy(errorMessage = message)
                                else -> dialog
                            }
                        current.copy(
                            isSubmitting = false,
                            dialog = updatedDialog,
                        )
                    }

                    is FridgeManagementUiState.Content -> {
                        val updatedDialog =
                            when (val dialog = current.dialog) {
                                is FridgeDialogState.Create -> dialog.copy(errorMessage = message)
                                is FridgeDialogState.Details -> dialog.copy(errorMessage = message)
                                is FridgeDialogState.JoinByCode -> dialog.copy(errorMessage = message)
                                null -> null
                            }
                        current.copy(
                            isSubmitting = false,
                            dialog = updatedDialog,
                        )
                    }

                    else -> {
                        current
                    }
                }
            }
        }

        private fun upsertFridge(
            existing: List<Fridge>,
            incoming: Fridge,
        ): List<Fridge> =
            if (existing.any { it.id == incoming.id }) {
                existing.map { if (it.id == incoming.id) incoming else it }
            } else {
                existing + incoming
            }

        private fun joinSuccessMessage(result: JoinFridgeResult): String {
            val base =
                when (result.status) {
                    JoinFridgeStatus.JOINED -> "Đã tham gia tủ \"${result.fridge.name}\""
                    JoinFridgeStatus.ALREADY_MEMBER -> "Bạn đã là thành viên của tủ \"${result.fridge.name}\""
                }
            return if (result.activated) {
                base
            } else {
                "$base, nhưng chưa thể chuyển làm tủ đang dùng. Vui lòng chọn lại tủ."
            }
        }

        private fun sanitizeInviteCodeInput(raw: String): String =
            JoinFridgeByInviteCodeUseCase
                .normalize(raw)
                .take(JoinFridgeByInviteCodeUseCase.MAX_LENGTH)
    }
