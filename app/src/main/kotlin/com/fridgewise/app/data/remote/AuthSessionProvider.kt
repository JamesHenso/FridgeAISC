package com.fridgewise.app.data.remote

import com.fridgewise.app.core.network.SupabaseClientProvider
import io.github.jan.supabase.auth.auth
import javax.inject.Inject
import javax.inject.Singleton

interface AuthSessionProvider {
    fun currentAccessToken(): String?

    fun currentUserId(): String? = null
}

@Singleton
class SupabaseAuthSessionProvider internal constructor(
    private val tokenSupplier: () -> String?,
    private val userIdSupplier: () -> String? = { null },
) : AuthSessionProvider {
    @Inject
    constructor(clientProvider: SupabaseClientProvider) : this(
        tokenSupplier = {
            clientProvider
                .getOrNull()
                ?.auth
                ?.currentSessionOrNull()
                ?.accessToken
        },
        userIdSupplier = {
            val auth = clientProvider.getOrNull()?.auth
            auth?.currentSessionOrNull()?.user?.id ?: auth?.currentUserOrNull()?.id
        },
    )

    override fun currentAccessToken(): String? = tokenSupplier()?.trim()?.takeIf { it.isNotEmpty() }

    override fun currentUserId(): String? = userIdSupplier()?.trim()?.takeIf { it.isNotEmpty() }
}
