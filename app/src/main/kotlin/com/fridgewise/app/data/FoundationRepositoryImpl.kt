package com.fridgewise.app.data

import com.fridgewise.app.domain.model.FoundationMessage
import com.fridgewise.app.domain.repository.FoundationRepository
import javax.inject.Inject

/** Temporary in-memory example. Replace it with feature-specific repositories. */
class FoundationRepositoryImpl
    @Inject
    constructor() : FoundationRepository {
        override suspend fun getMessage(): FoundationMessage =
            FoundationMessage(
                title = "FridgeWise",
                subtitle = "Nền tảng Android đã sẵn sàng để phát triển tính năng.",
            )
    }
