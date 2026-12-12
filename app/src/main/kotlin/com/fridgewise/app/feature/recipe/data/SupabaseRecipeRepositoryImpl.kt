package com.fridgewise.app.feature.recipe.data

import com.fridgewise.app.data.remote.AuthSessionProvider
import com.fridgewise.app.feature.ingredient.IngredientImageLookup
import com.fridgewise.app.feature.ingredient.IngredientImageResolver
import com.fridgewise.app.feature.ingredient.NoOpIngredientImageLookup
import com.fridgewise.app.feature.recipe.data.model.RecipeSearchDto
import com.fridgewise.app.feature.recipe.data.remote.RecipeRemoteDataSource
import com.fridgewise.app.feature.recipe.domain.model.FavoriteCursor
import com.fridgewise.app.feature.recipe.domain.model.FavoriteError
import com.fridgewise.app.feature.recipe.domain.model.FavoriteException
import com.fridgewise.app.feature.recipe.domain.model.FavoritePage
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeAvailability
import com.fridgewise.app.feature.recipe.domain.model.RecipeCatalogException
import com.fridgewise.app.feature.recipe.domain.model.RecipeDetailError
import com.fridgewise.app.feature.recipe.domain.model.RecipeDetailException
import com.fridgewise.app.feature.recipe.domain.repository.RecipePage
import com.fridgewise.app.feature.recipe.domain.repository.RecipeRepository
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.text.Normalizer
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.util.UUID
import javax.inject.Inject

class SupabaseRecipeRepositoryImpl internal constructor(
    private val remoteDataSource: RecipeRemoteDataSource,
    private val authSessionProvider: AuthSessionProvider,
    private val ingredientImageLookup: IngredientImageLookup,
) : RecipeRepository {
    @Inject
    constructor(
        remoteDataSource: RecipeRemoteDataSource,
        authSessionProvider: AuthSessionProvider,
        ingredientImageResolver: IngredientImageResolver,
    ) : this(
        remoteDataSource = remoteDataSource,
        authSessionProvider = authSessionProvider,
        ingredientImageLookup = ingredientImageResolver,
    )

    internal constructor(
        remoteDataSource: RecipeRemoteDataSource,
        authSessionProvider: AuthSessionProvider,
    ) : this(remoteDataSource, authSessionProvider, NoOpIngredientImageLookup)

    internal constructor(
        remoteDataSource: RecipeRemoteDataSource,
    ) : this(remoteDataSource, EmptyAuthSessionProvider, NoOpIngredientImageLookup)

    override suspend fun search(
        query: String,
        cookingMethod: String?,
        page: Int,
        limit: Int,
    ): RecipePage =
        search(
            query = query,
            cookingMethod = cookingMethod,
            category = null,
            page = page,
            limit = limit,
        )

    override suspend fun search(
        query: String,
        cookingMethod: String?,
        category: String?,
        page: Int,
        limit: Int,
    ): RecipePage {
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceAtLeast(1)
        val remotePage =
            try {
                remoteDataSource.search(
                    normalizedQuery = RecipeSearchNormalizer.normalize(query),
                    cookingMethod = cookingMethod,
                    category = category,
                    offset = (safePage - 1L) * safeLimit,
                    limit = safeLimit,
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                throw RecipeCatalogException(RecipeCatalogRepositoryImpl.classify(exception), exception)
            }
        return RecipePage(
            data = remotePage.recipes.map(RecipeSearchDto::toDomain),
            page = safePage,
            limit = safeLimit,
            total = remotePage.total,
            totalPages = calculateTotalPages(remotePage.total, safeLimit),
        )
    }

    override suspend fun getRecipeDetail(recipeId: String): Recipe =
        mapDetailErrors {
            val recipe =
                remoteDataSource
                    .getRecipeDetail(recipeId)
                    ?.toDomain()
                    ?: throw RecipeDetailException(RecipeDetailError.NotFound)
            if (recipe.ingredientItems.isEmpty()) {
                recipe
            } else {
                val enrichedItems =
                    recipe.ingredientItems.map { item ->
                        val resolved =
                            ingredientImageLookup.resolve(
                                ingredientId = item.ingredientId.takeIf(String::isNotBlank),
                                names = listOf(item.name),
                            )
                        if (resolved != null) {
                            item.copy(
                                imageUrl = item.imageUrl?.takeIf(String::isNotBlank) ?: resolved.imageUrl,
                                imageAsset = item.imageAsset ?: resolved.imageAsset,
                                category = item.category ?: resolved.category,
                            )
                        } else {
                            item
                        }
                    }
                recipe.copy(ingredientItems = enrichedItems)
            }
        }

    override suspend fun getRecipeAvailability(
        recipeId: String,
        servings: Int?,
    ): RecipeAvailability =
        mapDetailErrors {
            remoteDataSource.getRecipeAvailability(recipeId = recipeId, servings = servings).toDomain()
        }

    override suspend fun getFavorites(
        cursor: FavoriteCursor?,
        limit: Int,
    ): FavoritePage =
        withFavoriteSession { userId ->
            if (limit !in 1..50) throw FavoriteException(FavoriteError.Validation)
            cursor?.let { validateRecipeId(it.recipeId) }
            val rows = remoteDataSource.getFavorites(userId, cursor, limit + 1)
            val entries = rows.take(limit)
            val recipes =
                entries.map { entry ->
                    if (entry.recipeId != entry.recipes.id || !isUuid(entry.recipeId)) {
                        throw FavoriteException(FavoriteError.Data)
                    }
                    entry.recipes.toDomain()
                }
            val nextCursor =
                entries.lastOrNull()?.takeIf { rows.size > limit }?.let {
                    FavoriteCursor(OffsetDateTime.parse(it.createdAt), it.recipeId)
                }
            FavoritePage(recipes, nextCursor)
        }

    override suspend fun getFavoriteIds(): Set<String> =
        withFavoriteSession { userId ->
            val ids = linkedSetOf<String>()
            var after: String? = null
            val batchSize = 100
            do {
                val batch = remoteDataSource.getFavoriteIds(userId, after, batchSize)
                if (authSessionProvider.currentUserId() != userId) {
                    throw FavoriteException(FavoriteError.Unauthenticated)
                }
                if (batch.any { !isUuid(it) || !ids.add(it) }) throw FavoriteException(FavoriteError.Data)
                after = batch.lastOrNull()
            } while (batch.size == batchSize)
            ids
        }

    override suspend fun isFavorite(recipeId: String): Boolean =
        withFavoriteSession { userId ->
            validateRecipeId(recipeId)
            remoteDataSource.isFavorite(userId, recipeId)
        }

    override suspend fun setFavorite(
        recipeId: String,
        favorite: Boolean,
    ) = withFavoriteSession { userId ->
        validateRecipeId(recipeId)
        if (favorite) {
            remoteDataSource.addFavorite(userId = userId, recipeId = recipeId)
        } else {
            remoteDataSource.removeFavorite(userId = userId, recipeId = recipeId)
        }
    }

    private suspend fun <T> withFavoriteSession(block: suspend (String) -> T): T {
        val userId = authSessionProvider.currentUserId() ?: throw FavoriteException(FavoriteError.Unauthenticated)
        return try {
            val result = block(userId)
            if (authSessionProvider.currentUserId() !=
                userId
            ) {
                throw FavoriteException(FavoriteError.Unauthenticated)
            }
            result
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: FavoriteException) {
            throw exception
        } catch (exception: Exception) {
            val code = (exception as? PostgrestRestException)?.code
            val status = (exception as? RestException)?.statusCode
            val error =
                when {
                    status == 401 || code in setOf("PGRST301", "PGRST302") -> FavoriteError.Unauthenticated
                    code == "42501" || status == 403 -> FavoriteError.Forbidden
                    code == "23503" -> FavoriteError.RecipeNotFound
                    code == "22P02" -> FavoriteError.Validation
                    exception is SerializationException || exception is DateTimeParseException -> FavoriteError.Data
                    exception is IOException || exception is HttpRequestException -> FavoriteError.Network
                    else -> FavoriteError.Service
                }
            throw FavoriteException(error, exception)
        }
    }

    private fun validateRecipeId(recipeId: String) {
        if (!isUuid(recipeId)) throw FavoriteException(FavoriteError.Validation)
    }

    private fun isUuid(value: String): Boolean =
        runCatching { UUID.fromString(value).toString().equals(value, ignoreCase = true) }.getOrDefault(false)

    private suspend fun <T> mapDetailErrors(block: suspend () -> T): T =
        try {
            block()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: RecipeDetailException) {
            throw exception
        } catch (exception: Exception) {
            throw RecipeDetailException(classifyDetailError(exception), exception)
        }

    private object EmptyAuthSessionProvider : AuthSessionProvider {
        override fun currentAccessToken(): String? = null
    }

    companion object {
        /** Maps RPC/PostgREST failures of `get_recipe_availability` (contract §5.2). */
        internal fun classifyDetailError(exception: Exception): RecipeDetailError =
            when {
                exception is HttpRequestException || exception is IOException -> {
                    RecipeDetailError.Network
                }

                exception is PostgrestRestException -> {
                    val text =
                        listOfNotNull(exception.error, exception.message, exception.code)
                            .joinToString(" ")
                    when {
                        "RECIPE_NOT_FOUND" in text -> {
                            RecipeDetailError.NotFound
                        }

                        "INVALID_SERVINGS" in text -> {
                            RecipeDetailError.InvalidServings
                        }

                        "UNAUTHORIZED" in text ||
                            exception.code in RecipeCatalogRepositoryImpl.UNAUTHORIZED_CODES -> {
                            RecipeDetailError.Unauthorized
                        }

                        else -> {
                            RecipeDetailError.Unknown
                        }
                    }
                }

                exception is RestException &&
                    exception.statusCode in RecipeCatalogRepositoryImpl.ACCESS_ERROR_STATUSES -> {
                    RecipeDetailError.Unauthorized
                }

                else -> {
                    RecipeDetailError.Unknown
                }
            }

        internal fun calculateTotalPages(
            total: Int,
            limit: Int,
        ): Int =
            (
                ((total.coerceAtLeast(0).toLong() + limit - 1L) / limit)
                    .coerceAtMost(Int.MAX_VALUE.toLong())
                    .toInt()
            ).coerceAtLeast(1)
    }
}

internal object RecipeSearchNormalizer {
    private val combiningMarks = Regex("\\p{M}+")
    private val whitespace = Regex("\\s+")

    fun normalize(value: String): String =
        Normalizer
            .normalize(value.trim(), Normalizer.Form.NFD)
            .replace(combiningMarks, "")
            .replace('đ', 'd')
            .replace('Đ', 'd')
            .lowercase()
            .replace(whitespace, " ")
}
