package com.fridgewise.app.feature.recipe.data.remote

import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.feature.recipe.data.model.RecipeFacetDto
import com.fridgewise.app.feature.recipe.data.model.RecipeSearchDto
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count
import io.github.jan.supabase.postgrest.query.Order
import javax.inject.Inject

interface RecipeCatalogRemoteDataSource {
    suspend fun getFacets(): List<RecipeFacetDto>

    suspend fun getByCategory(
        category: String,
        method: String?,
        offset: Long,
        limit: Int,
    ): RecipeRemotePage
}

/** PostgREST reads on public.recipes with the user's JWT (RLS `recipes_select_authenticated`). */
class SupabaseRecipeCatalogRemoteDataSource
    @Inject
    constructor(
        private val clientProvider: SupabaseClientProvider,
    ) : RecipeCatalogRemoteDataSource {
        override suspend fun getFacets(): List<RecipeFacetDto> =
            clientProvider
                .get()
                .from(RECIPES)
                .select(columns = FACET_COLUMNS)
                .decodeList()

        override suspend fun getByCategory(
            category: String,
            method: String?,
            offset: Long,
            limit: Int,
        ): RecipeRemotePage {
            val response =
                clientProvider
                    .get()
                    .from(RECIPES)
                    .select(columns = LIST_COLUMNS) {
                        count(Count.EXACT)
                        range(offset..(offset + limit - 1))
                        order(column = "name", order = Order.ASCENDING)
                        filter {
                            eq("category", category)
                            method?.let { eq("method", it) }
                        }
                    }
            return RecipeRemotePage(
                recipes = response.decodeList<RecipeSearchDto>(),
                total = response.countOrNull()?.toInt() ?: 0,
            )
        }

        private companion object {
            const val RECIPES = "recipes"
            val FACET_COLUMNS = Columns.list("name", "category", "method", "image_url")
            val LIST_COLUMNS =
                Columns.raw("id,name,method,description,image_url,recipe_details(servings,time_minutes,difficulty)")
        }
    }
