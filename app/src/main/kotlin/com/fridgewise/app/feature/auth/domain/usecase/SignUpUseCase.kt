package com.fridgewise.app.feature.auth.domain.usecase

import com.fridgewise.app.feature.auth.domain.model.SignUpOutcome
import com.fridgewise.app.feature.auth.domain.model.SignUpRequest
import com.fridgewise.app.feature.auth.domain.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/**
 * Signs up through the repository. When a session is returned, makes sure the user has an
 * active fridge (contract D6 / E10); a failure there must not block entering the app.
 */
class SignUpUseCase
    @Inject
    constructor(
        private val repository: AuthRepository,
    ) {
        suspend operator fun invoke(request: SignUpRequest): SignUpOutcome {
            val outcome = repository.signUp(request)
            if (outcome is SignUpOutcome.SignedIn) {
                try {
                    repository.ensureActiveFridge()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    // E10: Inventory shows "no fridge yet"; sign-up itself succeeded.
                }
            }
            return outcome
        }
    }
