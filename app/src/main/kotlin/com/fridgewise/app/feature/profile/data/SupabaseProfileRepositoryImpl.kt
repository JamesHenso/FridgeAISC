package com.fridgewise.app.feature.profile.data

import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.feature.profile.domain.model.ProfileError
import com.fridgewise.app.feature.profile.domain.model.UserProfile
import com.fridgewise.app.feature.profile.domain.repository.ProfileRepository
import com.fridgewise.app.feature.profile.domain.resolveAvatarUrl
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.exception.AuthSessionMissingException
import io.github.jan.supabase.auth.exception.AuthWeakPasswordException
import io.github.jan.supabase.auth.exception.SessionRequiredException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/**
 * Profile data access per docs/contracts/F04_PROFILE_LOGOUT.md (D1, D3, D4, D7):
 * reads/writes PostgREST `public.profiles` filtered by `id = auth.uid()`;
 * password change = re-auth with the current password then `updateUser`.
 *
 * Singleton: keeps an in-memory [profile] cache so the top-bar avatar can show the latest
 * name/avatar without refetching. The cache is guarded two ways: it is only populated with
 * rows whose id matches the current session user, and the auth [SessionStatus] stream clears
 * it on `NotAuthenticated` or when a *different* user authenticates — so a profile never leaks
 * across sign-out/sign-in.
 */
@Singleton
class SupabaseProfileRepositoryImpl
    @Inject
    constructor(
        clientProvider: SupabaseClientProvider,
    ) : ProfileRepository {
        private val client: SupabaseClient? = clientProvider.getOrNull()

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        private val _profile = MutableStateFlow<UserProfile?>(null)
        override val profile: StateFlow<UserProfile?> = _profile.asStateFlow()

        init {
            client
                ?.auth
                ?.sessionStatus
                ?.onEach { status ->
                    when (status) {
                        is SessionStatus.NotAuthenticated -> {
                            _profile.value = null
                        }

                        is SessionStatus.Authenticated -> {
                            val cached = _profile.value
                            if (cached != null && cached.id != status.session.user?.id) {
                                _profile.value = null
                            }
                        }

                        else -> {
                            Unit
                        }
                    }
                }?.launchIn(scope)
        }

        internal constructor(
            client: SupabaseClient,
        ) : this(SupabaseClientProvider(client))

        override suspend fun getProfile(): Result<UserProfile> =
            profileCall {
                val supabase = requireClient()
                val user =
                    supabase.auth.currentUserOrNull()
                        ?: throw ProfileError.Unauthorized("Chưa đăng nhập.")
                val dto =
                    supabase
                        .from(TABLE_PROFILES)
                        .select(columns = PROFILE_COLUMNS) {
                            filter { eq(COLUMN_ID, user.id) }
                            single()
                        }.decodeAs<ProfileDto>()
                dto
                    .toDomain(
                        canChangePassword = canChangePassword(),
                        avatarUrl = resolvedAvatarUrl(dto.avatarUrl, user.userMetadata),
                    ).also { domain -> cacheFor(user.id, domain) }
            }

        override suspend fun updateName(name: String): Result<UserProfile> =
            profileCall {
                val supabase = requireClient()
                val user =
                    supabase.auth.currentUserOrNull()
                        ?: throw ProfileError.Unauthorized("Chưa đăng nhập.")
                val dto =
                    supabase
                        .from(TABLE_PROFILES)
                        .update({ set(COLUMN_NAME, name) }) {
                            filter { eq(COLUMN_ID, user.id) }
                            select(columns = PROFILE_COLUMNS)
                            single()
                        }.decodeAs<ProfileDto>()
                dto
                    .toDomain(
                        canChangePassword = canChangePassword(),
                        avatarUrl = resolvedAvatarUrl(dto.avatarUrl, user.userMetadata),
                    ).also { domain -> cacheFor(user.id, domain) }
            }

        override suspend fun changePassword(
            currentPassword: String,
            newPassword: String,
        ): Result<Unit> =
            profileCall {
                val supabase = requireClient()
                val email =
                    supabase.auth
                        .currentUserOrNull()
                        ?.email
                        ?.takeIf { it.isNotBlank() }
                        ?: throw ProfileError.Unauthorized("Chưa đăng nhập.")
                // D3: re-auth first so an unattended session cannot change the password.
                supabase.auth.signInWith(Email) {
                    this.email = email
                    this.password = currentPassword
                }
                supabase.auth.updateUser { password = newPassword }
            }

        private fun cacheFor(
            sessionUserId: String,
            domain: UserProfile,
        ) {
            if (domain.id == sessionUserId) {
                _profile.value = domain
            }
        }

        private suspend fun <T> profileCall(block: suspend () -> T): Result<T> =
            try {
                Result.success(block())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                Result.failure(exception.toProfileError())
            }

        private fun requireClient(): SupabaseClient =
            client ?: throw ProfileError.Unknown("Cấu hình Supabase không hợp lệ.")

        private fun canChangePassword(): Boolean {
            val user = client?.auth?.currentUserOrNull() ?: return false
            if (user.identities.orEmpty().any { it.provider == PROVIDER_EMAIL }) {
                return true
            }
            val providers =
                user.appMetadata
                    ?.get(PROVIDERS_KEY)
                    ?.let { element -> runCatching { element.jsonArray }.getOrNull() }
                    ?: return false
            return providers.any { element ->
                runCatching { element.jsonPrimitive.content }.getOrNull() == PROVIDER_EMAIL
            }
        }

        /** D7: profiles row → user_metadata.avatar_url → user_metadata.picture. */
        private fun resolvedAvatarUrl(
            profileAvatarUrl: String?,
            userMetadata: JsonObject?,
        ): String? =
            resolveAvatarUrl(
                profileAvatarUrl = profileAvatarUrl,
                metadataAvatarUrl = metadataString(userMetadata, META_AVATAR_URL),
                metadataPicture = metadataString(userMetadata, META_PICTURE),
            )

        /** Only JSON string primitives count, anything else is ignored. */
        private fun metadataString(
            metadata: JsonObject?,
            key: String,
        ): String? =
            metadata
                ?.get(key)
                ?.let { element ->
                    (element as? JsonPrimitive)?.takeIf { it.isString }?.content
                }

        private fun Exception.toProfileError(): ProfileError =
            when (this) {
                is ProfileError -> {
                    this
                }

                is SessionRequiredException -> {
                    ProfileError.Unauthorized("Phiên đăng nhập đã hết hạn.")
                }

                is AuthSessionMissingException -> {
                    ProfileError.Unauthorized("Phiên đăng nhập đã hết hạn.")
                }

                is AuthWeakPasswordException -> {
                    ProfileErrorMapper.map(
                        errorCode = errorCode?.value,
                        statusCode = statusCode,
                    )
                }

                is AuthRestException -> {
                    ProfileErrorMapper.map(
                        errorCode = errorCode?.value,
                        statusCode = statusCode,
                    )
                }

                is RestException -> {
                    ProfileErrorMapper.map(
                        errorCode = null,
                        statusCode = statusCode,
                    )
                }

                is HttpRequestException -> {
                    ProfileError.Network("Không có kết nối mạng.")
                }

                is IOException -> {
                    ProfileError.Network("Không có kết nối mạng.")
                }

                else -> {
                    ProfileError.Unknown(message ?: "Đã có lỗi xảy ra.")
                }
            }

        private companion object {
            const val TABLE_PROFILES = "profiles"
            const val COLUMN_ID = "id"
            const val COLUMN_NAME = "name"
            const val PROVIDER_EMAIL = "email"
            const val PROVIDERS_KEY = "providers"
            const val META_AVATAR_URL = "avatar_url"
            const val META_PICTURE = "picture"
            val PROFILE_COLUMNS: Columns = Columns.list("id", "email", "name", "avatar_url")
        }
    }
