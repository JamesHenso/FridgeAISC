package com.fridgewise.app.feature.ingredient

import android.util.Log
import com.fridgewise.app.BuildConfig
import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.feature.recipe.data.RecipeSearchNormalizer
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton

data class ResolvedIngredientImage(
    val imageUrl: String?,
    val imageAsset: String?,
    val category: String?,
)

interface IngredientImageLookup {
    suspend fun resolve(
        ingredientId: String? = null,
        names: List<String> = emptyList(),
    ): ResolvedIngredientImage?
}

object NoOpIngredientImageLookup : IngredientImageLookup {
    override suspend fun resolve(
        ingredientId: String?,
        names: List<String>,
    ): ResolvedIngredientImage? = null
}

/**
 * Loads and caches active rows from Supabase `ingredients` (paginated past the 1,000-row PostgREST
 * default limit) so Food Detail, Inventory, Recipe Detail, and Scan screens can resolve every
 * ingredient's `image_url` even when a row was not linked by `ingredient_id` or the backend payload
 * omitted `image_url`.
 */
@Singleton
class IngredientImageResolver
    @Inject
    constructor(
        private val clientProvider: SupabaseClientProvider,
    ) : IngredientImageLookup {
        private val lock = Mutex()
        private var cachedIndex: CatalogIndex? = null

        override suspend fun resolve(
            ingredientId: String?,
            names: List<String>,
        ): ResolvedIngredientImage? {
            val index = loadIndex() ?: return null
            val idKey = ingredientId?.trim()?.takeIf(String::isNotEmpty)
            if (idKey != null) {
                index.byId[idKey]?.let { return it }
            }
            for (raw in names) {
                val normalized = RecipeSearchNormalizer.normalize(raw)
                if (normalized.isNotEmpty()) {
                    index.byNormalizedName[normalized]?.let { return it }
                }
            }
            return null
        }

        private suspend fun loadIndex(): CatalogIndex? {
            cachedIndex?.let { return it }
            return lock.withLock {
                cachedIndex?.let { return@withLock it }
                val rows = fetchAllActiveIngredients() ?: return@withLock null
                val byId = HashMap<String, ResolvedIngredientImage>(rows.size)
                val byName = HashMap<String, ResolvedIngredientImage>(rows.size)
                for (row in rows) {
                    val resolved =
                        ResolvedIngredientImage(
                            imageUrl = catalogImageUrl(row.imageUrl),
                            imageAsset = legacyIngredientAsset(row.imageUrl),
                            category = row.category?.takeIf(String::isNotBlank),
                        )
                    byId[row.id] = resolved
                    val normalized = RecipeSearchNormalizer.normalize(row.name)
                    if (normalized.isNotEmpty()) {
                        val existing = byName[normalized]
                        if (existing == null || (existing.imageUrl == null && resolved.imageUrl != null)) {
                            byName[normalized] = resolved
                        }
                    }
                }
                CatalogIndex(byId = byId, byNormalizedName = byName).also {
                    if (rows.isNotEmpty()) {
                        cachedIndex = it
                    }
                }
            }
        }

        private suspend fun fetchAllActiveIngredients(): List<IngredientImageRow>? =
            runCatching {
                val client = clientProvider.get()
                val all = mutableListOf<IngredientImageRow>()
                var offset = 0L
                while (true) {
                    val page =
                        client
                            .from(INGREDIENTS)
                            .select(columns = COLUMNS) {
                                filter { eq("is_active", true) }
                                range(offset..(offset + PAGE_SIZE - 1))
                            }.decodeList<IngredientImageRow>()
                    all += page
                    if (page.size < PAGE_SIZE) break
                    offset += PAGE_SIZE
                }
                all
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                if (BuildConfig.DEBUG) {
                    Log.w("IngredientImageResolver", "Ingredients image lookup failed: ${error.message}")
                }
                null
            }

        private data class CatalogIndex(
            val byId: Map<String, ResolvedIngredientImage>,
            val byNormalizedName: Map<String, ResolvedIngredientImage>,
        )

        @Serializable
        private data class IngredientImageRow(
            val id: String,
            val name: String,
            val category: String? = null,
            @SerialName("image_url") val imageUrl: String? = null,
        )

        private companion object {
            const val INGREDIENTS = "ingredients"
            const val PAGE_SIZE = 1000
            val COLUMNS = Columns.raw("id,name,category,image_url")
        }
    }
