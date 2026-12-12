package com.fridgewise.app.feature.recipe.data.remote

import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.feature.recipe.data.RecipeSearchNormalizer
import com.fridgewise.app.feature.recipe.data.model.FavoriteEntryDto
import com.fridgewise.app.feature.recipe.data.model.RecipeAvailabilityDto
import com.fridgewise.app.feature.recipe.data.model.RecipeSearchDto
import com.fridgewise.app.feature.recipe.domain.model.FavoriteCursor
import com.fridgewise.app.feature.recipe.domain.model.RecipeCookingMethods
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.PostgrestFilterBuilder
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

class SupabaseRecipeRemoteDataSource
    @Inject
    constructor(
        private val clientProvider: SupabaseClientProvider,
    ) : RecipeRemoteDataSource {
        override suspend fun search(
            normalizedQuery: String,
            cookingMethod: String?,
            offset: Long,
            limit: Int,
        ): RecipeRemotePage =
            search(
                normalizedQuery = normalizedQuery,
                cookingMethod = cookingMethod,
                category = null,
                offset = offset,
                limit = limit,
            )

        override suspend fun search(
            normalizedQuery: String,
            cookingMethod: String?,
            category: String?,
            offset: Long,
            limit: Int,
        ): RecipeRemotePage {
            val response =
                clientProvider
                    .get()
                    .from(TABLE_RECIPES)
                    .select(columns = RECIPE_COLUMNS) {
                        count(Count.EXACT)
                        range(offset..(offset + limit - 1))
                        order(column = "name", order = Order.ASCENDING)
                        order(column = "id", order = Order.ASCENDING)
                        filter {
                            filterSearchText(normalizedQuery)
                            cookingMethod?.let { eq("method", it) }
                            category?.let { eq("category", it) }
                        }
                    }
            return RecipeRemotePage(
                recipes = response.decodeList<RecipeSearchDto>(),
                total =
                    response.countOrNull()?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt()
                        ?: error("Supabase did not return an exact recipe count."),
            )
        }

        override suspend fun getRecipeDetail(recipeId: String): RecipeSearchDto? =
            clientProvider
                .get()
                .from(TABLE_RECIPES)
                .select(columns = DETAIL_COLUMNS) {
                    filter { eq("id", recipeId) }
                    limit(1)
                }.decodeSingleOrNull<RecipeSearchDto>()

        override suspend fun getFavorites(
            userId: String,
            cursor: FavoriteCursor?,
            limit: Int,
        ): List<FavoriteEntryDto> =
            clientProvider
                .get()
                .from(TABLE_FAVORITES)
                .select(columns = FAVORITE_LIST_COLUMNS) {
                    order("created_at", Order.DESCENDING)
                    order("recipe_id", Order.ASCENDING)
                    limit(limit.toLong())
                    filter {
                        eq("user_id", userId)
                        if (cursor != null) {
                            val timestamp = cursor.createdAt.toString()
                            or {
                                lt("created_at", timestamp)
                                and {
                                    eq("created_at", timestamp)
                                    gt("recipe_id", cursor.recipeId)
                                }
                            }
                        }
                    }
                }.decodeList<FavoriteEntryDto>()

        override suspend fun getFavoriteIds(
            userId: String,
            after: String?,
            limit: Int,
        ): List<String> =
            clientProvider
                .get()
                .from(TABLE_FAVORITES)
                .select(columns = FAVORITE_CHECK_COLUMNS) {
                    order("recipe_id", Order.ASCENDING)
                    limit(limit.toLong())
                    filter {
                        eq("user_id", userId)
                        after?.let { gt("recipe_id", it) }
                    }
                }.decodeList<FavoriteRecipeIdDto>()
                .map(FavoriteRecipeIdDto::recipeId)

        override suspend fun getRecipeAvailability(
            recipeId: String,
            servings: Int?,
        ): RecipeAvailabilityDto =
            clientProvider
                .get()
                .postgrest
                .rpc(
                    GET_RECIPE_AVAILABILITY_RPC,
                    buildJsonObject {
                        put("p_recipe_id", recipeId)
                        servings?.let { put("p_servings", it) }
                    },
                ).decodeAs<RecipeAvailabilityDto>()

        override suspend fun isFavorite(
            userId: String,
            recipeId: String,
        ): Boolean =
            clientProvider
                .get()
                .from(TABLE_FAVORITES)
                .select(columns = FAVORITE_CHECK_COLUMNS) {
                    filter {
                        eq("user_id", userId)
                        eq("recipe_id", recipeId)
                    }
                    limit(1)
                }.decodeList<FavoriteRecipeIdDto>()
                .isNotEmpty()

        override suspend fun addFavorite(
            userId: String,
            recipeId: String,
        ) {
            clientProvider
                .get()
                .from(TABLE_FAVORITES)
                .upsert(FavoriteRowDto(userId = userId, recipeId = recipeId)) {
                    onConflict = "user_id,recipe_id"
                    ignoreDuplicates = true
                }
        }

        override suspend fun removeFavorite(
            userId: String,
            recipeId: String,
        ) {
            clientProvider
                .get()
                .from(TABLE_FAVORITES)
                .delete {
                    filter {
                        eq("user_id", userId)
                        eq("recipe_id", recipeId)
                    }
                }
        }

        @Serializable
        private data class FavoriteRowDto(
            @SerialName("user_id") val userId: String,
            @SerialName("recipe_id") val recipeId: String,
        )

        @Serializable
        private data class FavoriteRecipeIdDto(
            @SerialName("recipe_id") val recipeId: String,
        )

        companion object {
            private const val TABLE_RECIPES = "recipes"
            private const val TABLE_FAVORITES = "favorites"
            private const val GET_RECIPE_AVAILABILITY_RPC = "get_recipe_availability"

            private val FAVORITE_CHECK_COLUMNS = Columns.list("recipe_id")

            private val RECIPE_COLUMNS =
                Columns.raw(
                    """
                    id,
                    name,
                    category,
                    method,
                    description,
                    image_url,
                    video_id,
                    recipe_details(servings,time_minutes,difficulty,video_url)
                    """.trimIndent(),
                )

            private val DETAIL_COLUMNS =
                Columns.raw(
                    """
                    id,
                    name,
                    category,
                    method,
                    description,
                    image_url,
                    video_id,
                    recipe_details(servings,time_minutes,difficulty,video_url,preparation,instructions,serving_text),
                    recipe_ingredients(id,ingredient_id,name,quantity_text,quantity_num,unit_text,is_estimate,sort_order,ingredients(image_url))
                    """.trimIndent(),
                )

            private val FAVORITE_LIST_COLUMNS =
                Columns.raw(
                    "recipe_id,created_at,recipes(id,name,category,method,description,image_url,video_id," +
                        "recipe_details(servings,time_minutes,difficulty,video_url))",
                )
        }
    }

internal fun PostgrestFilterBuilder.filterSearchText(normalizedQuery: String) {
    if (normalizedQuery.isBlank()) return
    val pattern = "%${LikePatternEscaper.escape(normalizedQuery)}%"
    // Some catalogs still contain rows whose search_text only indexes the name.
    val matchingMethods =
        RecipeCookingMethods.filters.mapNotNull { method ->
            method.databaseValue?.takeIf { RecipeSearchNormalizer.normalize(it).contains(normalizedQuery) }
        }
    if (matchingMethods.isEmpty()) {
        ilike("search_text", pattern)
    } else {
        or {
            ilike("search_text", pattern)
            isIn("method", matchingMethods)
        }
    }
}

internal object LikePatternEscaper {
    fun escape(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
}
