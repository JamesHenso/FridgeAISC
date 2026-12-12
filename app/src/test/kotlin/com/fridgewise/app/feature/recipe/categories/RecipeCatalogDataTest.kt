package com.fridgewise.app.feature.recipe.categories

import com.fridgewise.app.feature.recipe.data.RecipeCatalogRepositoryImpl
import com.fridgewise.app.feature.recipe.data.model.RecipeFacetDto
import com.fridgewise.app.feature.recipe.data.model.RecipeSearchDto
import com.fridgewise.app.feature.recipe.data.remote.RecipeCatalogRemoteDataSource
import com.fridgewise.app.feature.recipe.data.remote.RecipeRemotePage
import com.fridgewise.app.feature.recipe.domain.model.MethodCount
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogError
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogException
import com.fridgewise.app.feature.recipe.domain.model.RecipeFacet
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/** R1–R3 (§7.5) and route encoding (E6). */
class RecipeCatalogDataTest {
    @Test
    fun `R1 facet dto decodes real PostgREST json including null image`() {
        val json =
            """[{"name":"Mực hấp gừng","category":"Mực/Bạch tuộc","method":"Hấp/Tiềm","image_url":null}]"""
        val rows = Json.decodeFromString<List<RecipeFacetDto>>(json).map(RecipeFacetDto::toDomain)
        assertEquals(listOf(RecipeFacet("Mực hấp gừng", "Mực/Bạch tuộc", "Hấp/Tiềm", null)), rows)
    }

    private class RecordingRemote(
        private val failure: Exception? = null,
    ) : RecipeCatalogRemoteDataSource {
        var lastCall: List<Any?>? = null

        override suspend fun getFacets(): List<RecipeFacetDto> = failure?.let { throw it } ?: emptyList()

        override suspend fun getByCategory(
            category: String,
            method: String?,
            offset: Long,
            limit: Int,
        ): RecipeRemotePage {
            failure?.let { throw it }
            lastCall = listOf(category, method, offset, limit)
            return RecipeRemotePage(listOf(RecipeSearchDto(id = "1", name = "Gà chiên")), total = 41)
        }
    }

    @Test
    fun `R2 repository forwards filters and computes paging`() =
        runTest {
            val remote = RecordingRemote()
            val page =
                RecipeCatalogRepositoryImpl(
                    remote,
                ).getRecipesByCategory("Thịt gà", "Chiên", offset = 20, limit = 20)

            assertEquals(listOf("Thịt gà", "Chiên", 20L, 20), remote.lastCall)
            assertEquals(2, page.page)
            assertEquals(3, page.totalPages)
            assertEquals("Gà chiên", page.data.single().name)
        }

    @Test
    fun `R3 io failures map to Network and others to Unknown`() =
        runTest {
            suspend fun errorOf(exception: Exception): RecipeCatalogError {
                try {
                    RecipeCatalogRepositoryImpl(RecordingRemote(exception)).getCatalogFacets()
                } catch (mapped: RecipeCatalogException) {
                    return mapped.error
                }
                fail("expected RecipeCatalogException")
                error("unreachable")
            }
            assertEquals(RecipeCatalogError.Network, errorOf(IOException("offline")))
            assertEquals(RecipeCatalogError.Unknown, errorOf(IllegalStateException("boom")))
        }

    @Test
    fun `E6 method counts survive route encoding including slashes`() {
        val methods = listOf(MethodCount("Hấp/Tiềm", 20), MethodCount("Quay/Rôti", 3))
        val encoded = CategoryRecipesDestination.encodeMethods(methods)
        assertEquals(methods, CategoryRecipesDestination.decodeMethods(encoded))
        assertEquals(emptyList<MethodCount>(), CategoryRecipesDestination.decodeMethods(null))
    }
}
