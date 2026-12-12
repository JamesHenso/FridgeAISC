package com.fridgewise.app.feature.inventory.data

import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.data.remote.FridgeApiService
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.usecase.LoadFridgeWorkspaceUseCase
import com.fridgewise.app.feature.ingredient.IngredientImageResolver
import com.fridgewise.app.feature.inventory.domain.INVENTORY_EXPIRY_THRESHOLD_DAYS
import com.fridgewise.app.feature.inventory.domain.InventoryDashboard
import com.fridgewise.app.feature.inventory.domain.InventoryFood
import com.fridgewise.app.feature.inventory.domain.InventoryRepository
import com.fridgewise.app.feature.inventory.domain.InventorySummary
import com.fridgewise.app.feature.inventory.domain.ManualFood
import com.fridgewise.app.feature.inventory.domain.NoAccessibleFridgesException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import retrofit2.HttpException
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseInventoryRepository
    @Inject
    constructor(
        private val clientProvider: SupabaseClientProvider,
        private val api: FridgeApiService,
        private val loadWorkspace: LoadFridgeWorkspaceUseCase,
        private val ingredientImageResolver: IngredientImageResolver,
    ) : InventoryRepository {
        override suspend fun loadDashboard(): InventoryDashboard = safely { load() }

        override suspend fun addManualFood(
            fridgeId: String,
            food: ManualFood,
            idempotencyKey: String,
        ) {
            safely("Không thể lưu thực phẩm. Vui lòng thử lại.") {
                val params =
                    buildJsonObject {
                        put("p_fridge_id", fridgeId)
                        put("p_idempotency_key", idempotencyKey)
                        put(
                            "p_payload",
                            buildJsonObject {
                                put("name", food.name)
                                put("qty_display", food.quantity)
                                put("unit_display", food.unit)
                                food.expiryDate?.let { put("expiry_date", it.toString()) }
                                food.price?.let { put("price_vnd", it) }
                            },
                        )
                    }
                clientProvider.get().postgrest.rpc("add_manual_food", params)
            }
        }

        private suspend fun <T> safely(
            fallbackError: String = "Không thể tải dữ liệu tủ lạnh. Vui lòng thử lại.",
            block: suspend () -> T,
        ): T =
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: NoAccessibleFridgesException) {
                throw error
            } catch (error: FridgeError) {
                throw error
            } catch (error: Exception) {
                throw when {
                    error is IOException || error is HttpRequestException -> {
                        FridgeError.Network("Không thể kết nối. Kiểm tra mạng rồi thử lại.")
                    }

                    error is HttpException && error.code() == 401 -> {
                        FridgeError.Unauthorized("Phiên đăng nhập đã hết hạn. Hãy đăng nhập lại.")
                    }

                    error is HttpException && error.code() == 403 -> {
                        FridgeError.Forbidden("Bạn không còn quyền truy cập tủ này.")
                    }

                    error is RestException && error.statusCode == 401 -> {
                        FridgeError.Unauthorized("Phiên đăng nhập đã hết hạn. Hãy đăng nhập lại.")
                    }

                    error is RestException && error.statusCode == 403 -> {
                        FridgeError.Forbidden("Bạn không còn quyền truy cập tủ này.")
                    }

                    error is PostgrestRestException &&
                        (error.code == "42501" || error.error == "FORBIDDEN") -> {
                        FridgeError.Forbidden("Bạn không còn quyền truy cập tủ này.")
                    }

                    error is PostgrestRestException && error.error == "UNAUTHORIZED" -> {
                        FridgeError.Unauthorized("Phiên đăng nhập đã hết hạn. Hãy đăng nhập lại.")
                    }

                    else -> {
                        FridgeError.Unknown(fallbackError)
                    }
                }
            }

        private suspend fun load(verifyEmptyAccess: Boolean = true): InventoryDashboard {
            val workspace = loadWorkspace().getOrElse { throw it }
            if (workspace.fridges.isEmpty()) throw NoAccessibleFridgesException()
            val fridgeId = workspace.activeFridgeId ?: throw FridgeError.NotFound("Bạn chưa có tủ đang dùng.")
            val fridge =
                workspace.fridges.firstOrNull { it.id == fridgeId }
                    ?: throw FridgeError.Forbidden("Tủ đang chọn không còn quyền truy cập.")
            val settings = api.getSettings().data
            val today =
                LocalDate.now(
                    runCatching { ZoneId.of(settings.timezone) }.getOrDefault(ZoneId.of("Asia/Ho_Chi_Minh")),
                )
            val foods = mutableListOf<InventoryFoodDto>()
            var offset = 0L
            while (true) {
                val page =
                    clientProvider
                        .get()
                        .from(FOODS)
                        .select(columns = FOOD_COLUMNS) {
                            filter {
                                eq("fridge_id", fridgeId)
                                eq("status", "ACTIVE")
                            }
                            order("expiry_date", Order.ASCENDING, nullsFirst = false)
                            order("created_at", Order.ASCENDING)
                            order("id", Order.ASCENDING)
                            range(offset..(offset + PAGE_SIZE - 1))
                        }.decodeList<InventoryFoodDto>()
                foods += page
                if (page.size < PAGE_SIZE) break
                offset += PAGE_SIZE
            }
            if (foods.isEmpty() && verifyEmptyAccess) {
                val refreshedWorkspace = loadWorkspace().getOrElse { throw it }
                if (refreshedWorkspace.fridges.isEmpty()) throw NoAccessibleFridgesException()
                if (
                    refreshedWorkspace.activeFridgeId != fridgeId ||
                    refreshedWorkspace.fridges.none { it.id == fridgeId }
                ) {
                    return load(verifyEmptyAccess = false)
                }
            }
            val threshold = INVENTORY_EXPIRY_THRESHOLD_DAYS
            val rawActiveFoods = foods.map(InventoryFoodDto::toDomain)
            val activeFoods = enrichMissingFoodImages(rawActiveFoods)
            val expired = activeFoods.count { it.expiryDate?.isBefore(today) == true }
            val dueToday = activeFoods.count { it.expiryDate == today }
            val soon =
                activeFoods.count {
                    val expiry = it.expiryDate
                    expiry != null && expiry.isAfter(today) && !expiry.isAfter(today.plusDays(threshold.toLong()))
                }
            val stock = activeFoods.size - expired - dueToday - soon
            return InventoryDashboard(
                fridge,
                InventorySummary(activeFoods.size, stock, dueToday, soon, expired, today, threshold),
                activeFoods,
            )
        }

        private suspend fun enrichMissingFoodImages(foods: List<InventoryFood>): List<InventoryFood> {
            if (foods.none { it.imageUrl == null }) return foods
            return foods.map { food ->
                if (food.imageUrl != null) {
                    food
                } else {
                    val match =
                        ingredientImageResolver.resolve(
                            names = listOfNotNull(food.name, food.rawName),
                        )
                    if (match == null) {
                        food
                    } else {
                        food.copy(
                            category =
                                if (food.category == "Khác" && !match.category.isNullOrBlank()) {
                                    match.category
                                } else {
                                    food.category
                                },
                            imageUrl = match.imageUrl,
                            imageAsset = food.imageAsset ?: match.imageAsset,
                        )
                    }
                }
            }
        }

        companion object {
            private const val PAGE_SIZE = 1000
            private const val FOODS = "foods"
            private val FOOD_COLUMNS =
                Columns.raw(
                    "id,fridge_id,name,raw_name,qty_display,unit_display,expiry_date,fallback_category,ingredient:ingredients(category,image_url)",
                )
        }
    }
