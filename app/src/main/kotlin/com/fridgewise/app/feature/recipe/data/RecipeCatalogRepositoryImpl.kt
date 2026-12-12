package com.fridgewise.app.feature.recipe.data

import com.fridgewise.app.feature.recipe.data.model.RecipeFacetDto
import com.fridgewise.app.feature.recipe.data.model.RecipeSearchDto
import com.fridgewise.app.feature.recipe.data.remote.RecipeCatalogRemoteDataSource
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogError
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogException
import com.fridgewise.app.feature.recipe.domain.model.RecipeFacet
import com.fridgewise.app.feature.recipe.domain.repository.RecipeCatalogRepository
import com.fridgewise.app.feature.recipe.domain.repository.RecipePage
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.CancellationException
import java.io.IOException
import javax.inject.Inject

class RecipeCatalogRepositoryImpl
    @Inject
    constructor(
        private val remote: RecipeCatalogRemoteDataSource,
    ) : RecipeCatalogRepository {
        override suspend fun getCatalogFacets(): List<RecipeFacet> =
            mapErrors { remote.getFacets().map(RecipeFacetDto::toDomain) }

        override suspend fun getRecipesByCategory(
            category: String,
            method: String?,
            offset: Long,
            limit: Int,
        ): RecipePage =
            mapErrors {
                val page = remote.getByCategory(category, method, offset, limit)
                RecipePage(
                    data = page.recipes.map(RecipeSearchDto::toDomain),
                    page = (offset / limit).toInt() + 1,
                    limit = limit,
                    total = page.total,
                    totalPages = ((page.total + limit - 1) / limit).coerceAtLeast(1),
                )
            }

        private inline fun <T> mapErrors(block: () -> T): T =
            try {
                block()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                throw RecipeCatalogException(classify(exception), exception)
            }

        companion object {
            internal val ACCESS_ERROR_STATUSES = setOf(401, 403)
            internal val UNAUTHORIZED_CODES = setOf("42501", "PGRST301", "PGRST302")

            /** Contract §5.4. Logs nothing: callers only see the mapped error. */
            fun classify(exception: Exception): RecipeCatalogError =
                when {
                    exception is HttpRequestException || exception is IOException -> {
                        RecipeCatalogError.Network
                    }

                    exception is PostgrestRestException && exception.code in UNAUTHORIZED_CODES -> {
                        RecipeCatalogError.Unauthorized
                    }

                    exception is RestException && exception.statusCode in ACCESS_ERROR_STATUSES -> {
                        RecipeCatalogError.Unauthorized
                    }

                    else -> {
                        RecipeCatalogError.Unknown
                    }
                }
        }
    }
