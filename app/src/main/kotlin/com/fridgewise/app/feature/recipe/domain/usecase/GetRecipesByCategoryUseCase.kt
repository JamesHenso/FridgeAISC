package com.fridgewise.app.feature.recipe.domain.usecase

import com.fridgewise.app.feature.recipe.domain.repository.RecipeCatalogRepository
import com.fridgewise.app.feature.recipe.domain.repository.RecipePage
import javax.inject.Inject

/** Paged recipes of one category, optionally filtered by method (contract D4). */
class GetRecipesByCategoryUseCase
    @Inject
    constructor(
        private val repository: RecipeCatalogRepository,
    ) {
        suspend operator fun invoke(
            category: String,
            method: String?,
            offset: Long,
            limit: Int = PAGE_SIZE,
        ): RecipePage {
            require(category.isNotBlank()) { "category must not be blank" }
            return repository.getRecipesByCategory(
                category = category,
                method = method?.takeIf { it.isNotBlank() },
                offset = offset.coerceAtLeast(0),
                limit = limit.coerceIn(1, MAX_PAGE_SIZE),
            )
        }

        companion object {
            const val PAGE_SIZE = 20
            const val MAX_PAGE_SIZE = 50
        }
    }
