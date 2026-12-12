package com.fridgewise.app.feature.profile.domain

import com.fridgewise.app.feature.profile.domain.usecase.ValidateProfileNameUseCase
import java.util.Locale

// Avatar display rules from docs/contracts/F04_PROFILE_LOGOUT.md (D7).
// Pure Kotlin: no I/O, no Android.

/**
 * Initials for the avatar fallback: normalized name, ≥2 words → first code point of the
 * first + last word; 1 word → its first code point; blank name → first code point of the
 * email local-part. Uppercased with locale `vi`. Code points (not chars) so supplementary
 * characters are never split.
 */
fun avatarInitials(
    name: String,
    email: String,
): String {
    val normalized = ValidateProfileNameUseCase.normalize(name)
    val words = normalized.split(' ').filter { it.isNotEmpty() }
    val raw =
        when {
            words.size >= 2 -> firstCodePoint(words.first()) + firstCodePoint(words.last())
            words.size == 1 -> firstCodePoint(words[0])
            else -> firstCodePoint(email.substringBefore('@').ifBlank { email })
        }
    return raw.uppercase(Locale.forLanguageTag("vi"))
}

/**
 * Avatar URL source, first non-blank wins (D7):
 * `profiles.avatar_url` → `user_metadata.avatar_url` → `user_metadata.picture` (Google).
 */
fun resolveAvatarUrl(
    profileAvatarUrl: String?,
    metadataAvatarUrl: String?,
    metadataPicture: String?,
): String? =
    listOf(profileAvatarUrl, metadataAvatarUrl, metadataPicture)
        .firstOrNull { !it.isNullOrBlank() }
        ?.trim()

private fun firstCodePoint(value: String): String {
    val codePoint = value.codePoints().findFirst().orElse(-1)
    return if (codePoint < 0) "" else String(Character.toChars(codePoint))
}
