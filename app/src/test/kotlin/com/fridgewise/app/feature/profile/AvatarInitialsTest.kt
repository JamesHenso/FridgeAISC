package com.fridgewise.app.feature.profile

import com.fridgewise.app.feature.profile.domain.avatarInitials
import com.fridgewise.app.feature.profile.domain.resolveAvatarUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** T9: `avatarInitials` + `resolveAvatarUrl` (contract §7, D7). */
class AvatarInitialsTest {
    @Test
    fun `two or more name words give first and last initials`() {
        assertEquals("ĐH", avatarInitials("Đặng Quang Huy", "huy@x.com"))
    }

    @Test
    fun `extra whitespace still resolves to two initials`() {
        assertEquals("ĐH", avatarInitials("  Đặng   Quang   Huy  ", "huy@x.com"))
    }

    @Test
    fun `single word gives one uppercased initial`() {
        assertEquals("H", avatarInitials("huy", "huy@x.com"))
    }

    @Test
    fun `one letter word gives one letter`() {
        assertEquals("A", avatarInitials("a", "a@x.com"))
    }

    @Test
    fun `blank name falls back to email local part`() {
        assertEquals("Q", avatarInitials("   ", "quang@x.com"))
        assertEquals("Q", avatarInitials("", "quang@x.com"))
    }

    @Test
    fun `supplementary character is not split into a surrogate pair`() {
        // Emoji is a single code point (surrogate pair in UTF-16); initials must keep it whole.
        assertEquals("😀", avatarInitials("😀", "a@x.com"))
        assertEquals("😀H", avatarInitials("😀 Huy", "a@x.com"))
    }

    @Test
    fun `resolveAvatarUrl prefers the profiles row`() {
        assertEquals(
            "https://cdn/row.png",
            resolveAvatarUrl("https://cdn/row.png", "https://cdn/meta.png", "https://cdn/pic.png"),
        )
    }

    @Test
    fun `resolveAvatarUrl falls back to metadata avatar_url then picture`() {
        assertEquals(
            "https://cdn/meta.png",
            resolveAvatarUrl(null, "https://cdn/meta.png", "https://cdn/pic.png"),
        )
        assertEquals(
            "https://cdn/pic.png",
            resolveAvatarUrl(null, null, "https://cdn/pic.png"),
        )
    }

    @Test
    fun `resolveAvatarUrl treats blank strings as absent`() {
        assertEquals(
            "https://cdn/pic.png",
            resolveAvatarUrl("", "   ", "https://cdn/pic.png"),
        )
        assertNull(resolveAvatarUrl(null, "  ", null))
    }
}
