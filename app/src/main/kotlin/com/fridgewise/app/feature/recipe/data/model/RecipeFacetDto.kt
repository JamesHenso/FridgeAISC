package com.fridgewise.app.feature.recipe.data.model

import com.fridgewise.app.feature.ingredient.catalogImageUrl
import com.fridgewise.app.feature.recipe.domain.model.RecipeFacet
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `select=name,category,method,image_url` from public.recipes (contract §5.2). */
@Serializable
data class RecipeFacetDto(
    val name: String,
    val category: String,
    val method: String,
    @SerialName("image_url") val imageUrl: String? = null,
) {
    fun toDomain(): RecipeFacet =
        RecipeFacet(name = name, category = category, method = method, imageUrl = catalogImageUrl(imageUrl))
}
