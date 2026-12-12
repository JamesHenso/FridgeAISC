package com.fridgewise.app.feature.profile

import com.fridgewise.app.R
import com.fridgewise.app.core.ui.UiText
import com.fridgewise.app.feature.profile.domain.model.ProfileError
import com.fridgewise.app.feature.profile.domain.model.UserProfile
import com.fridgewise.app.feature.profile.domain.repository.ProfileRepository
import com.fridgewise.app.feature.profile.domain.usecase.ValidateProfileNameUseCase
import com.fridgewise.app.feature.profile.edit.EditProfileUiEffect
import com.fridgewise.app.feature.profile.edit.EditProfileViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** T6: EditProfileViewModel (contract §7). */
@OptIn(ExperimentalCoroutinesApi::class)
class EditProfileViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val profile =
        UserProfile(
            id = "user-1",
            email = "test@example.com",
            name = "Đặng Quang Huy",
            avatarUrl = null,
            canChangePassword = true,
        )

    private class FakeProfileRepository(
        var profileResult: Result<UserProfile>,
        var updateResult: Result<UserProfile> =
            Result.success(
                UserProfile("", "", "", null, false),
            ),
        var updateGate: CompletableDeferred<Result<UserProfile>>? = null,
    ) : ProfileRepository {
        var updateCalls = 0
        var lastName: String? = null

        override val profile = MutableStateFlow<UserProfile?>(null)

        var getCalls = 0

        override suspend fun getProfile(): Result<UserProfile> {
            getCalls++
            return profileResult.onSuccess { profile.value = it }
        }

        override suspend fun updateName(name: String): Result<UserProfile> {
            updateCalls++
            lastName = name
            return updateGate?.await() ?: updateResult
        }

        override suspend fun changePassword(
            currentPassword: String,
            newPassword: String,
        ): Result<Unit> = Result.success(Unit)
    }

    private fun viewModel(repo: FakeProfileRepository) = EditProfileViewModel(repo, ValidateProfileNameUseCase())

    @Test
    fun `load failure disables editing until retry succeeds`() =
        runTest {
            val repo = FakeProfileRepository(Result.failure(ProfileError.Network("offline")))
            val vm = viewModel(repo)
            advanceUntilIdle()
            assertFalse(vm.uiState.value.isLoading)
            assertFalse(vm.uiState.value.hasProfile)
            assertTrue(vm.uiState.value.loadError != null)
            vm.onNameChange("Huy")
            assertFalse(vm.uiState.value.canSave)
            repo.profileResult = Result.success(profile)
            vm.load()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.hasProfile)
            assertNull(vm.uiState.value.loadError)
            assertEquals(profile.email, vm.uiState.value.email)
        }

    @Test
    fun `cached profile remains available when refresh fails`() =
        runTest {
            val repo = FakeProfileRepository(Result.failure(ProfileError.Network("offline")))
            repo.profile.value = profile
            val vm = viewModel(repo)
            advanceUntilIdle()
            assertTrue(vm.uiState.value.hasProfile)
            assertEquals(profile.email, vm.uiState.value.email)
            assertEquals(profile.name, vm.uiState.value.name)
        }

    @Test
    fun `loaded whitespace and blank names do not enable save`() =
        runTest {
            for (name in listOf("  Huy  ", "")) {
                val vm = viewModel(FakeProfileRepository(Result.success(profile.copy(name = name))))
                advanceUntilIdle()
                assertFalse(vm.uiState.value.canSave)
                assertEquals(name.isNotBlank(), vm.uiState.value.isNameValid)
            }
        }

    @Test
    fun `avatar reloads on reentry after logout with the same viewmodel`() =
        runTest {
            val repo = FakeProfileRepository(Result.success(profile))
            val vm = AccountAvatarViewModel(repo)
            vm.ensureLoaded()
            advanceUntilIdle()
            assertEquals(1, repo.getCalls)
            assertEquals(profile.name, vm.avatar.value?.name)
            vm.ensureLoaded()
            advanceUntilIdle()
            assertEquals(1, repo.getCalls)
            repo.profile.value = null
            advanceUntilIdle()
            assertNull(vm.avatar.value)
            repo.profileResult = Result.success(profile.copy(name = "New name"))
            vm.ensureLoaded()
            advanceUntilIdle()
            assertEquals(2, repo.getCalls)
            assertEquals("New name", vm.avatar.value?.name)
        }

    @Test
    fun `loads profile into the form`() =
        runTest {
            val vm = viewModel(FakeProfileRepository(Result.success(profile)))
            advanceUntilIdle()

            val state = vm.uiState.value
            assertFalse(state.isLoading)
            assertEquals("test@example.com", state.email)
            assertEquals("Đặng Quang Huy", state.name)
            assertEquals("Đặng Quang Huy", state.originalName)
            assertFalse(state.canSave)
        }

    @Test
    fun `canSave follows dirty and valid name`() =
        runTest {
            val vm = viewModel(FakeProfileRepository(Result.success(profile)))
            advanceUntilIdle()

            vm.onNameChange("  Huy   Đặng ")
            assertTrue(vm.uiState.value.canSave)

            vm.onNameChange("   ")
            assertFalse(vm.uiState.value.canSave)

            vm.onNameChange("Đặng Quang Huy")
            assertFalse("unchanged name must disable save", vm.uiState.value.canSave)
        }

    @Test
    fun `invalid name surfaces a field error and skips the repository`() =
        runTest {
            val repo = FakeProfileRepository(Result.success(profile))
            val vm = viewModel(repo)
            advanceUntilIdle()

            vm.onNameChange("   ")
            // Force isNameValid true path through save guard: blank input disables canSave.
            assertFalse(vm.uiState.value.canSave)
            vm.save()
            advanceUntilIdle()
            assertEquals(0, repo.updateCalls)
        }

    @Test
    fun `blank name shows required error and disables save`() =
        runTest {
            val vm = viewModel(FakeProfileRepository(Result.success(profile)))
            advanceUntilIdle()

            vm.onNameChange("   ")

            val state = vm.uiState.value
            assertFalse(state.canSave)
            assertEquals(
                UiText.Resource(R.string.profile_name_required),
                state.nameError,
            )
        }

    @Test
    fun `name over max length shows too long error and disables save`() =
        runTest {
            val vm = viewModel(FakeProfileRepository(Result.success(profile)))
            advanceUntilIdle()

            vm.onNameChange("a".repeat(ValidateProfileNameUseCase.NAME_MAX_LENGTH + 1))

            val state = vm.uiState.value
            assertFalse(state.canSave)
            assertEquals(
                UiText.Resource(
                    R.string.profile_name_too_long,
                    listOf(ValidateProfileNameUseCase.NAME_MAX_LENGTH),
                ),
                state.nameError,
            )
        }

    @Test
    fun `name equal to original after normalization is not dirty`() =
        runTest {
            val repo =
                FakeProfileRepository(
                    Result.success(profile.copy(name = "Huy")),
                )
            val vm = viewModel(repo)
            advanceUntilIdle()

            vm.onNameChange("Huy  ")

            val state = vm.uiState.value
            assertNull(state.nameError)
            assertFalse(state.canSave)
        }

    @Test
    fun `valid edit clears a previously shown error`() =
        runTest {
            val vm = viewModel(FakeProfileRepository(Result.success(profile)))
            advanceUntilIdle()

            vm.onNameChange("   ")
            assertTrue(vm.uiState.value.nameError != null)

            vm.onNameChange("Huy")
            assertNull(vm.uiState.value.nameError)
        }

    @Test
    fun `save emits Saved effect and sends the normalized name`() =
        runTest {
            val repo =
                FakeProfileRepository(
                    profileResult = Result.success(profile),
                    updateResult = Result.success(profile.copy(name = "Huy Đặng")),
                )
            val vm = viewModel(repo)
            advanceUntilIdle()

            var saved = false
            val job = launch { vm.effects.collect { saved = it == EditProfileUiEffect.Saved } }
            vm.onNameChange("  Huy   Đặng ")
            vm.save()
            advanceUntilIdle()

            assertTrue(saved)
            assertEquals("Huy Đặng", repo.lastName)
            assertEquals(1, repo.updateCalls)
            job.cancel()
        }

    @Test
    fun `network failure keeps input and shows error message`() =
        runTest {
            val repo =
                FakeProfileRepository(
                    profileResult = Result.success(profile),
                    updateResult = Result.failure(ProfileError.Network("offline")),
                )
            val vm = viewModel(repo)
            advanceUntilIdle()

            vm.onNameChange("Huy Đặng")
            vm.save()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertFalse(state.isSaving)
            assertEquals("Huy Đặng", state.name)
            assertTrue(state.errorMessage != null)
            assertNull(state.nameError)
        }

    @Test
    fun `double submit triggers only one repository call`() =
        runTest {
            val repo =
                FakeProfileRepository(
                    profileResult = Result.success(profile),
                    updateGate = CompletableDeferred(),
                )
            val vm = viewModel(repo)
            advanceUntilIdle()

            vm.onNameChange("Huy Đặng")
            vm.save()
            runCurrent()
            vm.save()
            runCurrent()
            repo.updateGate!!.complete(Result.success(profile.copy(name = "Huy Đặng")))
            advanceUntilIdle()

            assertEquals(1, repo.updateCalls)
        }
}
