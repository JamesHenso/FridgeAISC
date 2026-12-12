package com.fridgewise.app.feature.recipe

import com.fridgewise.app.feature.recipe.data.RecipeSearchNormalizer
import com.fridgewise.app.feature.recipe.data.remote.filterSearchText
import io.github.jan.supabase.postgrest.query.filter.PostgrestFilterBuilder
import org.junit.Assert.assertEquals
import org.junit.Test

class RecipeSearchFilterTest {
    @Test
    fun `method text search matches catalog rows even when search text only contains the name`() {
        val filters = PostgrestFilterBuilder({ it.name })
        filters.filterSearchText(RecipeSearchNormalizer.normalize(" HẤP/TIỀM "))
        filters.eq("category", "Thịt gà")
        filters.eq("method", "Hấp/Tiềm")

        assertEquals(
            mapOf(
                "or" to listOf("(search_text.ilike.%hap/tiem%,method.in.(Hấp/Tiềm))"),
                "category" to listOf("eq.Thịt gà"),
                "method" to listOf("eq.Hấp/Tiềm"),
            ),
            filters.params,
        )
    }

    @Test
    fun `recipe name and literal wildcard use search text while blank query adds no filter`() {
        val filters = PostgrestFilterBuilder({ it.name })
        filters.filterSearchText(" ")
        assertEquals(emptyMap<String, List<String>>(), filters.params)

        filters.filterSearchText("banh_it")
        assertEquals(mapOf("search_text" to listOf("ilike.%banh\\_it%")), filters.params)
    }
}
