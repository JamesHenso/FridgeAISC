package com.fridgewise.app.feature.recipe.domain.usecase

import com.fridgewise.app.feature.recipe.domain.model.MethodCount
import com.fridgewise.app.feature.recipe.domain.model.RecipeCategory
import com.fridgewise.app.feature.recipe.domain.model.RecipeFacet
import com.fridgewise.app.feature.recipe.domain.repository.RecipeCatalogRepository
import java.text.Collator
import java.util.Locale
import javax.inject.Inject

/**
 * Derives categories from recipe rows (contract D2/D3): group by trimmed category, count,
 * pick a stable cover (D6), list methods by count (D5), sort by count then Vietnamese name (D7).
 */
class GetRecipeCategoriesUseCase
    @Inject
    constructor(
        private val repository: RecipeCatalogRepository,
    ) {
        suspend operator fun invoke(): List<RecipeCategory> = group(repository.getCatalogFacets())

        companion object {
            private val collator: Collator = Collator.getInstance(Locale.forLanguageTag("vi"))

            fun group(facets: List<RecipeFacet>): List<RecipeCategory> =
                facets
                    .filter { it.category.isNotBlank() }
                    .groupBy { it.category.trim() }
                    .map { (name, rows) ->
                        RecipeCategory(
                            name = name,
                            recipeCount = rows.size,
                            coverImageUrl =
                                rows
                                    .filter { !it.imageUrl.isNullOrBlank() }
                                    .minWithOrNull { a, b -> collator.compare(a.name, b.name) }
                                    ?.imageUrl,
                            methods =
                                rows
                                    .groupingBy { it.method.trim() }
                                    .eachCount()
                                    .map { (method, count) -> MethodCount(method, count) }
                                    .sortedWith(
                                        compareByDescending<MethodCount> { it.recipeCount }
                                            .thenComparator { a, b -> collator.compare(a.method, b.method) },
                                    ),
                        )
                    }.sortedWith(
                        compareByDescending<RecipeCategory> { it.recipeCount }
                            .thenComparator { a, b -> collator.compare(a.name, b.name) },
                    )
        }
    }
