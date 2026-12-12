package com.fridgewise.app.feature.ingredient

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.fridgewise.app.R
import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.data.FridgeRepositoryImpl
import com.fridgewise.app.data.remote.SupabaseAuthSessionProvider
import com.fridgewise.app.di.NetworkModule
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in on a device already signed in to the configured Supabase project. */
class IngredientCatalogLiveTest {
    @Test
    fun readsCatalogUnitsAndRelatedRecipesWithoutWriting() {
        runBlocking {
            val repository = SupabaseIngredientRepository(liveProvider())
            val search = withTimeout(30_000) { repository.search("ca chua", 0) }
            val ingredient = search.items.firstOrNull { it.name.equals("Cà chua", ignoreCase = true) }
            assertNotNull("Expected Cà chua in the configured catalog", ingredient)
            val selected = requireNotNull(ingredient)
            val detail = withTimeout(30_000) { repository.getIngredient(selected.id) }
            assertEquals(selected, detail.ingredient)
            assertEquals(selected.baseUnit, detail.units.first())
            val recipes = withTimeout(30_000) { repository.relatedRecipes(selected.id, 0) }
            assertFalse("Expected at least one recipe for Cà chua", recipes.items.isEmpty())
            assertEquals(
                recipes.items.size,
                recipes.items
                    .map { it.id }
                    .distinct()
                    .size,
            )
            val empty = withTimeout(30_000) { repository.search("f21 zzq no match 90421", 0) }
            assertTrue(empty.items.isEmpty())
            val refreshed = withTimeout(30_000) { repository.search("Cà chua", 0) }
            assertEquals(search, refreshed)
            Log.i(
                EVIDENCE_TAG,
                "search=${search.items.size} selectedImage=${selected.imageUrl != null} units=${detail.units.size} " +
                    "relatedRecipes=${recipes.items.size} moreRecipes=${recipes.hasMore} empty=0 refresh=match",
            )
        }
    }

    @Test
    fun loadsAnIngredientImageFromTheLiveCatalog() {
        runBlocking {
            val provider = liveProvider()
            val repository = SupabaseIngredientRepository(provider)
            val ingredient =
                withTimeout(
                    30_000,
                ) { repository.search("ca chua", 0) }.items.single { it.name == "Cà chua" }
            val detail = withTimeout(30_000) { repository.getIngredient(ingredient.id) }
            assertEquals(ingredient, detail.ingredient)
            assertEquals("rau", ingredient.imageAsset)
            assertEquals(R.drawable.cat_recipe_tomato, ingredient.localArtwork())
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val request =
                ImageRequest
                    .Builder(
                        context,
                    ).data(ingredient.imageUrl ?: ingredient.localArtwork())
                    .size(128)
                    .build()
            assertTrue(
                "Expected Coil to decode the catalog illustration",
                context.imageLoader.execute(request) is SuccessResult,
            )
            val legacyKeys = linkedSetOf<String>()
            var start = 0L
            val columns = Columns.list("id", "name", "category", "image_url", "base_unit")
            do {
                val rows =
                    withTimeout(30_000) {
                        provider
                            .get()
                            .from("ingredients")
                            .select(columns) {
                                order("id", Order.ASCENDING)
                                range(start..start + 499L)
                                filter { eq("is_active", true) }
                            }.decodeList<IngredientRow>()
                    }
                rows.mapNotNullTo(legacyKeys) { it.toDomain().imageAsset }
                start += rows.size
            } while (rows.size == 500)
            Log.i(EVIDENCE_TAG, "catalogImageLoaded=true source=localWebP legacyKeys=${legacyKeys.sorted()}")
        }
    }

    @Test
    fun readsActiveFridgeFromBackendWithoutChangingSettings() {
        runBlocking {
            val provider = liveProvider()
            val json = NetworkModule.provideJson()
            val http = NetworkModule.provideOkHttpClient(SupabaseAuthSessionProvider(provider))
            val api = NetworkModule.provideFridgeApiService(NetworkModule.provideRetrofit(http, json))
            val repository = FridgeRepositoryImpl(api, json)
            val fridges = withTimeout(30_000) { repository.getFridges().getOrThrow() }
            val activeId = withTimeout(30_000) { repository.getActiveFridgeId().getOrThrow() }
            val active = fridges.firstOrNull { it.id == activeId }
            assertNotNull("Expected a visible active test fridge", active)
            Log.i(EVIDENCE_TAG, "accessibleFridges=${fridges.size} activeFridgeVerified=${active != null}")
        }
    }

    private suspend fun liveProvider(): SupabaseClientProvider {
        assumeTrue(
            "Run with -e f21Live true on a signed-in test device",
            InstrumentationRegistry.getArguments().getString("f21Live") == "true",
        )
        val provider = SupabaseClientProvider()
        val client = provider.get()
        val state = withTimeout(20_000) { client.auth.sessionStatus.first { it !is SessionStatus.Initializing } }
        assertTrue("Sign into FridgeWise before running the smoke test", state is SessionStatus.Authenticated)
        return provider
    }

    private companion object {
        const val EVIDENCE_TAG = "F21LiveSmoke"
    }
}
