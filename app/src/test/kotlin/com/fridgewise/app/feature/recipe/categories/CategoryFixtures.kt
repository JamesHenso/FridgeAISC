package com.fridgewise.app.feature.recipe.categories

import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.model.RecipeFacet
import com.fridgewise.app.feature.recipe.domain.repository.RecipeCatalogRepository
import com.fridgewise.app.feature.recipe.domain.repository.RecipePage
import kotlinx.coroutines.CompletableDeferred

/** docs/contracts/F20_RECIPE_CATEGORIES.md §7.1. */
val FACETS =
    listOf(
        RecipeFacet("Gà chiên nước mắm", "Thịt gà", "Chiên", "https://img/ga-chien.jpg"),
        RecipeFacet("Cánh gà nướng", "Thịt gà", "Nướng", "https://img/canh-ga.jpg"),
        RecipeFacet("Gà xào sả ớt", "Thịt gà", "Món xào", null),
        RecipeFacet("Mực hấp gừng", "Mực/Bạch tuộc", "Hấp/Tiềm", "https://img/muc.jpg"),
        RecipeFacet("Bạch tuộc nướng", " Mực/Bạch tuộc ", "Nướng", "https://img/bach-tuoc.jpg"),
        RecipeFacet("Canh chua cá lóc", "Cá", "Canh/Súp", "https://img/canh-chua.jpg"),
    )

fun recipes(
    count: Int,
    from: Int = 0,
): List<Recipe> = (from until from + count).map { Recipe(id = "r$it", name = "Món $it", cookingMethod = "Chiên") }

data class PageCall(
    val category: String,
    val method: String?,
    val offset: Long,
    val limit: Int,
)

class FakeRecipeCatalogRepository(
    var facets: () -> List<RecipeFacet> = { FACETS },
    var pages: (PageCall) -> RecipePage = { call -> page(recipes(20, call.offset.toInt()), total = 26, call) },
) : RecipeCatalogRepository {
    val pageCalls = mutableListOf<PageCall>()

    /** Per-method gates to control response order (E9). */
    val gates = mutableMapOf<String?, CompletableDeferred<Unit>>()

    override suspend fun getCatalogFacets(): List<RecipeFacet> = facets()

    override suspend fun getRecipesByCategory(
        category: String,
        method: String?,
        offset: Long,
        limit: Int,
    ): RecipePage {
        val call = PageCall(category, method, offset, limit)
        pageCalls += call
        gates[method]?.await()
        return pages(call)
    }

    companion object {
        fun page(
            data: List<Recipe>,
            total: Int,
            call: PageCall,
        ) = RecipePage(
            data = data,
            page = (call.offset / call.limit).toInt() + 1,
            limit = call.limit,
            total = total,
            totalPages = (total + call.limit - 1) / call.limit,
        )
    }
}
