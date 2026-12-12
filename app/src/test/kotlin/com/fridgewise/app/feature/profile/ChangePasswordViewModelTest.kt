package com.fridgewise.app.feature.profile

import com.fridgewise.app.feature.profile.domain.model.ProfileError
import com.fridgewise.app.feature.profile.domain.model.UserProfile
import com.fridgewise.app.feature.profile.domain.repository.ProfileRepository
import com.fridgewise.app.feature.profile.password.ChangePasswordUiEffect
import com.fridgewise.app.feature.profile.password.ChangePasswordViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** T7: ChangePasswordViewModel (contract §7 / D3). */
@OptIn(ExperimentalCoroutinesApi::class)
class ChangePasswordViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeProfileRepository(
        var changeResult: Result<Unit> = Result.success(Unit),
    ) : ProfileRepository {
        var changeCalls = 0

        override val profile: StateFlow<UserProfile?> = MutableStateFlow(null)

        override suspend fun getProfile(): Result<UserProfile> = Result.failure(ProfileError.Unknown("unused"))

        override suspend fun updateName(name: String): Result<UserProfile> =
            Result.failure(ProfileError.Unknown("unused"))

        override suspend fun changePassword(
            currentPassword: String,
            newPassword: String,
        ): Result<Unit> {
            changeCalls++
            return changeResult
        }
    }

    private fun viewModel(repo: FakeProfileRepository) = ChangePasswordViewModel(repo)

    private fun fill(
        vm: ChangePasswordViewModel,
        current: String = "old-password",
        new: String = "new-password-123",
        confirm: String = new,
    ) {
        vm.onCurrentPasswordChange(current)
        vm.onNewPasswordChange(new)
        vm.onConfirmPasswordChange(confirm)
    }

    @Test
    fun `new password shorter than 8 shows new field error and skips repository`() =
        runTest {
            val repo = FakeProfileRepository()
            val vm = viewModel(repo)
            fill(vm, new = "short", confirm = "short")

            vm.submit()

            assertNotNull(vm.uiState.value.newError)
            assertEquals(0, repo.changeCalls)
        }

    @Test
    fun `new password longer than 72 shows new field error`() =
        runTest {
            val repo = FakeProfileRepository()
            val vm = viewModel(repo)
            val long = "a".repeat(73)
            fill(vm, new = long, confirm = long)

            vm.submit()

            assertNotNull(vm.uiState.value.newError)
            assertEquals(0, repo.changeCalls)
        }

    @Test
    fun `mismatched confirm shows confirm field error`() =
        runTest {
            val repo = FakeProfileRepository()
            val vm = viewModel(repo)
            fill(vm, new = "new-password-123", confirm = "different-456")

            vm.submit()

            assertNotNull(vm.uiState.value.confirmError)
            assertEquals(0, repo.changeCalls)
        }

    @Test
    fun `new equal to current shows new field error`() =
        runTest {
            val repo = FakeProfileRepository()
            val vm = viewModel(repo)
            fill(vm, current = "same-pass-123", new = "same-pass-123", confirm = "same-pass-123")

            vm.submit()

            assertNotNull(vm.uiState.value.newError)
            assertEquals(0, repo.changeCalls)
        }

    @Test
    fun `wrong current password maps to the current field`() =
        runTest {
            val repo = FakeProfileRepository(Result.failure(ProfileError.WrongCurrentPassword("bad")))
            val vm = viewModel(repo)
            fill(vm)

            vm.submit()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertNotNull(state.currentError)
            assertEquals(1, repo.changeCalls)
        }

    @Test
    fun `success emits Saved effect`() =
        runTest {
            val repo = FakeProfileRepository()
            val vm = viewModel(repo)
            fill(vm)

            var saved = false
            val job = launch { vm.effects.collect { saved = it == ChangePasswordUiEffect.Saved } }
            vm.submit()
            advanceUntilIdle()

            assertTrue(saved)
            assertEquals(1, repo.changeCalls)
            job.cancel()
        }
}
