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
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.postgrest.query.filter.PostgrestFilterBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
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
