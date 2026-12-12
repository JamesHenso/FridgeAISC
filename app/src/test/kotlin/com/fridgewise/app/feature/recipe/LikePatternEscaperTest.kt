package com.fridgewise.app.feature.recipe

import com.fridgewise.app.feature.recipe.data.remote.LikePatternEscaper
import org.junit.Assert.assertEquals
import org.junit.Test

class LikePatternEscaperTest {
    @Test
    fun `escapes percent underscore and backslash`() {
        val slash = 92.toChar()
        val input = "%_" + slash
        val expected = "$slash%${slash}_${slash}$slash"

        assertEquals(expected, LikePatternEscaper.escape(input))
    }
}
