package com.fridgewise.app.feature.recipe.categories

import com.fridgewise.app.feature.recipe.domain.model.MethodCount
import com.fridgewise.app.feature.recipe.domain.model.RecipeFacet
import com.fridgewise.app.feature.recipe.domain.usecase.GetRecipeCategoriesUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** C1–C7 in docs/contracts/F20_RECIPE_CATEGORIES.md §7.2. */
class GetRecipeCategoriesUseCaseTest {
    private val categories = GetRecipeCategoriesUseCase.group(FACETS)

    @Test
    fun `C1 groups and orders by recipe count`() {
        assertEquals(
            listOf("Thịt gà" to 3, "Mực/Bạch tuộc" to 2, "Cá" to 1),
            categories.map { it.name to it.recipeCount },
        )
    }

    @Test
    fun `C2 trims category before grouping`() {
        assertEquals(2, categories.first { it.name == "Mực/Bạch tuộc" }.recipeCount)
    }

    @Test
    fun `C3 cover is the first recipe by Vietnamese name that has an image`() {
        assertEquals("https://img/canh-ga.jpg", categories.first { it.name == "Thịt gà" }.coverImageUrl)
    }

    @Test
    fun `C4 cover is null when no recipe has an image`() {
        val result = GetRecipeCategoriesUseCase.group(listOf(RecipeFacet("Rau luộc", "Các loại rau", "Luộc", " ")))
        assertNull(result.single().coverImageUrl)
    }

    @Test
    fun `C5 methods sorted by count then name`() {
        assertEquals(
            listOf(MethodCount("Chiên", 1), MethodCount("Món xào", 1), MethodCount("Nướng", 1)),
            categories.first { it.name == "Thịt gà" }.methods,
        )
        val twoNuong =
            GetRecipeCategoriesUseCase.group(FACETS + RecipeFacet("Gà nướng mật ong", "Thịt gà", "Nướng", null))
        assertEquals(MethodCount("Nướng", 2), twoNuong.first().methods.first())
    }

    @Test
    fun `C6 ties on count are ordered by Vietnamese collation`() {
        val result =
            GetRecipeCategoriesUseCase.group(
                listOf(
                    RecipeFacet("Củ cải kho", "Củ quả", "Kho", null),
                    RecipeFacet("Cà chua nhồi", "Cà chua", "Hấp/Tiềm", null),
                ),
            )
        assertEquals(listOf("Cà chua", "Củ quả"), result.map { it.name })
    }

    @Test
    fun `C7 empty input gives no categories`() =
        runTest {
            val useCase = GetRecipeCategoriesUseCase(FakeRecipeCatalogRepository(facets = { emptyList() }))
            assertEquals(emptyList<Any>(), useCase())
        }
}
