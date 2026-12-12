package com.fridgewise.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.feature.profile.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Slim avatar data for the top-bar entry point (F04 D8). */
data class AccountAvatarUi(
    val name: String,
    val email: String,
    val avatarUrl: String?,
)

/**
 * Feeds [MainScaffold]'s `fwAccount` avatar from the shared in-memory profile cache
 * (`ProfileRepository.profile`, singleton). Fetches once when the cache is empty —
 * after that, renames and sign-outs propagate automatically.
 */
@HiltViewModel
class AccountAvatarViewModel
    @Inject
    constructor(
        private val profileRepository: ProfileRepository,
    ) : ViewModel() {
        val avatar: StateFlow<AccountAvatarUi?> =
            profileRepository.profile
                .map { profile ->
                    profile?.let {
                        AccountAvatarUi(
                            name = it.name,
                            email = it.email,
                            avatarUrl = it.avatarUrl,
                        )
                    }
                }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

        fun ensureLoaded() {
            if (profileRepository.profile.value == null) {
                viewModelScope.launch { profileRepository.getProfile() }
            }
        }
    }
