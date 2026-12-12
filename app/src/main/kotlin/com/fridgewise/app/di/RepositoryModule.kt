package com.fridgewise.app.di

import com.fridgewise.app.data.FoundationRepositoryImpl
import com.fridgewise.app.data.FridgeRepositoryImpl
import com.fridgewise.app.data.ScanRepositoryImpl
import com.fridgewise.app.data.media.AndroidReceiptImageProcessor
import com.fridgewise.app.data.media.ReceiptImageProcessor
import com.fridgewise.app.data.remote.AuthSessionProvider
import com.fridgewise.app.data.remote.ReceiptStorageUploader
import com.fridgewise.app.data.remote.SupabaseAuthSessionProvider
import com.fridgewise.app.data.remote.SupabaseReceiptStorage
import com.fridgewise.app.domain.repository.FoundationRepository
import com.fridgewise.app.domain.repository.FridgeRepository
import com.fridgewise.app.domain.repository.ScanRepository
import com.fridgewise.app.feature.auth.data.SupabaseAuthRepositoryImpl
import com.fridgewise.app.feature.auth.domain.repository.AuthRepository
import com.fridgewise.app.feature.ingredient.IngredientRepository
import com.fridgewise.app.feature.ingredient.SupabaseIngredientRepository
import com.fridgewise.app.feature.inventory.data.SupabaseFoodRepository
import com.fridgewise.app.feature.inventory.data.SupabaseInventoryRepository
import com.fridgewise.app.feature.inventory.domain.FoodRepository
import com.fridgewise.app.feature.inventory.domain.InventoryRepository
import com.fridgewise.app.feature.profile.data.SupabaseProfileRepositoryImpl
import com.fridgewise.app.feature.profile.domain.repository.ProfileRepository
import com.fridgewise.app.feature.recipe.data.RecipeCatalogRepositoryImpl
import com.fridgewise.app.feature.recipe.data.SupabaseRecipeRepositoryImpl
import com.fridgewise.app.feature.recipe.data.remote.RecipeCatalogRemoteDataSource
import com.fridgewise.app.feature.recipe.data.remote.RecipeRemoteDataSource
import com.fridgewise.app.feature.recipe.data.remote.SupabaseRecipeCatalogRemoteDataSource
import com.fridgewise.app.feature.recipe.data.remote.SupabaseRecipeRemoteDataSource
import com.fridgewise.app.feature.recipe.domain.repository.RecipeCatalogRepository
import com.fridgewise.app.feature.recipe.domain.repository.RecipeRepository
import com.fridgewise.app.feature.report.data.SupabaseReportRepository
import com.fridgewise.app.feature.report.domain.ReportRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    abstract fun bindFoundationRepository(implementation: FoundationRepositoryImpl): FoundationRepository

    @Binds
    abstract fun bindFridgeRepository(implementation: FridgeRepositoryImpl): FridgeRepository

    @Binds
    abstract fun bindAuthSessionProvider(implementation: SupabaseAuthSessionProvider): AuthSessionProvider

    @Binds
    abstract fun bindAuthRepository(implementation: SupabaseAuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindProfileRepository(implementation: SupabaseProfileRepositoryImpl): ProfileRepository

    @Binds
    abstract fun bindRecipeRepository(implementation: SupabaseRecipeRepositoryImpl): RecipeRepository

    @Binds
    abstract fun bindRecipeRemoteDataSource(implementation: SupabaseRecipeRemoteDataSource): RecipeRemoteDataSource

    @Binds
    abstract fun bindRecipeCatalogRepository(implementation: RecipeCatalogRepositoryImpl): RecipeCatalogRepository

    @Binds
    abstract fun bindRecipeCatalogRemoteDataSource(
        implementation: SupabaseRecipeCatalogRemoteDataSource,
    ): RecipeCatalogRemoteDataSource

    @Binds
    abstract fun bindReceiptImageProcessor(implementation: AndroidReceiptImageProcessor): ReceiptImageProcessor

    @Binds
    abstract fun bindReceiptStorageUploader(implementation: SupabaseReceiptStorage): ReceiptStorageUploader

    @Binds
    abstract fun bindScanRepository(implementation: ScanRepositoryImpl): ScanRepository

    @Binds
    abstract fun bindInventoryRepository(implementation: SupabaseInventoryRepository): InventoryRepository

    @Binds
    abstract fun bindFoodRepository(implementation: SupabaseFoodRepository): FoodRepository

    @Binds
    abstract fun bindIngredientRepository(implementation: SupabaseIngredientRepository): IngredientRepository

    @Binds
    abstract fun bindReportRepository(implementation: SupabaseReportRepository): ReportRepository
}
