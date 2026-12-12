package com.fridgewise.app.data.remote.dto

import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.model.FridgeRole
import com.fridgewise.app.domain.model.JoinFridgeStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class FridgeDtosTest {
    @Test
    fun `JoinFridgeResponseDto maps JOINED and ALREADY_MEMBER statuses`() {
        val joined =
            JoinFridgeResponseDto(
                status = "JOINED",
                fridgeId = "f-1",
                name = "Tủ gia đình",
                role = "EDITOR",
            ).toDomain()
        assertEquals(JoinFridgeStatus.JOINED, joined.status)
        assertEquals("f-1", joined.fridge.id)
        assertEquals("Tủ gia đình", joined.fridge.name)
        assertEquals(FridgeRole.EDITOR, joined.fridge.role)

        val alreadyMember =
            JoinFridgeResponseDto(
                status = "already_member",
                fridgeId = "f-2",
                name = "Tủ bếp chính",
                role = "OWNER",
            ).toDomain()
        assertEquals(JoinFridgeStatus.ALREADY_MEMBER, alreadyMember.status)
        assertEquals(FridgeRole.OWNER, alreadyMember.fridge.role)
    }

    @Test
    fun `JoinFridgeResponseDto throws FridgeError Unknown on unrecognized status`() {
        val invalidStatuses = listOf("", "UNKNOWN", "INVALID_OR_EXPIRED", "RATE_LIMITED")
        invalidStatuses.forEach { rawStatus ->
            val dto =
                JoinFridgeResponseDto(
                    status = rawStatus,
                    fridgeId = "f-1",
                    name = "Tủ gia đình",
                    role = "EDITOR",
                )
            assertThrows(FridgeError.Unknown::class.java) {
                dto.toDomain()
            }
        }
    }

    @Test
    fun `FridgeInviteCodeDto maps live code with parsed expiry`() {
        val domain =
            FridgeInviteCodeDto(
                fridgeId = "f-1",
                inviteCode = "ABCD2345",
                expiresAt = "2027-01-01T00:00:00Z",
                rotatedAt = "2026-12-25T00:00:00Z",
                isExpired = false,
            ).toDomain()

        assertEquals("f-1", domain.fridgeId)
        assertEquals("ABCD2345", domain.code)
        assertEquals(Instant.parse("2027-01-01T00:00:00Z"), domain.expiresAt)
        assertFalse(domain.isExpired)
    }

    @Test
    fun `FridgeInviteCodeDto nulls code and tolerates missing or bad timestamps`() {
        val expired =
            FridgeInviteCodeDto(
                fridgeId = "f-1",
                inviteCode = "OLDCODE1",
                expiresAt = "not-a-timestamp",
                isExpired = true,
            ).toDomain()

        assertNull(expired.code)
        assertNull(expired.expiresAt)
        assertTrue(expired.isExpired)

        val missing =
            FridgeInviteCodeDto(
                fridgeId = "f-1",
                inviteCode = null,
                expiresAt = null,
            ).toDomain()

        assertNull(missing.code)
        assertNull(missing.expiresAt)
        assertFalse(missing.isExpired)
    }
}
