package com.fridgewise.app.feature.recipe

import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeCookingMethods
import com.fridgewise.app.feature.recipe.domain.repository.RecipePage
import com.fridgewise.app.feature.recipe.domain.repository.RecipeRepository
import com.fridgewise.app.feature.recipe.domain.usecase.SearchRecipesUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchRecipesUseCaseTest {
    @Test
    fun `normalizes query page and limit`() =
        runTest {
            var capturedQuery: String? = null
            var capturedMethod: String? = null
            var capturedPage: Int? = null
            var capturedLimit: Int? = null
            val repository =
                object : RecipeRepository {
                    override suspend fun search(
                        query: String,
                        cookingMethod: String?,
                        page: Int,
                        limit: Int,
                    ): RecipePage {
                        capturedQuery = query
                        capturedMethod = cookingMethod
                        capturedPage = page
                        capturedLimit = limit
                        return RecipePage(emptyList(), page, limit, 0, 1)
                    }
                }

            val result =
                SearchRecipesUseCase(repository)(
                    query = "  gà   ",
                    cookingMethod = " ",
                    page = 0,
                    limit = 100,
                )

            assertEquals("gà", capturedQuery)
            assertNull(capturedMethod)
            assertEquals(1, capturedPage)
            assertEquals(50, capturedLimit)
            assertEquals(0, result.total)
        }

    @Test
    fun `normalizes all filter to no filter`() =
        runTest {
            var capturedMethod: String? = "not-called"
            val repository =
                object : RecipeRepository {
                    override suspend fun search(
                        query: String,
                        cookingMethod: String?,
                        page: Int,
                        limit: Int,
                    ): RecipePage {
                        capturedMethod = cookingMethod
                        return RecipePage(emptyList(), page, limit, 0, 1)
                    }
                }

            SearchRecipesUseCase(repository)(
                query = "",
                cookingMethod = " ${RecipeCookingMethods.ALL} ",
                page = 1,
                limit = 10,
            )

            assertNull(capturedMethod)
        }

    @Test
    fun `returns repository page`() =
        runTest {
            val recipe = Recipe(id = "1", name = "Gà nướng")
            val repository =
                object : RecipeRepository {
                    override suspend fun search(
                        query: String,
                        cookingMethod: String?,
                        page: Int,
                        limit: Int,
                    ): RecipePage = RecipePage(listOf(recipe), page, limit, 1, 1)
                }

            val result =
                SearchRecipesUseCase(repository)(
                    query = "",
                    cookingMethod = null,
                    page = 1,
                    limit = 10,
                )

            assertEquals(listOf(recipe), result.data)
        }

    @Test
    fun `trims category and forwards non-blank category to repository`() =
        runTest {
            var capturedCategory: String? = null
            val repository =
                object : RecipeRepository {
                    override suspend fun search(
                        query: String,
                        cookingMethod: String?,
                        page: Int,
                        limit: Int,
                    ): RecipePage = RecipePage(emptyList(), page, limit, 0, 1)

                    override suspend fun search(
                        query: String,
                        cookingMethod: String?,
                        category: String?,
                        page: Int,
                        limit: Int,
                    ): RecipePage {
                        capturedCategory = category
                        return RecipePage(emptyList(), page, limit, 0, 1)
                    }
                }

            SearchRecipesUseCase(repository)(
                query = "",
                cookingMethod = null,
                page = 1,
                limit = 10,
                category = "  Thịt gà  ",
            )

            assertEquals("Thịt gà", capturedCategory)
        }

    @Test
    fun `treats blank category as null filter`() =
        runTest {
            var fourArgCalled = false
            val repository =
                object : RecipeRepository {
                    override suspend fun search(
                        query: String,
                        cookingMethod: String?,
                        page: Int,
                        limit: Int,
                    ): RecipePage {
                        fourArgCalled = true
                        return RecipePage(emptyList(), page, limit, 0, 1)
                    }
                }

            SearchRecipesUseCase(repository)(
                query = "",
                cookingMethod = null,
                page = 1,
                limit = 10,
                category = "   ",
            )

            assertEquals(true, fourArgCalled)
        }
}
