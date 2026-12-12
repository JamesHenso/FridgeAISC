package com.fridgewise.app.feature.inventory.data

import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.data.remote.FridgeApiService
import com.fridgewise.app.domain.model.FridgeError
import com.fridgewise.app.domain.usecase.LoadFridgeWorkspaceUseCase
import com.fridgewise.app.feature.ingredient.IngredientImageLookup
import com.fridgewise.app.feature.ingredient.IngredientImageResolver
import com.fridgewise.app.feature.inventory.domain.DEFAULT_FOOD_CATEGORY
import com.fridgewise.app.feature.inventory.domain.ExpirySource
import com.fridgewise.app.feature.inventory.domain.FoodDetail
import com.fridgewise.app.feature.inventory.domain.FoodEdit
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.feature.inventory.domain.FoodMetadataUpdate
import com.fridgewise.app.feature.inventory.domain.FoodRepository
import com.fridgewise.app.feature.inventory.domain.STOCK_EVENT_PAGE_SIZE
import com.fridgewise.app.feature.inventory.domain.StockMutationRequest
import com.fridgewise.app.feature.inventory.domain.StockMutationResult
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import retrofit2.HttpException
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseFoodRepository internal constructor(
    private val clientProvider: SupabaseClientProvider,
    private val api: FridgeApiService,
    private val loadWorkspace: LoadFridgeWorkspaceUseCase,
    private val ingredientImageLookup: IngredientImageLookup,
) : FoodRepository {
    @Inject
    constructor(
        clientProvider: SupabaseClientProvider,
        api: FridgeApiService,
        loadWorkspace: LoadFridgeWorkspaceUseCase,
        ingredientImageResolver: IngredientImageResolver,
    ) : this(
        clientProvider = clientProvider,
        api = api,
        loadWorkspace = loadWorkspace,
        ingredientImageLookup = ingredientImageResolver,
    )

    internal constructor(
        clientProvider: SupabaseClientProvider,
        api: FridgeApiService,
        loadWorkspace: LoadFridgeWorkspaceUseCase,
    ) : this(
        clientProvider = clientProvider,
        api = api,
        loadWorkspace = loadWorkspace,
        ingredientImageLookup = IngredientImageResolver(clientProvider),
    )

    private val changes = MutableSharedFlow<String>(extraBufferCapacity = 8)
    override val inventoryChanges: SharedFlow<String> = changes.asSharedFlow()

    private val categoryLock = Mutex()
    private var cachedCategories: List<String>? = null

    override suspend fun getFoodDetail(foodId: String): FoodDetail =
        safely {
            val client = clientProvider.get()
            val foodDto =
                client
                    .from(FOODS)
                    .select(FOOD_COLUMNS) { filter { eq("id", foodId) } }
                    .decodeSingleOrNull<FoodDto>()
                    ?: throw FoodError.NotFound()
            val rawFood = foodDto.toDomain()
            val food =
                if (rawFood.imageUrl != null) {
                    rawFood
                } else {
                    val resolved =
                        ingredientImageLookup.resolve(
                            ingredientId = foodDto.ingredientId,
                            names = listOfNotNull(foodDto.name, foodDto.rawName),
                        )
                    if (resolved == null) {
                        rawFood
                    } else {
                        rawFood.copy(
                            imageUrl = resolved.imageUrl,
                            imageAsset = rawFood.imageAsset ?: resolved.imageAsset,
                        )
                    }
                }
            coroutineScope {
                val events =
                    async {
                        client
                            .from(STOCK_EVENTS)
                            .select(Columns.list(EVENT_COLUMNS)) {
                                filter { eq("food_id", foodId) }
                                order("created_at", Order.DESCENDING)
                                limit(STOCK_EVENT_PAGE_SIZE.toLong())
                            }.decodeList<StockEventDto>()
                    }
                val members =
                    async {
                        client.postgrest
                            .rpc(GET_FRIDGE_MEMBERS, buildJsonObject { put("p_fridge_id", food.fridgeId) })
                            .decodeList<FridgeMemberDto>()
                    }
                val workspace = async { loadWorkspace().getOrElse { throw it } }
                val today = async { today() }
                val names =
                    members.await().associate {
                        it.userId to
                            (it.name?.takeIf(String::isNotBlank) ?: "Thành viên")
                    }
                val fridge =
                    workspace.await().fridges.firstOrNull { it.id == food.fridgeId } ?: throw FoodError.NotFound()
                FoodDetail(
                    food = food,
                    events = events.await().mapNotNull { it.toDomain(names) },
                    role = fridge.role,
                    today = today.await(),
                )
            }
        }

    override suspend fun updateDetails(
        foodId: String,
        edit: FoodEdit,
    ): FoodMetadataUpdate =
        safely {
            val body = updateBody(foodId, edit)
            val previousPrice = (edit as? FoodEdit.SetPrice)?.priceVnd
            val result =
                clientProvider
                    .get()
                    .postgrest
                    .rpc(UPDATE_FOOD_DETAILS, body)
                    .decodeAs<FoodMetadataUpdateDto>()
                    .toDomain(previousPrice)
            emitChange(foodId)
            result
        }

    override suspend fun changeStock(
        foodId: String,
        request: StockMutationRequest,
        idempotencyKey: String,
    ): StockMutationResult =
        safely {
            val result =
                clientProvider
                    .get()
                    .postgrest
                    .rpc(
                        MUTATE_FOOD_STOCK,
                        buildJsonObject {
                            put("p_food_id", foodId)
                            put("p_action", request.action.name)
                            put("p_delta_qty_display", request.delta)
                            put("p_reason", request.reason)
                            put("p_idempotency_key", idempotencyKey)
                        },
                    ).decodeAs<StockMutationDto>()
                    .toDomain()
            emitChange(foodId)
            result
        }

    override suspend fun getCategories(): List<String> =
        categoryLock.withLock {
            cachedCategories ?: safely { loadCategories() }.also { cachedCategories = it }
        }

    private suspend fun loadCategories(): List<String> {
        val names = sortedSetOf<String>()
        var offset = 0L
        while (true) {
            val page =
                clientProvider
                    .get()
                    .from(INGREDIENTS)
                    .select(Columns.list("category")) {
                        filter { eq("is_active", true) }
                        order("category", Order.ASCENDING)
                        range(offset..(offset + CATEGORY_PAGE_SIZE - 1))
                    }.decodeList<IngredientCategoryDto>()
            page.mapNotNullTo(names) { it.category?.trim()?.takeIf(String::isNotEmpty) }
            if (page.size < CATEGORY_PAGE_SIZE) break
            offset += CATEGORY_PAGE_SIZE
        }
        names.remove(DEFAULT_FOOD_CATEGORY)
        return names.toList() + DEFAULT_FOOD_CATEGORY
    }

    private suspend fun emitChange(foodId: String) {
        // Fridge id is not in every RPC payload; the dashboard only needs "something changed".
        changes.emit(foodId)
    }

    private suspend fun today(): LocalDate {
        val zone =
            try {
                ZoneId.of(api.getSettings().data.timezone)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ZoneId.of(DEFAULT_ZONE)
            }
        return LocalDate.now(zone)
    }

    private suspend fun <T> safely(block: suspend () -> T): T =
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: FoodError) {
            throw error
        } catch (error: PostgrestRestException) {
            throw FoodErrorMapper.map(error.code, error.error, error.statusCode)
        } catch (error: RestException) {
            throw FoodErrorMapper.map(null, error.error, error.statusCode)
        } catch (error: FridgeError.Unauthorized) {
            throw FoodError.Unauthorized()
        } catch (error: FridgeError.Network) {
            throw FoodError.Network()
        } catch (error: FridgeError.Forbidden) {
            throw FoodError.NotFound()
        } catch (error: HttpException) {
            throw FoodErrorMapper.map(null, null, error.code())
        } catch (error: HttpRequestException) {
            throw FoodError.Network()
        } catch (error: IOException) {
            throw FoodError.Network()
        } catch (error: Exception) {
            throw FoodError.Unknown()
        }

    companion object {
        private const val FOODS = "foods"
        private const val STOCK_EVENTS = "stock_events"
        private const val INGREDIENTS = "ingredients"
        private const val GET_FRIDGE_MEMBERS = "get_fridge_members"
        private const val UPDATE_FOOD_DETAILS = "update_food_details"
        private const val MUTATE_FOOD_STOCK = "mutate_food_stock"
        private const val CATEGORY_PAGE_SIZE = 1000
        private const val DEFAULT_ZONE = "Asia/Ho_Chi_Minh"

        private val FOOD_COLUMNS =
            Columns.raw(
                "id,fridge_id,ingredient_id,name,raw_name,fallback_category," +
                    "initial_qty_display,qty_display,unit_display,conversion_status," +
                    "expiry_date,expiry_source,purchased_at,price_vnd,settled_value_vnd," +
                    "status,updated_at,ingredient:ingredients(category,image_url)",
            )

        private val EVENT_COLUMNS =
            listOf("id", "event_type", "delta_qty_display", "unit_display", "actor_id", "reason", "created_at")

        /** Only the changed key is sent; absent keys = NULL = keep (contract §5.2). */
        internal fun updateBody(
            foodId: String,
            edit: FoodEdit,
        ): JsonObject =
            buildJsonObject {
                put("p_food_id", foodId)
                when (edit) {
                    is FoodEdit.Rename -> {
                        put("p_name", edit.name)
                    }

                    is FoodEdit.SetExpiry -> {
                        put("p_expiry_date", edit.date.toString())
                        put("p_expiry_source", ExpirySource.USER_INPUT.name)
                    }

                    FoodEdit.ClearExpiry -> {
                        put("p_clear_expiry", true)
                    }

                    is FoodEdit.SetCategory -> {
                        put("p_fallback_category", edit.category)
                    }

                    is FoodEdit.SetPrice -> {
                        put("p_price_vnd", edit.priceVnd)
                    }
                }
            }
    }
}
