package com.fridgewise.app.feature.recipe.domain.usecase

import com.fridgewise.app.feature.recipe.domain.model.RecipeCookingMethods
import com.fridgewise.app.feature.recipe.domain.repository.RecipePage
import com.fridgewise.app.feature.recipe.domain.repository.RecipeRepository
import javax.inject.Inject

class SearchRecipesUseCase
    @Inject
    constructor(
        private val repository: RecipeRepository,
    ) {
        suspend operator fun invoke(
            query: String,
            cookingMethod: String?,
            page: Int,
            limit: Int,
            category: String? = null,
        ): RecipePage {
            val cleanQuery = query.trim().take(MAX_QUERY_LENGTH)
            val cleanMethod = RecipeCookingMethods.databaseValueFor(cookingMethod)
            val cleanCategory = category?.trim()?.takeIf { it.isNotEmpty() }
            val safePage = page.coerceAtLeast(1)
            val safeLimit = limit.coerceIn(MIN_LIMIT, MAX_LIMIT)
            return if (cleanCategory == null) {
                repository.search(
                    query = cleanQuery,
                    cookingMethod = cleanMethod,
                    page = safePage,
                    limit = safeLimit,
                )
            } else {
                repository.search(
                    query = cleanQuery,
                    cookingMethod = cleanMethod,
                    category = cleanCategory,
                    page = safePage,
                    limit = safeLimit,
                )
            }
        }

        companion object {
            const val MAX_QUERY_LENGTH = 100
            const val MIN_LIMIT = 1
            const val MAX_LIMIT = 50
        }
    }
