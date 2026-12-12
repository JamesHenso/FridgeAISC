package com.fridgewise.app.feature.recipe.domain.model

data class RecipeCookingMethod(
    val key: String,
    val databaseValue: String?,
)

object RecipeCookingMethods {
    const val ALL = "all"

    val filters: List<RecipeCookingMethod> =
        listOf(
            RecipeCookingMethod(ALL, null),
            RecipeCookingMethod("Canh/Súp", "Canh/Súp"),
            RecipeCookingMethod("Chiên", "Chiên"),
            RecipeCookingMethod("Gỏi/Trộn", "Gỏi/Trộn"),
            RecipeCookingMethod("Hấp/Tiềm", "Hấp/Tiềm"),
            RecipeCookingMethod("Hầm", "Hầm"),
            RecipeCookingMethod("Kho", "Kho"),
            RecipeCookingMethod("Lẩu", "Lẩu"),
            RecipeCookingMethod("Món xào", "Món xào"),
            RecipeCookingMethod("Nướng", "Nướng"),
            RecipeCookingMethod("Om/Rim", "Om/Rim"),
            RecipeCookingMethod("Quay/Rôti", "Quay/Rôti"),
        )

    fun databaseValueFor(key: String?): String? = filters.firstOrNull { it.key == key?.trim() }?.databaseValue
}
