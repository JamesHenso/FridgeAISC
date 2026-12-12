package com.fridgewise.app

import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.model.FridgeInviteCode
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.model.JoinFridgeResult
import com.fridgewise.app.domain.model.JoinFridgeStatus
import com.fridgewise.app.domain.repository.FridgeRepository
import com.fridgewise.app.domain.usecase.CreateFridgeUseCase
import com.fridgewise.app.domain.usecase.GetFridgeInviteCodeUseCase
import com.fridgewise.app.domain.usecase.JoinFridgeByInviteCodeUseCase
import com.fridgewise.app.domain.usecase.LoadFridgeWorkspaceUseCase
import com.fridgewise.app.domain.usecase.RenameFridgeUseCase
import com.fridgewise.app.domain.usecase.RotateFridgeInviteCodeUseCase
import com.fridgewise.app.domain.usecase.SwitchActiveFridgeUseCase
import com.fridgewise.app.domain.usecase.ValidateFridgeNameUseCase
import com.fridgewise.app.feature.fridge.FridgeDialogState
import com.fridgewise.app.feature.fridge.FridgeManagementUiState
import com.fridgewise.app.feature.fridge.FridgeManagementViewModel
import com.fridgewise.app.feature.fridge.FridgeUiEffect
import com.fridgewise.app.feature.fridge.InviteState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class FridgeManagementViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `shows Empty state when user has no fridges`() =
        runTest {
            val repo = FakeFridgeRepository(initialFridges = emptyList(), activeId = null)
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value is FridgeManagementUiState.Empty)
        }

    @Test
    fun `falls back to first fridge when saved active_fridge_id is unavailable`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1), activeId = "deleted-id")
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals("f-1", state.activeFridgeId)
            assertEquals("f-1", repo.storedActiveId)
        }

    @Test
    fun `creates fridge from Empty state and switches active fridge to it`() =
        runTest {
            val repo = FakeFridgeRepository(initialFridges = emptyList(), activeId = null)
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openCreateSheet()
            viewModel.onSheetNameChange("  Tủ   mới ")
            viewModel.submitSheet()
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals(1, state.fridges.size)
            assertEquals("Tủ mới", state.fridges.first().name)
            assertEquals(state.fridges.first().id, state.activeFridgeId)
            assertEquals(state.activeFridgeId, repo.storedActiveId)
            assertNull(state.dialog)
        }

    @Test
    fun `blocks duplicate fridge name and keeps sheet open with inline error`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1), activeId = "f-1")
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openCreateSheet()
            viewModel.onSheetNameChange("tủ bếp chính")
            viewModel.submitSheet()
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals(1, state.fridges.size)
            assertNotNull(state.dialog?.errorMessage)
        }

    @Test
    fun `switches active fridge and persists to repository`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val f2 = Fridge("f-2", "Tủ chung", FridgeRole.EDITOR)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1, f2), activeId = "f-1")
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.selectFridge("f-2")
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals("f-2", state.activeFridgeId)
            assertEquals("f-2", repo.storedActiveId)
        }

    @Test
    fun `allows OWNER to rename fridge and updates list`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ cũ", FridgeRole.OWNER)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1), activeId = "f-1")
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openDetailsSheet(f1)
            viewModel.onSheetNameChange("Tủ mới")
            viewModel.submitSheet()
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals("Tủ mới", state.fridges.first().name)
            assertNull(state.dialog)
        }

    @Test
    fun `opens read-only details sheet for EDITOR and ignores rename edits`() =
        runTest {
            val shared = Fridge("f-2", "Tủ chung", FridgeRole.EDITOR)
            val repo = FakeFridgeRepository(initialFridges = listOf(shared), activeId = "f-2")
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openDetailsSheet(shared)
            viewModel.onSheetNameChange("Tên bị chặn")
            viewModel.submitSheet()
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            val details = state.dialog as FridgeDialogState.Details
            assertFalse(details.isEditable)
            assertEquals("Tủ chung", details.nameInput)
            assertEquals("Tủ chung", state.fridges.first().name)
        }

    @Test
    fun `keeps sheet open with error when network fails on create`() =
        runTest {
            val repo =
                FakeFridgeRepository(
                    initialFridges = emptyList(),
                    activeId = null,
                    failCreateWith = FridgeError.Network("Mất kết nối mạng"),
                )
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openCreateSheet()
            viewModel.onSheetNameChange("Tủ nhà")
            viewModel.submitSheet()
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Empty
            assertEquals("Tủ nhà", (state.dialog as FridgeDialogState.Create).nameInput)
            assertEquals("Mất kết nối mạng", state.dialog.errorMessage)
        }

    @Test
    fun `joins shared fridge by invite code, normalizes input, adds to list and sets active`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1), activeId = "f-1")
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.onInviteCodeChange("  join 2026 ")
            val beforeSubmit = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals("JOIN2026", beforeSubmit.inviteCodeInput)

            viewModel.submitJoinByCode()
            advanceUntilIdle()

            val afterSubmit = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals(2, afterSubmit.fridges.size)
            assertEquals("f-shared-1", afterSubmit.activeFridgeId)
            assertEquals("f-shared-1", repo.storedActiveId)
            assertEquals("", afterSubmit.inviteCodeInput)
            assertNull(afterSubmit.inviteErrorMessage)
            assertFalse(afterSubmit.isJoiningByCode)
        }

    @Test
    fun `shows inline error when invite code is invalid or too short`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo =
                FakeFridgeRepository(
                    initialFridges = listOf(f1),
                    activeId = "f-1",
                    failJoinWith = FridgeError.Validation("Mã mời không hợp lệ hoặc đã hết hạn."),
                )
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.onInviteCodeChange("ABC")
            viewModel.submitJoinByCode()
            advanceUntilIdle()

            val shortErr = viewModel.uiState.value as FridgeManagementUiState.Content
            assertNotNull(shortErr.inviteErrorMessage)

            viewModel.onInviteCodeChange("BADCODE1")
            viewModel.submitJoinByCode()
            advanceUntilIdle()

            val invalidErr = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals("Mã mời không hợp lệ hoặc đã hết hạn.", invalidErr.inviteErrorMessage)
            assertEquals("BADCODE1", invalidErr.inviteCodeInput)
        }

    @Test
    fun `joins shared fridge from Empty state via JoinByCode sheet`() =
        runTest {
            val repo = FakeFridgeRepository(initialFridges = emptyList(), activeId = null)
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openJoinSheet()
            viewModel.onSheetNameChange("join2026")
            viewModel.submitSheet()
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals(1, state.fridges.size)
            assertEquals("Tủ gia đình", state.fridges.first().name)
            assertEquals(FridgeRole.EDITOR, state.fridges.first().role)
            assertNull(state.dialog)
        }

    @Test
    fun `pull to refresh keeps Content visible while refreshing and handles failure gracefully`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val gate = CompletableDeferred<Unit>()
            val repo = FakeFridgeRepository(initialFridges = listOf(f1), activeId = "f-1")
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            repo.getFridgesGate = gate
            viewModel.refresh(fromPullToRefresh = true)
            runCurrent()

            val refreshingState = viewModel.uiState.value as FridgeManagementUiState.Content
            assertTrue(refreshingState.isRefreshing)
            assertEquals(1, refreshingState.fridges.size)

            repo.failGetFridgesWith = FridgeError.Network("Mất kết nối")
            val effects = mutableListOf<FridgeUiEffect>()
            val collector = launch { viewModel.effects.collect { effects.add(it) } }
            gate.complete(Unit)
            advanceUntilIdle()
            collector.cancel()

            val afterFailure = viewModel.uiState.value as FridgeManagementUiState.Content
            assertFalse(afterFailure.isRefreshing)
            assertEquals(1, afterFailure.fridges.size)
            assertEquals(
                "Mất kết nối",
                (effects.lastOrNull() as? FridgeUiEffect.ShowMessage)?.message,
            )
        }

    @Test
    fun `handles ALREADY_MEMBER invite status without duplicating fridge`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val f2 = Fridge("f-shared-1", "Tủ gia đình", FridgeRole.EDITOR)
            val repo =
                FakeFridgeRepository(
                    initialFridges = listOf(f1, f2),
                    activeId = "f-1",
                    joinStatus = JoinFridgeStatus.ALREADY_MEMBER,
                )
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            val effects = mutableListOf<FridgeUiEffect>()
            val collector = launch { viewModel.effects.collect { effects.add(it) } }

            viewModel.onInviteCodeChange("MEMBER01")
            viewModel.submitJoinByCode()
            advanceUntilIdle()
            collector.cancel()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals(2, state.fridges.size)
            assertEquals("f-shared-1", state.activeFridgeId)
            assertEquals(
                "Bạn đã là thành viên của tủ \"Tủ gia đình\"",
                (effects.lastOrNull() as? FridgeUiEffect.ShowMessage)?.message,
            )
        }

    @Test
    fun `surfaces RateLimited error inline when join hits 429`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo =
                FakeFridgeRepository(
                    initialFridges = listOf(f1),
                    activeId = "f-1",
                    failJoinWith = FridgeError.RateLimited("Vui lòng thử lại sau 15 phút."),
                )
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.onInviteCodeChange("LIMIT999")
            viewModel.submitJoinByCode()
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals("Vui lòng thử lại sau 15 phút.", state.inviteErrorMessage)
            assertFalse(state.isJoiningByCode)
        }

    @Test
    fun `keeps previous activeFridgeId and warns user when setActiveFridgeId fails after join`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo =
                FakeFridgeRepository(
                    initialFridges = listOf(f1),
                    activeId = "f-1",
                    failSetActiveWith = FridgeError.Network("Mất kết nối"),
                )
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            val effects = mutableListOf<FridgeUiEffect>()
            val collector = launch { viewModel.effects.collect { effects.add(it) } }

            viewModel.onInviteCodeChange("JOIN2026")
            viewModel.submitJoinByCode()
            advanceUntilIdle()
            collector.cancel()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals(2, state.fridges.size)
            assertEquals("f-1", state.activeFridgeId)
            assertEquals("f-1", repo.storedActiveId)
            assertEquals("", state.inviteCodeInput)
            assertNull(state.inviteErrorMessage)
            assertEquals(
                "Đã tham gia tủ \"Tủ gia đình\", nhưng chưa thể chuyển làm tủ đang dùng. Vui lòng chọn lại tủ.",
                (effects.lastOrNull() as? FridgeUiEffect.ShowMessage)?.message,
            )
        }

    @Test
    fun `keeps previous activeFridgeId and warns user when setActiveFridgeId fails from join sheet`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo =
                FakeFridgeRepository(
                    initialFridges = listOf(f1),
                    activeId = "f-1",
                    failSetActiveWith = FridgeError.Network("Mất kết nối"),
                )
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            val effects = mutableListOf<FridgeUiEffect>()
            val collector = launch { viewModel.effects.collect { effects.add(it) } }

            viewModel.openJoinSheet()
            viewModel.onSheetNameChange("JOIN2026")
            viewModel.submitSheet()
            advanceUntilIdle()
            collector.cancel()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals(2, state.fridges.size)
            assertEquals("f-1", state.activeFridgeId)
            assertEquals("f-1", repo.storedActiveId)
            assertNull(state.dialog)
            assertEquals(
                "Đã tham gia tủ \"Tủ gia đình\", nhưng chưa thể chuyển làm tủ đang dùng. Vui lòng chọn lại tủ.",
                (effects.lastOrNull() as? FridgeUiEffect.ShowMessage)?.message,
            )
        }

    @Test
    fun `reconciles workspace and warns user when setActiveFridgeId fails after joining from Empty state`() =
        runTest {
            val repo =
                FakeFridgeRepository(
                    initialFridges = emptyList(),
                    activeId = null,
                    failSetActiveWith = FridgeError.Network("Mất kết nối"),
                )
            val viewModel = createViewModel(repo)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value is FridgeManagementUiState.Empty)

            val effects = mutableListOf<FridgeUiEffect>()
            val collector = launch { viewModel.effects.collect { effects.add(it) } }

            viewModel.openJoinSheet()
            viewModel.onSheetNameChange("JOIN2026")
            viewModel.submitSheet()
            advanceUntilIdle()
            collector.cancel()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals(1, state.fridges.size)
            assertEquals("f-shared-1", state.activeFridgeId)
            assertNull(state.dialog)
            assertTrue(repo.getFridgesCalls >= 2)
            assertTrue(
                effects.any {
                    it is FridgeUiEffect.ShowMessage &&
                        it.message ==
                        "Đã tham gia tủ \"Tủ gia đình\", nhưng chưa thể chuyển làm tủ đang dùng. Vui lòng chọn lại tủ."
                },
            )
        }

    @Test
    fun `restores saved active fridge on load when it is in the list`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val f2 = Fridge("f-2", "Tủ chung", FridgeRole.EDITOR)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1, f2), activeId = "f-2")
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals("f-2", state.activeFridgeId)
            assertEquals("f-2", repo.storedActiveId)
        }

    @Test
    fun `selectFridge network failure keeps previous active fridge and emits error`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val f2 = Fridge("f-2", "Tủ chung", FridgeRole.EDITOR)
            val repo =
                FakeFridgeRepository(
                    initialFridges = listOf(f1, f2),
                    activeId = "f-1",
                    failSetActiveWith = FridgeError.Network("Mất kết nối"),
                )
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            val effects = mutableListOf<FridgeUiEffect>()
            val collector = launch { viewModel.effects.collect { effects.add(it) } }
            viewModel.selectFridge("f-2")
            advanceUntilIdle()
            collector.cancel()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals("f-1", state.activeFridgeId)
            assertEquals("f-1", repo.storedActiveId)
            assertFalse(state.isSubmitting)
            assertEquals(
                "Mất kết nối",
                (effects.lastOrNull() as? FridgeUiEffect.ShowMessage)?.message,
            )
        }

    @Test
    fun `rename forbidden keeps sheet open with error and does not change list`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo =
                FakeFridgeRepository(
                    initialFridges = listOf(f1),
                    activeId = "f-1",
                    failRenameWith = FridgeError.Forbidden("Chỉ chủ tủ mới có quyền đổi tên"),
                )
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openDetailsSheet(f1)
            viewModel.onSheetNameChange("Tủ mới")
            viewModel.submitSheet()
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            val details = state.dialog as? FridgeDialogState.Details
            assertNotNull(details)
            assertEquals("Chỉ chủ tủ mới có quyền đổi tên", details?.errorMessage)
            assertEquals("Tủ bếp chính", state.fridges.first().name)
            assertFalse(state.isSubmitting)
        }

    @Test
    fun `rename duplicate name shows inline error and keeps sheet open`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val f2 = Fridge("f-2", "Tủ chung", FridgeRole.OWNER)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1, f2), activeId = "f-1")
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openDetailsSheet(f1)
            viewModel.onSheetNameChange("tủ chung")
            viewModel.submitSheet()
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            val details = state.dialog as? FridgeDialogState.Details
            assertNotNull(details)
            assertNotNull(details?.errorMessage)
            assertEquals("Tủ bếp chính", state.fridges.first().name)
        }

    @Test
    fun `selecting the already active fridge does not call the repository`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val f2 = Fridge("f-2", "Tủ chung", FridgeRole.EDITOR)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1, f2), activeId = "f-1")
            val viewModel = createViewModel(repo)
            advanceUntilIdle()
            val callsBefore = repo.setActiveCalls

            viewModel.selectFridge("f-1")
            advanceUntilIdle()

            assertEquals(callsBefore, repo.setActiveCalls)
            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            assertEquals("f-1", state.activeFridgeId)
        }

    @Test
    fun `owner opening details loads invite code into Ready state`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1), activeId = "f-1")
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openDetailsSheet(f1)
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            val details = state.dialog as FridgeDialogState.Details
            val invite = details.invite as InviteState.Ready
            assertEquals("ABCD2345", invite.code)
            assertEquals(1, repo.getInviteCalls)
        }

    @Test
    fun `non-owner opening details keeps invite hidden and skips fetch`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ chung", FridgeRole.EDITOR)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1), activeId = "f-1")
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openDetailsSheet(f1)
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            val details = state.dialog as FridgeDialogState.Details
            assertEquals(InviteState.Hidden, details.invite)
            assertEquals(0, repo.getInviteCalls)
        }

    @Test
    fun `null invite code maps to Missing state`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1), activeId = "f-1")
            repo.inviteCodeResult =
                Result.success(
                    FridgeInviteCode(
                        fridgeId = "f-1",
                        code = null,
                        expiresAt = null,
                        isExpired = false,
                    ),
                )
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openDetailsSheet(f1)
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            val details = state.dialog as FridgeDialogState.Details
            assertEquals(InviteState.Missing, details.invite)
        }

    @Test
    fun `rotate from Missing creates code without confirmation`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1), activeId = "f-1")
            repo.inviteCodeResult =
                Result.success(
                    FridgeInviteCode(
                        fridgeId = "f-1",
                        code = null,
                        expiresAt = null,
                        isExpired = false,
                    ),
                )
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openDetailsSheet(f1)
            advanceUntilIdle()
            viewModel.requestRotateInvite()
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            val details = state.dialog as FridgeDialogState.Details
            assertFalse(details.showRotateConfirm)
            val invite = details.invite as InviteState.Ready
            assertEquals("WXYZ6789", invite.code)
            assertEquals(1, repo.rotateCalls)
        }

    @Test
    fun `rotate with existing code requires confirmation then updates code`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1), activeId = "f-1")
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openDetailsSheet(f1)
            advanceUntilIdle()

            viewModel.requestRotateInvite()
            var state = viewModel.uiState.value as FridgeManagementUiState.Content
            var details = state.dialog as FridgeDialogState.Details
            assertTrue(details.showRotateConfirm)
            assertEquals(0, repo.rotateCalls)

            viewModel.confirmRotateInvite()
            advanceUntilIdle()

            state = viewModel.uiState.value as FridgeManagementUiState.Content
            details = state.dialog as FridgeDialogState.Details
            assertFalse(details.showRotateConfirm)
            assertFalse(details.isRotating)
            val invite = details.invite as InviteState.Ready
            assertEquals("WXYZ6789", invite.code)
            assertEquals(1, repo.rotateCalls)
        }

    @Test
    fun `rotate failure surfaces error and keeps previous code`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1), activeId = "f-1")
            repo.rotateResult = Result.failure(FridgeError.Network("Mất kết nối"))
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openDetailsSheet(f1)
            advanceUntilIdle()
            viewModel.requestRotateInvite()
            viewModel.confirmRotateInvite()
            advanceUntilIdle()

            val state = viewModel.uiState.value as FridgeManagementUiState.Content
            val details = state.dialog as FridgeDialogState.Details
            assertFalse(details.isRotating)
            val invite = details.invite as InviteState.Error
            assertEquals("Mất kết nối", invite.message)
        }

    @Test
    fun `invite load failure shows Error then retry recovers`() =
        runTest {
            val f1 = Fridge("f-1", "Tủ bếp chính", FridgeRole.OWNER)
            val repo = FakeFridgeRepository(initialFridges = listOf(f1), activeId = "f-1")
            repo.inviteCodeResult = Result.failure(FridgeError.Network("Mất kết nối"))
            val viewModel = createViewModel(repo)
            advanceUntilIdle()

            viewModel.openDetailsSheet(f1)
            advanceUntilIdle()

            var state = viewModel.uiState.value as FridgeManagementUiState.Content
            var details = state.dialog as FridgeDialogState.Details
            val error = details.invite as InviteState.Error
            assertEquals("Mất kết nối", error.message)

            repo.inviteCodeResult = null
            viewModel.retryInvite()
            advanceUntilIdle()

            state = viewModel.uiState.value as FridgeManagementUiState.Content
            details = state.dialog as FridgeDialogState.Details
            val invite = details.invite as InviteState.Ready
            assertEquals("ABCD2345", invite.code)
            assertEquals(2, repo.getInviteCalls)
        }

    private fun createViewModel(repo: FakeFridgeRepository): FridgeManagementViewModel {
        val validator = ValidateFridgeNameUseCase()
        return FridgeManagementViewModel(
            loadWorkspace = LoadFridgeWorkspaceUseCase(repo),
            createFridge = CreateFridgeUseCase(repo, validator),
            renameFridge = RenameFridgeUseCase(repo, validator),
            switchActiveFridge = SwitchActiveFridgeUseCase(repo),
            joinFridgeByInviteCode = JoinFridgeByInviteCodeUseCase(repo),
            getInviteCode = GetFridgeInviteCodeUseCase(repo),
            rotateInviteCode = RotateFridgeInviteCodeUseCase(repo),
        )
    }

    private class FakeFridgeRepository(
        initialFridges: List<Fridge>,
        activeId: String?,
        private val failCreateWith: FridgeError? = null,
        private val failJoinWith: FridgeError? = null,
        private val failSetActiveWith: FridgeError? = null,
        private val failRenameWith: FridgeError? = null,
        private val joinStatus: JoinFridgeStatus = JoinFridgeStatus.JOINED,
    ) : FridgeRepository {
        private val fridges = initialFridges.toMutableList()
        var storedActiveId: String? = activeId
        var getFridgesCalls: Int = 0
        var setActiveCalls: Int = 0
        var getFridgesGate: CompletableDeferred<Unit>? = null
        var failGetFridgesWith: FridgeError? = null

        override suspend fun getFridges(): Result<List<Fridge>> {
            getFridgesCalls++
            getFridgesGate?.await()
            failGetFridgesWith?.let { return Result.failure(it) }
            return Result.success(fridges.toList())
        }

        override suspend fun getActiveFridgeId(): Result<String?> = Result.success(storedActiveId)

        override suspend fun setActiveFridgeId(fridgeId: String?): Result<String?> {
            setActiveCalls++
            failSetActiveWith?.let { return Result.failure(it) }
            storedActiveId = fridgeId
            return Result.success(fridgeId)
        }

        override suspend fun createFridge(
            name: String,
            idempotencyKey: String,
        ): Result<Fridge> {
            failCreateWith?.let { return Result.failure(it) }
            val created = Fridge(id = "f-new-${fridges.size + 1}", name = name, role = FridgeRole.OWNER)
            fridges.add(created)
            return Result.success(created)
        }

        override suspend fun renameFridge(
            fridgeId: String,
            name: String,
        ): Result<Fridge> {
            failRenameWith?.let { return Result.failure(it) }
            val index = fridges.indexOfFirst { it.id == fridgeId }
            val updated = fridges[index].copy(name = name)
            fridges[index] = updated
            return Result.success(updated)
        }

        override suspend fun joinFridgeByInviteCode(inviteCode: String): Result<JoinFridgeResult> {
            failJoinWith?.let { return Result.failure(it) }
            val joined = Fridge(id = "f-shared-1", name = "Tủ gia đình", role = FridgeRole.EDITOR)
            if (fridges.none { it.id == joined.id }) {
                fridges.add(joined)
            }
            return Result.success(
                JoinFridgeResult(
                    status = joinStatus,
                    fridge = joined,
                ),
            )
        }

        var inviteCodeResult: Result<FridgeInviteCode>? = null
        var rotateResult: Result<FridgeInviteCode>? = null
        var getInviteCalls: Int = 0
        var rotateCalls: Int = 0

        override suspend fun getInviteCode(fridgeId: String): Result<FridgeInviteCode> {
            getInviteCalls++
            return inviteCodeResult
                ?: Result.success(
                    FridgeInviteCode(
                        fridgeId = fridgeId,
                        code = "ABCD2345",
                        expiresAt = Instant.parse("2027-01-01T00:00:00Z"),
                        isExpired = false,
                    ),
                )
        }

        override suspend fun rotateInviteCode(
            fridgeId: String,
            ttlDays: Int,
        ): Result<FridgeInviteCode> {
            rotateCalls++
            return rotateResult
                ?: Result.success(
                    FridgeInviteCode(
                        fridgeId = fridgeId,
                        code = "WXYZ6789",
                        expiresAt = Instant.parse("2027-01-08T00:00:00Z"),
                        isExpired = false,
                    ),
                )
        }
    }
}
