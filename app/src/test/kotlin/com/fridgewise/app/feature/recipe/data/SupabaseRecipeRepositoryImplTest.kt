package com.fridgewise.app.feature.recipe.data

import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.data.remote.AuthSessionProvider
import com.fridgewise.app.feature.recipe.data.model.RecipeAvailabilityDto
import com.fridgewise.app.feature.recipe.data.model.RecipeDetailsDto
import com.fridgewise.app.feature.recipe.data.model.RecipeIngredientAvailabilityDto
import com.fridgewise.app.feature.recipe.data.model.RecipeIngredientDto
import com.fridgewise.app.feature.recipe.data.model.RecipeSearchDto
import com.fridgewise.app.feature.recipe.data.remote.RecipeRemoteDataSource
import com.fridgewise.app.feature.recipe.data.remote.RecipeRemotePage
import com.fridgewise.app.feature.recipe.data.remote.SupabaseRecipeRemoteDataSource
import com.fridgewise.app.feature.recipe.domain.model.FavoriteError
import com.fridgewise.app.feature.recipe.domain.model.FavoriteException
import com.fridgewise.app.feature.recipe.domain.model.IngredientAvailability
import com.fridgewise.app.feature.recipe.domain.model.RecipeAvailability
import com.fridgewise.app.feature.recipe.domain.model.RecipeDetailError
import com.fridgewise.app.feature.recipe.domain.model.RecipeDetailException
import com.fridgewise.app.testsupport.SupabaseTestClient
import com.fridgewise.app.testsupport.SupabaseTestClient.json
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SupabaseRecipeRepositoryImplTest {
    @Test
    fun `normalizes Vietnamese query and maps Supabase rows to domain page`() =
        runTest {
            val dataSource = RecordingRecipeRemoteDataSource()
            val repository = SupabaseRecipeRepositoryImpl(dataSource)

            val result = repository.search("  Gà   nướng  ", "Nướng", page = 2, limit = 10)

            assertEquals("ga nuong", dataSource.normalizedQuery)
            assertEquals("Nướng", dataSource.cookingMethod)
            assertEquals(10L, dataSource.offset)
            assertEquals(10, dataSource.limit)
            assertEquals(2, result.page)
            assertEquals(3, result.totalPages)
            assertEquals(listOf("Gà", "Mật ong"), result.data.single().ingredients)
            assertEquals(listOf("Ướp gà", "Nướng chín"), result.data.single().instructions)
            assertEquals(45, result.data.single().cookingTimeMinutes)
        }

    @Test
    fun `forwards category filter and maps video and category fields`() =
        runTest {
            val dataSource = RecordingRecipeRemoteDataSource()
            val repository = SupabaseRecipeRepositoryImpl(dataSource)

            val result =
                repository.search(
                    query = "mực",
                    cookingMethod = "Nướng",
                    category = "Mực/Bạch tuộc",
                    page = 1,
                    limit = 10,
                )

            assertEquals("Mực/Bạch tuộc", dataSource.category)
            assertEquals("Thịt gà", result.data.single().category)
            assertEquals("yt123", result.data.single().videoId)
            assertEquals("https://youtube.com/watch?v=yt123", result.data.single().videoUrl)
        }

    @Test
    fun `getRecipeDetail maps details, preparation, servingText, instructions objects, and sorted ingredients`() =
        runTest {
            val dataSource = RecordingRecipeRemoteDataSource()
            val repository = SupabaseRecipeRepositoryImpl(dataSource)

            val recipe = repository.getRecipeDetail("recipe-id")

            assertEquals("recipe-id", recipe.id)
            assertEquals("Thịt gà", recipe.category)
            assertEquals("Rửa sạch gà với muối.", recipe.preparation)
            assertEquals("Dùng nóng với cơm trắng.", recipe.servingText)
            assertEquals(listOf("Bước một", "Bước hai"), recipe.instructions)
            assertEquals(listOf("Gà ta", "Muối"), recipe.ingredientItems.map { it.name })
            assertEquals("500 g", recipe.ingredientItems[0].formattedQuantity())
            assertEquals(null, recipe.ingredientItems[1].formattedQuantity())
        }

    @Test
    fun `getRecipeDetail throws NotFound when recipe is missing`() =
        runTest {
            val dataSource = RecordingRecipeRemoteDataSource(detailDto = null)
            val repository = SupabaseRecipeRepositoryImpl(dataSource)

            val exception =
                runCatching { repository.getRecipeDetail("missing-id") }.exceptionOrNull()

            val detailException = exception as? RecipeDetailException
            assertEquals(RecipeDetailError.NotFound, detailException?.error)
        }

    @Test
    fun `isFavorite and setFavorite use current user id`() =
        runTest {
            val dataSource = RecordingRecipeRemoteDataSource()
            val authProvider = FakeAuthSessionProvider(userId = "user-123")
            val repository = SupabaseRecipeRepositoryImpl(dataSource, authProvider)
            val recipeId = "f1800000-0000-4000-8000-000000000101"

            assertFalse(repository.isFavorite(recipeId))

            repository.setFavorite(recipeId, favorite = true)
            assertEquals(listOf("add:user-123:$recipeId"), dataSource.favoriteActions)
            assertTrue(repository.isFavorite(recipeId))

            repository.setFavorite(recipeId, favorite = false)
            assertEquals(listOf("add:user-123:$recipeId", "remove:user-123:$recipeId"), dataSource.favoriteActions)
            assertFalse(repository.isFavorite(recipeId))
        }

    @Test
    fun `setFavorite throws when user is not signed in`() =
        runTest {
            val dataSource = RecordingRecipeRemoteDataSource()
            val repository = SupabaseRecipeRepositoryImpl(dataSource, FakeAuthSessionProvider(userId = null))

            val error = runCatching { repository.setFavorite("recipe-id", favorite = true) }.exceptionOrNull()
            assertEquals(FavoriteError.Unauthenticated, (error as FavoriteException).error)
            assertTrue(dataSource.favoriteActions.isEmpty())
        }

    @Test
    fun `invalid recipe id is rejected before write`() =
        runTest {
            val dataSource = RecordingRecipeRemoteDataSource()
            val repository = SupabaseRecipeRepositoryImpl(dataSource, FakeAuthSessionProvider(userId = "user-123"))
            val error = runCatching { repository.setFavorite("recipe-id", favorite = true) }.exceptionOrNull()
            assertEquals(FavoriteError.Validation, (error as FavoriteException).error)
            assertTrue(dataSource.favoriteActions.isEmpty())
        }

    @Test
    fun `getRecipeAvailability maps matched payload and forwards servings`() =
        runTest {
            val dataSource = RecordingRecipeRemoteDataSource()
            val repository = SupabaseRecipeRepositoryImpl(dataSource)

            val result = repository.getRecipeAvailability("recipe-id", servings = 4)

            assertEquals("recipe-id", dataSource.availabilityRecipeId)
            assertEquals(4, dataSource.availabilityServings)
            val matched = result as RecipeAvailability.Matched
            assertEquals("fridge-1", matched.fridgeId)
            assertEquals(4, matched.servings)
            assertTrue(matched.servingsScalable)
            assertEquals(2, matched.items.size)
            assertEquals(IngredientAvailability.INSUFFICIENT, matched.items[1].availability)
            assertEquals(150.0, matched.items[1].missingQtyBase)
        }

    @Test
    fun `getRecipeAvailability maps NO_ACTIVE_FRIDGE`() =
        runTest {
            val dataSource =
                RecordingRecipeRemoteDataSource(
                    availabilityDto =
                        RecipeAvailabilityDto(
                            recipeId = "recipe-id",
                            fridgeStatus = RecipeAvailabilityDto.FRIDGE_STATUS_NO_ACTIVE,
                            fridgeId = null,
                            evaluatedOn = "2026-11-30",
                            baseServings = null,
                            servings = null,
                            servingsScalable = false,
                        ),
                )
            val repository = SupabaseRecipeRepositoryImpl(dataSource)

            val result = repository.getRecipeAvailability("recipe-id", servings = null)

            val noFridge = result as RecipeAvailability.NoActiveFridge
            assertNull(noFridge.baseServings)
            assertFalse(noFridge.servingsScalable)
        }

    @Test
    fun `getRecipeAvailability maps IOException to Network`() =
        runTest {
            val dataSource =
                RecordingRecipeRemoteDataSource(availabilityError = IOException("offline"))
            val repository = SupabaseRecipeRepositoryImpl(dataSource)

            val exception =
                runCatching { repository.getRecipeAvailability("recipe-id", null) }.exceptionOrNull()

            assertEquals(RecipeDetailError.Network, (exception as? RecipeDetailException)?.error)
        }

    private fun rpcBackedRepository(
        respond: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): SupabaseRecipeRepositoryImpl {
        val client = SupabaseTestClient.create(respond)
        val remote = SupabaseRecipeRemoteDataSource(SupabaseClientProvider(client))
        return SupabaseRecipeRepositoryImpl(remote)
    }

    private suspend fun availabilityError(
        respond: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): RecipeDetailError? {
        val repository = rpcBackedRepository(respond)
        val exception =
            runCatching { repository.getRecipeAvailability("recipe-id", null) }.exceptionOrNull()
        return (exception as? RecipeDetailException)?.error
    }

    @Test
    fun `getRecipeAvailability maps RECIPE_NOT_FOUND to NotFound`() =
        runTest {
            val error =
                availabilityError {
                    json(
                        """{"code":"P0001","details":null,"hint":null,"message":"RECIPE_NOT_FOUND"}""",
                        HttpStatusCode.BadRequest,
                    )
                }
            assertEquals(RecipeDetailError.NotFound, error)
        }

    @Test
    fun `getRecipeAvailability maps INVALID_SERVINGS to InvalidServings`() =
        runTest {
            val error =
                availabilityError {
                    json(
                        """{"code":"P0001","details":null,"hint":null,"message":"INVALID_SERVINGS"}""",
                        HttpStatusCode.BadRequest,
                    )
                }
            assertEquals(RecipeDetailError.InvalidServings, error)
        }

    @Test
    fun `getRecipeAvailability maps UNAUTHORIZED and PGRST301 to Unauthorized`() =
        runTest {
            assertEquals(
                RecipeDetailError.Unauthorized,
                availabilityError {
                    json(
                        """{"code":"P0001","details":null,"hint":null,"message":"UNAUTHORIZED"}""",
                        HttpStatusCode.BadRequest,
                    )
                },
            )
            assertEquals(
                RecipeDetailError.Unauthorized,
                availabilityError {
                    json(
                        """{"code":"PGRST301","details":null,"hint":null,"message":"JWT expired"}""",
                        HttpStatusCode.Unauthorized,
                    )
                },
            )
        }

    @Test
    fun `getRecipeAvailability maps unrecognized RPC failures to Unknown`() =
        runTest {
            val error =
                availabilityError {
                    json(
                        """{"code":"P0001","details":null,"hint":null,"message":"FORBIDDEN"}""",
                        HttpStatusCode.BadRequest,
                    )
                }
            assertEquals(RecipeDetailError.Unknown, error)
        }

    @Test
    fun `getRecipeAvailability decodes the real RPC response body`() =
        runTest {
            val repository =
                rpcBackedRepository {
                    json(com.fridgewise.app.feature.recipe.RecipeAvailabilityFixtures.MATCHED_JSON)
                }

            val result = repository.getRecipeAvailability("recipe-id", servings = 4)

            val matched = result as RecipeAvailability.Matched
            assertEquals(4, matched.items.size)
            assertEquals(IngredientAvailability.MISSING, matched.items[3].availability)
        }

    private class FakeAuthSessionProvider(
        private val userId: String?,
    ) : AuthSessionProvider {
        override fun currentAccessToken(): String? = "token"

        override fun currentUserId(): String? = userId
    }

    private class RecordingRecipeRemoteDataSource(
        private val detailDto: RecipeSearchDto? = defaultDetailDto(),
        private val availabilityDto: RecipeAvailabilityDto = defaultAvailabilityDto(),
        private val availabilityError: Exception? = null,
    ) : RecipeRemoteDataSource {
        var normalizedQuery: String? = null
        var cookingMethod: String? = null
        var category: String? = null
        var offset: Long? = null
        var limit: Int? = null
        var availabilityRecipeId: String? = null
        var availabilityServings: Int? = null
        val favoriteActions = mutableListOf<String>()
        private val favorites = mutableSetOf<Pair<String, String>>()

        override suspend fun search(
            normalizedQuery: String,
            cookingMethod: String?,
            offset: Long,
            limit: Int,
        ): RecipeRemotePage = search(normalizedQuery, cookingMethod, null, offset, limit)

        override suspend fun search(
            normalizedQuery: String,
            cookingMethod: String?,
            category: String?,
            offset: Long,
            limit: Int,
        ): RecipeRemotePage {
            this.normalizedQuery = normalizedQuery
            this.cookingMethod = cookingMethod
            this.category = category
            this.offset = offset
            this.limit = limit
            return RecipeRemotePage(
                recipes =
                    listOf(
                        RecipeSearchDto(
                            id = "recipe-id",
                            name = "Gà nướng mật ong",
                            category = "Thịt gà",
                            cookingMethod = "Nướng",
                            videoId = "yt123",
                            details =
                                RecipeDetailsDto(
                                    cookingTimeMinutes = 45,
                                    videoUrl = "https://youtube.com/watch?v=yt123",
                                    instructions =
                                        JsonArray(
                                            listOf(
                                                JsonPrimitive("Ướp gà"),
                                                JsonPrimitive("Nướng chín"),
                                            ),
                                        ),
                                ),
                            ingredientRows =
                                listOf(
                                    RecipeIngredientDto("Mật ong", sortOrder = 2),
                                    RecipeIngredientDto("Gà", sortOrder = 1),
                                ),
                        ),
                    ),
                total = 21,
            )
        }

        override suspend fun getRecipeDetail(recipeId: String): RecipeSearchDto? = detailDto

        override suspend fun getRecipeAvailability(
            recipeId: String,
            servings: Int?,
        ): RecipeAvailabilityDto {
            availabilityRecipeId = recipeId
            availabilityServings = servings
            availabilityError?.let { throw it }
            return availabilityDto
        }

        override suspend fun isFavorite(
            userId: String,
            recipeId: String,
        ): Boolean = (userId to recipeId) in favorites

        override suspend fun addFavorite(
            userId: String,
            recipeId: String,
        ) {
            favoriteActions += "add:$userId:$recipeId"
            favorites += userId to recipeId
        }

        override suspend fun removeFavorite(
            userId: String,
            recipeId: String,
        ) {
            favoriteActions += "remove:$userId:$recipeId"
            favorites -= userId to recipeId
        }

        companion object {
            fun defaultAvailabilityDto() =
                RecipeAvailabilityDto(
                    recipeId = "recipe-id",
                    fridgeStatus = "OK",
                    fridgeId = "fridge-1",
                    evaluatedOn = "2026-11-30",
                    baseServings = 2,
                    servings = 4,
                    servingsScalable = true,
                    items =
                        listOf(
                            RecipeIngredientAvailabilityDto(
                                recipeIngredientId = "ri-1",
                                ingredientId = "ing-1",
                                availability = "AVAILABLE",
                                requiredQtyBase = 300.0,
                                availableQtyBase = 300.0,
                                missingQtyBase = 0.0,
                                baseUnit = "g",
                            ),
                            RecipeIngredientAvailabilityDto(
                                recipeIngredientId = "ri-2",
                                ingredientId = "ing-2",
                                availability = "INSUFFICIENT",
                                requiredQtyBase = 450.0,
                                availableQtyBase = 300.0,
                                missingQtyBase = 150.0,
                                baseUnit = "g",
                            ),
                        ),
                )

            fun defaultDetailDto() =
                RecipeSearchDto(
                    id = "recipe-id",
                    name = "Gà nướng mật ong",
                    category = "Thịt gà",
                    cookingMethod = "Nướng",
                    videoId = "yt123",
                    details =
                        RecipeDetailsDto(
                            servings = 4,
                            cookingTimeMinutes = 45,
                            difficulty = "Dễ",
                            videoUrl = "https://youtube.com/watch?v=yt123",
                            preparation = "Rửa sạch gà với muối.",
                            servingText = "Dùng nóng với cơm trắng.",
                            instructions =
                                JsonArray(
                                    listOf(
                                        JsonObject(
                                            mapOf("step" to JsonPrimitive(1), "text" to JsonPrimitive("Bước một")),
                                        ),
                                        JsonObject(
                                            mapOf("step" to JsonPrimitive(2), "text" to JsonPrimitive("Bước hai")),
                                        ),
                                    ),
                                ),
                        ),
                    ingredientRows =
                        listOf(
                            RecipeIngredientDto(
                                name = "Muối",
                                sortOrder = 2,
                                id = "ing-2",
                                quantityText = null,
                                unitText = null,
                                isEstimate = true,
                            ),
                            RecipeIngredientDto(
                                name = "Gà ta",
                                sortOrder = 1,
                                id = "ing-1",
                                quantityText = "500",
                                unitText = "g",
                                isEstimate = false,
                            ),
                        ),
                )
        }
    }
}
