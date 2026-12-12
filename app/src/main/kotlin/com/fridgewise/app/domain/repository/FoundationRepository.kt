package com.fridgewise.app.domain.repository

import com.fridgewise.app.domain.model.FoundationMessage

interface FoundationRepository {
    suspend fun getMessage(): FoundationMessage
}
