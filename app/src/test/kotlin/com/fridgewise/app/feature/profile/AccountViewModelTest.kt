package com.fridgewise.app.feature.profile

import com.fridgewise.app.domain.model.Fridge
import com.fridgewise.app.domain.model.FridgeInviteCode
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.model.JoinFridgeResult
import com.fridgewise.app.domain.repository.FridgeRepository
import com.fridgewise.app.feature.profile.domain.model.ProfileError
import com.fridgewise.app.feature.profile.domain.model.UserProfile
import com.fridgewise.app.feature.profile.domain.repository.ProfileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** T5: AccountViewModel (contract §7). */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {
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
    ) : ProfileRepository {
        override val profile: StateFlow<UserProfile?> = MutableStateFlow(null)

        override suspend fun getProfile(): Result<UserProfile> = profileResult

        override suspend fun updateName(name: String): Result<UserProfile> = profileResult

        override suspend fun changePassword(
            currentPassword: String,
            newPassword: String,
        ): Result<Unit> = Result.success(Unit)
    }

    private class FakeFridgeRepository(
        var fridgesResult: Result<List<Fridge>>,
        var activeIdResult: Result<String?>,
    ) : FridgeRepository {
        override suspend fun getFridges(): Result<List<Fridge>> = fridgesResult

        override suspend fun getActiveFridgeId(): Result<String?> = activeIdResult

        override suspend fun setActiveFridgeId(fridgeId: String?): Result<String?> = activeIdResult

        override suspend fun createFridge(
            name: String,
            idempotencyKey: String,
        ): Result<Fridge> = fridgesResult.map { it.first() }

        override suspend fun renameFridge(
            fridgeId: String,
            name: String,
        ): Result<Fridge> = fridgesResult.map { it.first() }

        override suspend fun joinFridgeByInviteCode(inviteCode: String): Result<JoinFridgeResult> =
            throw UnsupportedOperationException()

        override suspend fun getInviteCode(fridgeId: String): Result<FridgeInviteCode> =
            throw UnsupportedOperationException()

        override suspend fun rotateInviteCode(
            fridgeId: String,
            ttlDays: Int,
        ): Result<FridgeInviteCode> = throw UnsupportedOperationException()
    }

    private fun viewModel(
        profileResult: Result<UserProfile> = Result.success(profile),
        fridgesResult: Result<List<Fridge>> =
            Result.success(
                listOf(
                    Fridge("f1", "Tủ nhà", FridgeRole.OWNER),
                    Fridge("f2", "Tủ trọ", FridgeRole.VIEWER),
                ),
            ),
        activeIdResult: Result<String?> = Result.success("f1"),
    ) = AccountViewModel(
        profileRepository = FakeProfileRepository(profileResult),
        fridgeRepository = FakeFridgeRepository(fridgesResult, activeIdResult),
    )

    @Test
    fun `loads profile and fridge summary on init`() =
        runTest {
            val vm = viewModel()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals(profile, (state.profile as ProfileSection.Loaded).profile)
            assertEquals("Tủ nhà", state.fridgeSummary?.activeFridgeName)
            assertEquals(2, state.fridgeSummary?.fridgeCount)
        }

    @Test
    fun `profile error shows Error section and sign-out still works`() =
        runTest {
            val vm = viewModel(profileResult = Result.failure(ProfileError.Network("offline")))
            advanceUntilIdle()

            val state = vm.uiState.value
            assertTrue(state.profile is ProfileSection.Error)
            assertFalse((state.profile as ProfileSection.Error).isUnauthorized)

            var signOutCalls = 0
            vm.confirmSignOut { signOutCalls++ }
            assertEquals(1, signOutCalls)
        }

    @Test
    fun `unauthorized profile error is flagged`() =
        runTest {
            val vm = viewModel(profileResult = Result.failure(ProfileError.Unauthorized("expired")))
            advanceUntilIdle()

            val state = vm.uiState.value.profile as ProfileSection.Error
            assertTrue(state.isUnauthorized)
        }

    @Test
    fun `fridge failure hides the summary strip`() =
        runTest {
            val vm =
                viewModel(
                    fridgesResult = Result.failure(IllegalStateException("backend down")),
                )
            advanceUntilIdle()

            val state = vm.uiState.value
            assertTrue(state.profile is ProfileSection.Loaded)
            assertNull(state.fridgeSummary)
        }

    @Test
    fun `sign-out dialog toggles via request and dismiss`() =
        runTest {
            val vm = viewModel()
            advanceUntilIdle()

            vm.requestSignOut()
            assertTrue(vm.uiState.value.isSignOutDialogVisible)

            vm.dismissSignOut()
            assertFalse(vm.uiState.value.isSignOutDialogVisible)
        }

    @Test
    fun `confirm sign-out invokes the callback exactly once`() =
        runTest {
            val vm = viewModel()
            advanceUntilIdle()
            vm.requestSignOut()

            var calls = 0
            vm.confirmSignOut { calls++ }
            vm.confirmSignOut { calls++ }

            assertEquals(1, calls)
            assertTrue(vm.uiState.value.isSigningOut)
            assertFalse(vm.uiState.value.isSignOutDialogVisible)
        }
}
