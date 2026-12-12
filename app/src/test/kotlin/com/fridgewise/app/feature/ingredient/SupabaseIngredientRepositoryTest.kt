package com.fridgewise.app.feature.ingredient

import com.fridgewise.app.R
import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.testsupport.SupabaseTestClient
import com.fridgewise.app.testsupport.SupabaseTestClient.json
import io.github.jan.supabase.auth.auth
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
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
