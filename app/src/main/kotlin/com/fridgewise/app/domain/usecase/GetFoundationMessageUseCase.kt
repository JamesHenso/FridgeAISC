package com.fridgewise.app.domain.usecase

import com.fridgewise.app.domain.model.FoundationMessage
import com.fridgewise.app.domain.repository.FoundationRepository
import javax.inject.Inject

class GetFoundationMessageUseCase
    @Inject
    constructor(
        private val repository: FoundationRepository,
    ) {
        suspend operator fun invoke(): FoundationMessage = repository.getMessage()
    }
