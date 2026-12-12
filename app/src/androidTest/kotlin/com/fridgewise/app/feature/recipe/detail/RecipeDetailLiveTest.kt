package com.fridgewise.app.feature.recipe.detail

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewise.app.MainActivity
import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.data.FridgeRepositoryImpl
import com.fridgewise.app.data.remote.SupabaseAuthSessionProvider
import com.fridgewise.app.di.NetworkModule
import com.fridgewise.app.domain.usecase.LoadFridgeWorkspaceUseCase
import com.fridgewise.app.feature.inventory.data.SupabaseFoodRepository
import com.fridgewise.app.feature.inventory.domain.StockEventType
import com.fridgewise.app.feature.inventory.domain.StockMutationRequest
import com.fridgewise.app.feature.recipe.data.SupabaseRecipeRepositoryImpl
import com.fridgewise.app.feature.recipe.data.remote.SupabaseRecipeRemoteDataSource
import com.fridgewise.app.feature.recipe.domain.model.IngredientAvailability
import com.fridgewise.app.feature.recipe.domain.model.RecipeAvailability
import com.fridgewise.app.feature.recipe.domain.model.RecipeDetailError
import com.fridgewise.app.feature.recipe.domain.model.RecipeDetailException
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * FW-F16-C — kiểm thử tích hợp chi tiết công thức trên Supabase thật
 * (contract F16_RECIPE_DETAIL.md: D1–D9, RPC get_recipe_availability).
 *
 * Công thức cố định: "Miến gà trộn" (12 dòng nguyên liệu, khẩu phần gốc 2):
 *  - A = Thịt gà luộc, cần 200 g  (đủ lượng → AVAILABLE; 2× khẩu phần → INSUFFICIENT)
 *  - B = Cà rốt,       cần 50 g   (gieo 20 g → INSUFFICIENT, thiếu 30)
 *  - C = Khô bò,       cần 50 g   (lô hết hạn → MISSING + expired_in_fridge)
 *  - D = Dưa leo,      cần 50 g   (lô đơn vị không quy đổi → POSSIBLY_AVAILABLE)
 *  - E6 = Miến,        cần 80 g   (lô không ingredient_id → không tính, vẫn MISSING)
 *
 * Chạy khi thiết bị đã đăng nhập tài khoản test và backend Express chạy ở máy host:
 * `./gradlew.bat connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.fridgewise.app.feature.recipe.detail.RecipeDetailLiveTest -Pandroid.testInstrumentationRunnerArguments.f16Live=true`
 *
 * Mọi ghi đi vào tủ tạm (và tủ tạm thứ hai cho E5), cả hai xóa trong `finally`;
 * tủ đang dùng được khôi phục lại.
 */
class RecipeDetailLiveTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val provider = SupabaseClientProvider()
    private val client get() = provider.get()
    private val json = NetworkModule.provideJson()
    private val api by lazy {
        val http = NetworkModule.provideOkHttpClient(SupabaseAuthSessionProvider(provider))
        NetworkModule.provideFridgeApiService(NetworkModule.provideRetrofit(http, json))
    }
    private val fridges by lazy { FridgeRepositoryImpl(api, json) }
    private val foods by lazy { SupabaseFoodRepository(provider, api, LoadFridgeWorkspaceUseCase(fridges)) }
    private val recipes by lazy {
        SupabaseRecipeRepositoryImpl(
            SupabaseRecipeRemoteDataSource(provider),
            SupabaseAuthSessionProvider(provider),
        )
    }

    @Test
    fun availabilityAcrossSeedingsErrorsAndUi() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("f16Live") == "true")
        runBlocking {
            val session = withTimeout(20_000) { client.auth.sessionStatus.first { it !is SessionStatus.Initializing } }
            assertTrue("Đăng nhập tài khoản test trên thiết bị trước khi chạy", session is SessionStatus.Authenticated)
        }
        val original = runBlocking { fridges.getActiveFridgeId().getOrThrow() }
        val suffix = UUID.randomUUID().toString().take(8)
        val temp = runBlocking { fridges.createFridge("F16 QA $suffix", UUID.randomUUID().toString()).getOrThrow() }
        var otherFridgeId: String? = null
        try {
            assertEquals(temp.id, runBlocking { fridges.setActiveFridgeId(temp.id).getOrThrow() })
            Log.i(TAG, "recipe=${RECIPE_NAME} id=$RECIPE_ID lines=$TOTAL_LINES tempFridge=${temp.id}")

            happyEmptyFridge(temp.id)
            happySeeded(temp.id)
            servingsScaling()
            expiredLotIsExcluded(temp.id)
            unmeasurableLotIsPossibly(temp.id)
            consumedLotDoesNotCount(temp.id)
            errorMappings()
            otherFridgeId = otherFridgeIsolation(temp.id)
            manualFoodWithoutIngredientNeverMatches(temp.id)

            uiSmoke()
        } finally {
            runBlocking {
                try {
                    assertEquals(original, fridges.setActiveFridgeId(original).getOrThrow())
                } finally {
                    otherFridgeId?.let { client.from("fridges").delete { filter { eq("id", it) } } }
                    client.from("fridges").delete { filter { eq("id", temp.id) } }
                    val remaining = fridges.getFridges().getOrThrow()
                    assertTrue(remaining.none { it.id == temp.id || it.id == otherFridgeId })
                    Log.i(TAG, "temporaryTestFridgesDeleted=true activeRestored=$original")
                }
            }
        }
    }

    /** H1: tủ rỗng → OK, mọi dòng MISSING; chi tiết món khớp dữ liệu seed trong DB. */
    private fun happyEmptyFridge(fridgeId: String) =
        runBlocking {
            val result = recipes.getRecipeAvailability(RECIPE_ID, servings = null)
            assertTrue("Mong đợi Matched, nhận $result", result is RecipeAvailability.Matched)
            val matched = result as RecipeAvailability.Matched
            assertEquals(fridgeId, matched.fridgeId)
            assertEquals(BASE_SERVINGS, matched.baseServings)
            assertEquals(TOTAL_LINES, matched.items.size)
            assertTrue(matched.items.all { it.availability == IngredientAvailability.MISSING })
            // Dòng estimate (không định lượng) cũng MISSING khi tủ chưa có lô nào.
            val raw = rawAvailability(RECIPE_ID, servings = null, fridgeId = fridgeId)
            val missingInSummary = raw["summary"]?.let { (it as JsonObject)["missing"] }
            assertNotNull(missingInSummary)

            val recipe = recipes.getRecipeDetail(RECIPE_ID)
            assertEquals(RECIPE_NAME, recipe.name)
            assertEquals(BASE_SERVINGS, recipe.servings)
            assertEquals("Thịt gà", recipe.category)
            assertEquals(TOTAL_LINES, recipe.ingredientItems.size)
            val lineA = recipe.ingredientItems.single { it.id == LINE_A }
            assertEquals("Thịt gà luộc", lineA.name)
            assertEquals(200.0, lineA.quantityNum!!, 0.0001)
            assertEquals("g", lineA.unitText)
            assertEquals(1, recipe.instructions.size)
            assertTrue(recipe.preparation.isNotBlank())
            Log.i(TAG, "h1_emptyFridge=pass items=${matched.items.size} allMissing=true detail=Miến gà trộn")
        }

    /** H2: A đủ → AVAILABLE; B thiếu → INSUFFICIENT với missing_qty_base đúng. */
    private fun happySeeded(fridgeId: String) =
        runBlocking {
            addLot(fridgeId, "Thịt gà luộc F16", qty = 250, unit = "g", ingredientId = ING_A)
            addLot(fridgeId, "Cà rốt F16", qty = 20, unit = "g", ingredientId = ING_B)
            val matched = availability() as RecipeAvailability.Matched
            val a = matched.items.single { it.recipeIngredientId == LINE_A }
            val b = matched.items.single { it.recipeIngredientId == LINE_B }
            assertEquals(IngredientAvailability.AVAILABLE, a.availability)
            assertEquals(200.0, a.requiredQtyBase!!, 0.0001)
            assertEquals(250.0, a.availableQtyBase!!, 0.0001)
            assertEquals(IngredientAvailability.INSUFFICIENT, b.availability)
            assertEquals(50.0, b.requiredQtyBase!!, 0.0001)
            assertEquals(30.0, b.missingQtyBase!!, 0.0001)
            Log.i(
                TAG,
                "h2_seeded=pass A=AVAILABLE have=${a.availableQtyBase} B=INSUFFICIENT missing=${b.missingQtyBase}",
            )
        }

    /** H3: khẩu phần ×2 → required nhân đôi; A 250 g < 400 g → INSUFFICIENT thiếu 150. */
    private fun servingsScaling() =
        runBlocking {
            val matched = availability(servings = BASE_SERVINGS * 2) as RecipeAvailability.Matched
            assertEquals(BASE_SERVINGS * 2, matched.servings)
            val a = matched.items.single { it.recipeIngredientId == LINE_A }
            val b = matched.items.single { it.recipeIngredientId == LINE_B }
            assertEquals(IngredientAvailability.INSUFFICIENT, a.availability)
            assertEquals(400.0, a.requiredQtyBase!!, 0.0001)
            assertEquals(150.0, a.missingQtyBase!!, 0.0001)
            assertEquals(100.0, b.requiredQtyBase!!, 0.0001)
            assertEquals(80.0, b.missingQtyBase!!, 0.0001)
            Log.i(
                TAG,
                "h3_servings2x=pass A_required=${a.requiredQtyBase} A_missing=${a.missingQtyBase} B_missing=${b.missingQtyBase}",
            )
        }

    /** E1: lô hết hạn bị loại khỏi phần "có"; dòng báo MISSING + expired_in_fridge. */
    private fun expiredLotIsExcluded(fridgeId: String) =
        runBlocking {
            val yesterday = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusDays(1).toString()
            addLot(fridgeId, "Khô bò F16", qty = 60, unit = "g", ingredientId = ING_C, expiryDate = yesterday)
            val matched = availability() as RecipeAvailability.Matched
            val c = matched.items.single { it.recipeIngredientId == LINE_C }
            assertEquals(IngredientAvailability.MISSING, c.availability)
            assertTrue(c.expiredInFridge)
            Log.i(TAG, "e1_expiredExcluded=pass availability=${c.availability} expiredInFridge=${c.expiredInFridge}")
        }

    /** E2: lô đơn vị không quy đổi (qty_base null) → POSSIBLY_AVAILABLE ("Chưa rõ định lượng"). */
    private fun unmeasurableLotIsPossibly(fridgeId: String) =
        runBlocking {
            addLot(fridgeId, "Dưa leo F16", qty = 1, unit = "bó", ingredientId = ING_D)
            val matched = availability() as RecipeAvailability.Matched
            val d = matched.items.single { it.recipeIngredientId == LINE_D }
            assertEquals(IngredientAvailability.POSSIBLY_AVAILABLE, d.availability)
            Log.i(TAG, "e2_unmeasurable=pass availability=${d.availability}")
        }

    /** E3: lô bị dùng hết không còn tính — B quay lại MISSING, sau đó gieo lại cho phần UI. */
    private fun consumedLotDoesNotCount(fridgeId: String) =
        runBlocking {
            val lotB = foodId(fridgeId, "Cà rốt F16")
            foods.changeStock(
                lotB,
                StockMutationRequest(StockEventType.CONSUME, BigDecimal(20), null),
                UUID.randomUUID().toString(),
            )
            val matched = availability() as RecipeAvailability.Matched
            val b = matched.items.single { it.recipeIngredientId == LINE_B }
            assertEquals(IngredientAvailability.MISSING, b.availability)
            addLot(fridgeId, "Cà rốt F16", qty = 20, unit = "g", ingredientId = ING_B)
            val reseeded = availability() as RecipeAvailability.Matched
            assertEquals(
                IngredientAvailability.INSUFFICIENT,
                reseeded.items.single { it.recipeIngredientId == LINE_B }.availability,
            )
            Log.i(TAG, "e3_consumedExcluded=pass backToMissing=true reseeded=INSUFFICIENT")
        }

    /** E4: lỗi ánh xạ qua repository và RPC thô. */
    private fun errorMappings() =
        runBlocking {
            expectDetailError(RecipeDetailError.InvalidServings) {
                recipes.getRecipeAvailability(RECIPE_ID, servings = 0)
            }
            expectDetailError(RecipeDetailError.NotFound) {
                recipes.getRecipeAvailability(UUID.randomUUID().toString(), servings = null)
            }
            expectDetailError(RecipeDetailError.NotFound) {
                recipes.getRecipeDetail(UUID.randomUUID().toString())
            }
            // Tủ người khác / không là thành viên: repository không truyền p_fridge_id,
            // kiểm chứng RPC thô trả lỗi FORBIDDEN như SQL định nghĩa.
            try {
                rawAvailability(RECIPE_ID, servings = null, fridgeId = UUID.randomUUID().toString())
                fail("Mong đợi lỗi FORBIDDEN cho tủ không phải thành viên")
            } catch (error: RestException) {
                assertTrue(error.message.orEmpty().contains("FORBIDDEN"))
            }
            Log.i(TAG, "e4_errors=pass invalidServings=true notFound=true forbidden=true")
        }

    /** E5: lô A trong tủ KHÁC không tính cho tủ đang dùng. Trả về id tủ tạm thứ hai. */
    private fun otherFridgeIsolation(activeFridgeId: String): String =
        runBlocking {
            val other = fridges.createFridge("F16 QA other", UUID.randomUUID().toString()).getOrThrow()
            try {
                addLot(other.id, "Thịt gà F16 khác", qty = 500, unit = "g", ingredientId = ING_A)
                val matched = availability() as RecipeAvailability.Matched
                assertEquals(activeFridgeId, matched.fridgeId)
                val a = matched.items.single { it.recipeIngredientId == LINE_A }
                assertEquals(IngredientAvailability.AVAILABLE, a.availability)
                // Vẫn chỉ 250 g của tủ đang dùng — 500 g trong tủ kia không cộng vào.
                assertEquals(250.0, a.availableQtyBase!!, 0.0001)
                Log.i(TAG, "e5_isolation=pass have=${a.availableQtyBase} otherFridgeIgnored=true")
                other.id
            } catch (error: Throwable) {
                runBlocking { client.from("fridges").delete { filter { eq("id", other.id) } } }
                throw error
            }
        }

    /** E6 (đã biết): món nhập tay không ingredient_id không bao giờ khớp dòng công thức. */
    private fun manualFoodWithoutIngredientNeverMatches(fridgeId: String) =
        runBlocking {
            // Cùng tên "Miến" như dòng công thức, đủ 100 g > 80 g cần — vẫn không tính.
            addLot(fridgeId, "Miến", qty = 100, unit = "g", ingredientId = null)
            val matched = availability() as RecipeAvailability.Matched
            val mien = matched.items.single { it.recipeIngredientId == LINE_MIEN }
            assertEquals(IngredientAvailability.MISSING, mien.availability)
            Log.i(TAG, "e6_noIngredientId=pass manualLotIgnored=true availability=${mien.availability}")
        }

    /** UI: pantry tabs, ghi chú, stepper khẩu phần, tick chỉ ở tab NEED. */
    private fun uiSmoke() {
        ActivityScenario.launch(MainActivity::class.java).use {
            openRecipeDetail()

            // HAVE = A (AVAILABLE) + D (POSSIBLY_AVAILABLE); NEED = 10 dòng còn lại.
            awaitTag("recipeIngredientsHeaderCounter")
            await("Tủ đã có 2/12")
            await("Đang có (2)")
            await("Cần thêm (10)")
            screenshot("f16c-01-detail-need.png")
            Log.i(TAG, "ui_counters=pass have=2 need=10")

            // Tab NEED mặc định: B báo thiếu, C báo hết hạn; không có tick trên tab HAVE.
            awaitTag("recipeIngredientNote_$LINE_B")
            await("Có 20 g, cần thêm 30 g")
            awaitTag("recipeIngredientNote_$LINE_C")
            await("Có trong tủ nhưng đã hết hạn")

            clickTag("recipePantryTabHave")
            awaitTag("recipeIngredientNote_$LINE_D")
            await("Chưa rõ định lượng")
            assertTrue(
                compose
                    .onAllNodes(
                        hasTestTag("recipeIngredientTick_$LINE_A"),
                        useUnmergedTree = true,
                    ).fetchSemanticsNodes()
                    .isEmpty(),
            )
            screenshot("f16c-02-detail-have.png")

            // Stepper +1 → 3 người: A lật sang NEED (cần 300 > có 250), số lượng scale.
            clickTag("recipeDetailServingsPlus")
            await("3 người")
            await("Đang có (1)")
            await("Cần thêm (11)")
            screenshot("f16c-03-servings-3.png")
            Log.i(TAG, "ui_stepper=pass servings=3 have=1 need=11")

            // Tick chỉ có trên tab NEED: đánh dấu B → "Đã chuẩn bị 1/11".
            clickTag("recipePantryTabNeed")
            awaitTag("recipeIngredientTick_$LINE_B")
            clickTag("recipeIngredientTick_$LINE_B")
            awaitTag("recipeNeedPrepProgress")
            await("Đã chuẩn bị 1/11")
            screenshot("f16c-04-need-ticked.png")
            Log.i(TAG, "ui_tick=pass prepared=1/11 needOnly=true")
        }
    }

    private fun openRecipeDetail() {
        compose.waitUntil(TIMEOUT) { compose.onNodeWithTag("fwNav_recipes").isDisplayed() }
        compose.onNodeWithTag("fwNav_recipes").performClick()
        clickTag("recipeTopSearchBtn")
        awaitTag("recipeSearchInput")
        compose.onNodeWithTag("recipeSearchInput").performTextInput(RECIPE_NAME)
        compose.onNodeWithTag("recipeSearchInput").performImeAction()
        // Thẻ kết quả: dạng showcase (recipeCard_) hoặc lưới (recipeGridCard_).
        compose.waitUntil(TIMEOUT) {
            compose
                .onAllNodes(
                    hasTestTag("recipeCard_$RECIPE_ID") or hasTestTag("recipeGridCard_$RECIPE_ID"),
                    useUnmergedTree = true,
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        val cardTag =
            if (compose
                    .onAllNodes(
                        hasTestTag("recipeCard_$RECIPE_ID"),
                        useUnmergedTree = true,
                    ).fetchSemanticsNodes()
                    .isNotEmpty()
            ) {
                "recipeCard_$RECIPE_ID"
            } else {
                "recipeGridCard_$RECIPE_ID"
            }
        clickTag(cardTag)
    }

    private fun availability(servings: Int? = null): RecipeAvailability =
        runBlocking { recipes.getRecipeAvailability(RECIPE_ID, servings = servings) }

    private fun rawAvailability(
        recipeId: String,
        servings: Int?,
        fridgeId: String,
    ): JsonObject =
        runBlocking {
            client.postgrest
                .rpc(
                    "get_recipe_availability",
                    buildJsonObject {
                        put("p_recipe_id", recipeId)
                        servings?.let { put("p_servings", it) }
                        put("p_fridge_id", fridgeId)
                    },
                ).decodeAs<JsonObject>()
        }

    private fun addLot(
        fridgeId: String,
        name: String,
        qty: Int,
        unit: String,
        ingredientId: String?,
        expiryDate: String? = null,
    ): String =
        runBlocking {
            client.postgrest.rpc(
                "add_manual_food",
                buildJsonObject {
                    put("p_fridge_id", fridgeId)
                    put("p_idempotency_key", UUID.randomUUID().toString())
                    put(
                        "p_payload",
                        buildJsonObject {
                            put("name", name)
                            put("qty_display", qty)
                            put("unit_display", unit)
                            ingredientId?.let { put("ingredient_id", it) }
                            expiryDate?.let { put("expiry_date", it) }
                        },
                    )
                },
            )
            client
                .from("foods")
                .select(Columns.list("id")) {
                    filter {
                        eq("fridge_id", fridgeId)
                        eq("name", name)
                    }
                }.decodeList<IdRow>()
                .last()
                .id
        }

    private fun foodId(
        fridgeId: String,
        name: String,
    ): String =
        runBlocking {
            client
                .from("foods")
                .select(Columns.list("id")) {
                    filter {
                        eq("fridge_id", fridgeId)
                        eq("name", name)
                    }
                }.decodeList<IdRow>()
                .last()
                .id
        }

    private inline fun expectDetailError(
        expected: RecipeDetailError,
        block: () -> Unit,
    ) {
        try {
            block()
        } catch (error: RecipeDetailException) {
            assertEquals("Mong đợi $expected, nhận ${error.error}", expected, error.error)
            return
        }
        fail("Mong đợi $expected nhưng thao tác thành công")
    }

    private fun await(text: String) =
        compose.waitUntil(TIMEOUT) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun awaitTag(tag: String) =
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

    private fun clickTag(tag: String) {
        awaitTag(tag)
        val node = compose.onNodeWithTag(tag, useUnmergedTree = true)
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    /** Chụp toàn màn hình vào filesDir/f16c-ui-evidence (pull về docs/evidence/f16/c). */
    private fun screenshot(name: String) {
        compose.waitForIdle()
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "f16c-ui-evidence")
        directory.mkdirs()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        File(directory, name).outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    @Serializable
    private data class IdRow(
        val id: String,
    )

    private companion object {
        const val TAG = "F16C_EVIDENCE"
        const val TIMEOUT = 30_000L
        const val RECIPE_ID = "00c96c89-cbe0-4c78-9e17-838eb97e013b"
        const val RECIPE_NAME = "Miến gà trộn"
        const val BASE_SERVINGS = 2
        const val TOTAL_LINES = 12

        // recipe_ingredients.id / ingredients.id của các dòng dùng trong test.
        const val LINE_A = "bfb89075-d155-4223-a826-ed44085a4734" // Thịt gà luộc 200 g
        const val LINE_B = "8314b3c8-cf62-4ced-885b-dedc383b04ca" // Cà rốt 50 g
        const val LINE_C = "0b65dc77-272d-44cc-8179-d7e477536944" // Khô bò 50 g
        const val LINE_D = "c25369bb-2a14-49ed-9f34-c3de5c193241" // Dưa leo 50 g
        const val LINE_MIEN = "e0b98079-4c85-4862-853b-54ab9454cff8" // Miến 80 g
        const val ING_A = "ba3f5315-1645-4337-ae96-3ab88772c80c"
        const val ING_B = "1385e6d5-8c2d-4751-bd49-2d16b217a9e9"
        const val ING_C = "3b022b23-ccac-49ce-a0a5-d58f80eb4fca"
        const val ING_D = "23dbe71e-2d26-4516-a195-f41a21792c19"
    }
}
