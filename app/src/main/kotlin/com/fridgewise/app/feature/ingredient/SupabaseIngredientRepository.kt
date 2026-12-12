package com.fridgewise.app.feature.ingredient

import com.fridgewise.app.BuildConfig
import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.feature.recipe.data.RecipeSearchNormalizer
import com.fridgewise.app.feature.recipe.data.remote.LikePatternEscaper
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.postgrest.query.filter.PostgrestFilterBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.URI
import javax.inject.Inject

class SupabaseIngredientRepository
    @Inject
    constructor(
        private val provider: SupabaseClientProvider,
    ) : IngredientRepository {
        override suspend fun search(
            query: String,
            offset: Int,
        ): CatalogPage<CatalogIngredient> =
            safely {
                val normalized = RecipeSearchNormalizer.normalize(query)
                val columns =
                    if (normalized.isEmpty()) INGREDIENT_COLUMNS else "$INGREDIENT_COLUMNS,matched:ingredient_aliases()"
                client()
                    .from("ingredients")
                    .select(Columns.raw(columns)) {
                        range(offset.toLong()..(offset.toLong() + PAGE_SIZE))
                        order("name", Order.ASCENDING)
                        order("id", Order.ASCENDING)
                        filter {
                            eq("is_active", true)
                            if (normalized.isNotEmpty()) {
                                eq("matched.is_approved", true)
                                containsIngredientText("matched.search_text", normalized)
                                or {
                                    containsIngredientText("search_text", normalized)
                                    filterNot("matched", FilterOperator.IS, null)
                                }
                            }
                        }
                    }.decodeList<IngredientRow>()
                    .map(IngredientRow::toDomain)
                    .toPage()
            }

        override suspend fun getIngredient(id: String): IngredientSelection =
            safely {
                val client = client()
                val ingredient =
                    client
                        .from("ingredients")
                        .select(Columns.raw(INGREDIENT_COLUMNS)) {
                            filter {
                                eq("is_active", true)
                                eq("id", id)
                            }
                        }.decodeSingleOrNull<IngredientRow>()
                        ?.toDomain()
                        ?: throw FoodError.Validation("Nguyên liệu này không còn trong danh mục.")
                val units =
                    client
                        .from("unit_conversions")
                        .select(Columns.list("from_unit", "ingredient_id")) {
                            order("from_unit", Order.ASCENDING)
                            order("id", Order.ASCENDING)
                            filter {
                                eq("to_base_unit", ingredient.baseUnit)
                                or {
                                    eq("ingredient_id", id)
                                    exact("ingredient_id", null)
                                }
                            }
                        }.decodeList<UnitRow>()
                IngredientSelection(ingredient, suggestedUnits(ingredient.baseUnit, units))
            }

        override suspend fun relatedRecipes(
            id: String,
            offset: Int,
        ): CatalogPage<RelatedRecipe> =
            safely {
                client()
                    .from("recipes")
                    .select(Columns.raw("id,name,image_url,recipe_ingredients!inner()")) {
                        range(offset.toLong()..(offset.toLong() + PAGE_SIZE))
                        order("name", Order.ASCENDING)
                        order("id", Order.ASCENDING)
                        filter { eq("recipe_ingredients.ingredient_id", id) }
                    }.decodeList<RecipeRow>()
                    .map { RelatedRecipe(it.id, it.name, catalogImageUrl(it.imageUrl)) }
                    .toPage()
            }

        override suspend fun addFood(
            draft: IngredientFoodDraft,
            key: String,
        ): String =
            safely {
                client()
                    .postgrest
                    .rpc(
                        "add_manual_food",
                        buildJsonObject {
                            put("p_fridge_id", draft.fridgeId)
                            put("p_idempotency_key", key)
                            put(
                                "p_payload",
                                buildJsonObject {
                                    put("ingredient_id", draft.ingredientId)
                                    put("name", draft.name)
                                    put("qty_display", draft.quantity)
                                    put("unit_display", draft.unit)
                                },
                            )
                        },
                    ).decodeAs<CreatedFood>()
                    .foodId
            }

        private fun client() =
            provider.get().also {
                if (it.auth.currentSessionOrNull() == null) throw FoodError.Unauthorized()
            }

        private suspend fun <T> safely(block: suspend () -> T): T =
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: FoodError) {
                throw error
            } catch (error: PostgrestRestException) {
                throw catalogError(error.statusCode, error.code, error.error)
            } catch (error: RestException) {
                throw catalogError(error.statusCode, null, error.error)
            } catch (error: HttpRequestException) {
                throw FoodError.Network()
            } catch (error: IOException) {
                throw FoodError.Network()
            } catch (error: Exception) {
                throw FoodError.Unknown()
            }

        private fun <T> List<T>.toPage() = CatalogPage(take(PAGE_SIZE), size > PAGE_SIZE)

        private companion object {
            const val PAGE_SIZE = 30
            const val INGREDIENT_COLUMNS = "id,name,category,image_url,base_unit"
        }
    }

internal fun catalogError(
    status: Int?,
    code: String?,
    message: String?,
): FoodError =
    when {
        status == 401 || code == "PGRST301" || message == "UNAUTHORIZED" -> FoodError.Unauthorized()
        status == 403 || code == "42501" || message == "FORBIDDEN" -> FoodError.Forbidden()
        message == "INGREDIENT_NOT_FOUND" -> FoodError.Validation("Nguyên liệu này không còn trong danh mục.")
        message == "IDEMPOTENCY_KEY_CONFLICT" -> FoodError.Conflict()
        message == "INVALID_FOOD_PAYLOAD" || code in setOf("22P02", "22003", "23514") -> FoodError.Validation()
        else -> FoodError.Unknown()
    }

private fun PostgrestFilterBuilder.containsIngredientText(
    column: String,
    query: String,
) {
    if ('*' in query) {
        // PostgREST treats '*' as a wildcard alias for LIKE, so use a literal regex here.
        regexIMatch(column, query.replace(Regex("""[\\.^$|?*+()\[\]{}]""")) { "\\${it.value}" })
    } else {
        ilike(column, "%${LikePatternEscaper.escape(query)}%")
    }
}

@Serializable
internal data class IngredientRow(
    val id: String,
    val name: String,
    val category: String,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("base_unit") val baseUnit: String,
) {
    fun toDomain() =
        CatalogIngredient(id, name, category, catalogImageUrl(imageUrl), baseUnit, legacyIngredientAsset(imageUrl))
}

private val ingredientAssetPath = Regex("""/assets/([a-zA-Z0-9_-]+)\.webp""", RegexOption.IGNORE_CASE)

internal fun legacyIngredientAsset(value: String?): String? =
    ingredientAssetPath
        .matchEntire(value?.trim().orEmpty())
        ?.groupValues
        ?.get(1)
        ?.lowercase()

@Serializable
internal data class UnitRow(
    @SerialName("from_unit") val unit: String,
    @SerialName("ingredient_id") val ingredientId: String? = null,
)

internal fun suggestedUnits(
    base: String,
    rows: List<UnitRow>,
): List<String> =
    (listOf(base) + rows.sortedBy { it.ingredientId == null }.map { it.unit.trim() })
        .filter(String::isNotEmpty)
        .distinctBy { if (it in setOf("M", "m")) it else it.lowercase() }

private val storageImageExtension = Regex(""".*\.(png|webp|jpg|jpeg|avif)(\?.*)?$""", RegexOption.IGNORE_CASE)

internal fun catalogImageUrl(
    value: String?,
    supabaseUrl: String = BuildConfig.SUPABASE_URL,
): String? {
    val clean = value?.trim()?.takeIf(String::isNotEmpty) ?: return null
    if (legacyIngredientAsset(clean) != null) return null

    val uri = runCatching { URI(clean) }.getOrNull()
    if (uri != null && uri.scheme != null) {
        return clean.takeIf {
            uri.scheme.equals(
                "https",
                ignoreCase = true,
            ) && uri.host != null && uri.userInfo == null
        }
    }

    val origin = supabaseOrigin(supabaseUrl) ?: return null
    val relative = clean.trimStart('/')
    if (relative.startsWith("assets/", ignoreCase = true)) return null

    return when {
        relative.startsWith("storage/v1/object/public/", ignoreCase = true) -> "$origin/$relative"

        relative.contains(
            '/',
        ) && storageImageExtension.matches(relative) -> "$origin/storage/v1/object/public/$relative"

        else -> null
    }
}

private fun supabaseOrigin(supabaseUrl: String): String? {
    val cleanBase = supabaseUrl.trim().takeIf(String::isNotEmpty) ?: return null
    val baseUri = runCatching { URI(cleanBase) }.getOrNull() ?: return null
    val scheme =
        baseUri.scheme?.takeIf { it.equals("https", ignoreCase = true) || it.equals("http", ignoreCase = true) }
            ?: return null
    val authority = baseUri.authority?.takeIf(String::isNotEmpty) ?: return null
    return "$scheme://$authority"
}

@Serializable
private data class RecipeRow(
    val id: String,
    val name: String,
    @SerialName("image_url") val imageUrl: String? = null,
)

@Serializable
private data class CreatedFood(
    @SerialName("food_id") val foodId: String,
)
