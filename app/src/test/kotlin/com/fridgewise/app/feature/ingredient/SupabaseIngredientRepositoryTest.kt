package com.fridgewise.app.feature.ingredient

import com.fridgewise.app.R
import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.testsupport.SupabaseTestClient
import com.fridgewise.app.testsupport.SupabaseTestClient.json
import io.github.jan.supabase.auth.auth
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseIngredientRepositoryTest {
    @Test
    fun legacyAssetSelectsLocalArtworkAndRejectsOtherPaths() {
        val legacy = IngredientRow("i1", "Cà chua", "Rau củ", "/assets/rau.webp", "g").toDomain()
        assertNull(legacy.imageUrl)
        assertEquals("rau", legacy.imageAsset)
        assertEquals(R.drawable.cat_recipe_tomato, legacy.localArtwork())
        assertEquals(R.drawable.cat_recipe_beef, legacy.copy(name = "Bắp bò", imageAsset = "thit_bo").localArtwork())
        val invalid = IngredientRow("i1", "Đậu", "Rau củ", "/assets/../rau.webp", "g").toDomain()
        assertNull(invalid.imageAsset)
        assertEquals(R.drawable.ic_recipe_ingredients, invalid.localArtwork())
    }

    @Test
    fun searchMapsDataAndUsesVietnameseNameOrApprovedAlias() =
        runTest {
            withRepository { request ->
                assertEquals("/rest/v1/ingredients", request.url.encodedPath)
                assertEquals("Bearer fake-access-token", request.headers["Authorization"])
                assertEquals("eq.true", request.url.parameters["is_active"])
                assertEquals("eq.true", request.url.parameters["matched.is_approved"])
                assertEquals("ilike.%dau%", request.url.parameters["matched.search_text"])
                assertEquals("(search_text.ilike.%dau%,matched.not.is.null)", request.url.parameters["or"])
                assertEquals("60", request.url.parameters["offset"])
                assertEquals("31", request.url.parameters["limit"])
                Response("""[$ingredientJson]""")
            }.use { fixture ->
                val page = fixture.repository.search(" ĐẬU ", 60)
                val expected = CatalogIngredient("i1", "Đậu", "Rau củ", IMAGE_URL, "g")
                assertEquals(expected, page.items.single())
                assertFalse(page.hasMore)
            }
        }

    @Test
    fun detailReturnsBaseAndSuggestedUnitsAndFallsBackOnInvalidImage() =
        runTest {
            withRepository { request ->
                when (request.url.encodedPath) {
                    "/rest/v1/ingredients" -> {
                        Response("""[${ingredientJson.replace(IMAGE_URL, "invalid")}]""")
                    }

                    "/rest/v1/unit_conversions" -> {
                        assertEquals("eq.g", request.url.parameters["to_base_unit"])
                        assertEquals("(ingredient_id.eq.i1,ingredient_id.is.null)", request.url.parameters["or"])
                        Response("""[{"from_unit":"g"},{"from_unit":"kg"},{"from_unit":"Kg","ingredient_id":"i1"}]""")
                    }

                    else -> {
                        error("Unexpected path")
                    }
                }
            }.use { fixture ->
                val result = fixture.repository.getIngredient("i1")
                assertNull(result.ingredient.imageUrl)
                assertEquals(listOf("g", "Kg"), result.units)
                assertEquals(listOf("ml", "M", "m"), suggestedUnits("ml", listOf(UnitRow("M"), UnitRow("m"))))
            }
        }

    @Test
    fun relatedRecipesFilterByIngredientIdAndEmptyListIsValid() =
        runTest {
            withRepository { request ->
                assertEquals("/rest/v1/recipes", request.url.encodedPath)
                assertEquals("eq.i1", request.url.parameters["recipe_ingredients.ingredient_id"])
                assertTrue(
                    request.url.parameters["select"]
                        .orEmpty()
                        .contains("recipe_ingredients!inner()"),
                )
                Response("[]")
            }.use { fixture ->
                assertEquals(CatalogPage<RelatedRecipe>(emptyList(), false), fixture.repository.relatedRecipes("i1", 0))
            }
        }

    @Test
    fun creationUsesRpcAndKeepsServerAuthorizationError() =
        runTest {
            var requests = 0
            withRepository { request ->
                assertEquals(HttpMethod.Post, request.method)
                assertEquals("/rest/v1/rpc/add_manual_food", request.url.encodedPath)
                val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
                assertEquals("key-1", body.getValue("p_idempotency_key").jsonPrimitive.content)
                assertEquals("f1", body.getValue("p_fridge_id").jsonPrimitive.content)
                val payload = body.getValue("p_payload").jsonObject
                assertEquals("i1", payload.getValue("ingredient_id").jsonPrimitive.content)
                assertEquals("2.5", payload.getValue("qty_display").jsonPrimitive.content)
                assertEquals("g", payload.getValue("unit_display").jsonPrimitive.content)
                assertFalse(payload.containsKey("location"))
                if (++requests == 1) {
                    Response("""{"food_id":"new-food"}""")
                } else {
                    Response(
                        """{"code":"P0001","message":"FORBIDDEN","details":null,"hint":null}""",
                        HttpStatusCode.BadRequest,
                    )
                }
            }.use { fixture ->
                val draft = IngredientFoodDraft("f1", "i1", "Đậu", "2.5".toBigDecimal(), "g")
                assertEquals("new-food", fixture.repository.addFood(draft, "key-1"))
                val error = runCatching { fixture.repository.addFood(draft, "key-1") }.exceptionOrNull()
                assertTrue(error is FoodError.Forbidden)
            }
        }

    @Test
    fun signedOutSessionDoesNotSendRequest() =
        runTest {
            withRepository(signedIn = false) { error("No request expected") }.use { fixture ->
                val error = runCatching { fixture.repository.search("dau", 0) }.exceptionOrNull()
                assertTrue(error is FoodError.Unauthorized)
            }
        }

    private suspend fun withRepository(
        signedIn: Boolean = true,
        handle: suspend (HttpRequestData) -> Response,
    ): Fixture {
        val client = SupabaseTestClient.create { request -> handle(request).let { json(it.body, it.status) } }
        if (signedIn) client.auth.importSession(SupabaseTestClient.session(), autoRefresh = false)
        return Fixture(SupabaseIngredientRepository(SupabaseClientProvider(client))) { client.close() }
    }

    private data class Response(
        val body: String,
        val status: HttpStatusCode = HttpStatusCode.OK,
    )

    private class Fixture(
        val repository: IngredientRepository,
        val cleanup: suspend () -> Unit,
    ) {
        suspend fun use(block: suspend (Fixture) -> Unit) {
            try {
                block(this)
            } finally {
                cleanup()
            }
        }
    }

    private companion object {
        const val IMAGE_URL = "https://example.invalid/dau.png"
        val ingredientJson =
            """
            {"id":"i1","name":"Đậu","category":"Rau củ","image_url":"$IMAGE_URL","base_unit":"g"}
            """.trimIndent()
    }
}
