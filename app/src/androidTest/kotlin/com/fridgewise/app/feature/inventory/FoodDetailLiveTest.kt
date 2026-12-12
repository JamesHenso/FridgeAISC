package com.fridgewise.app.feature.inventory

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewise.app.MainActivity
import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.data.FridgeRepositoryImpl
import com.fridgewise.app.data.remote.SupabaseAuthSessionProvider
import com.fridgewise.app.di.NetworkModule
import com.fridgewise.app.domain.usecase.LoadFridgeWorkspaceUseCase
import com.fridgewise.app.feature.inventory.data.SupabaseFoodRepository
import com.fridgewise.app.feature.inventory.detail.FoodDetailTags
import com.fridgewise.app.feature.inventory.detail.FoodSheet
import com.fridgewise.app.feature.inventory.domain.FoodEdit
import com.fridgewise.app.feature.inventory.domain.FoodError
import com.fridgewise.app.feature.inventory.domain.FoodStatus
import com.fridgewise.app.feature.inventory.domain.StockEventType
import com.fridgewise.app.feature.inventory.domain.StockMutationRequest
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
 * FW-F23-C — kiểm thử tích hợp trên Supabase thật (contract F23 §7.6 + §7.7).
 *
 * Chạy khi thiết bị đã đăng nhập tài khoản test và backend Express chạy ở máy host:
 * `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.fridgewise.app.feature.inventory.FoodDetailLiveTest -Pandroid.testInstrumentationRunnerArguments.f23Live=true`
 *
 * Test tạo một tủ tạm, ghi dữ liệu vào đó rồi xóa cả tủ ở `finally` (cascade xóa lô và ledger),
 * nên không đụng vào dữ liệu của tủ đang dùng.
 */
class FoodDetailLiveTest {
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

    @Test
    fun editsConsumesRecountsAndDiscardsLotThroughUiAndServerRejectsInvalidWrites() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("f23Live") == "true")
        runBlocking {
            val session = withTimeout(20_000) { client.auth.sessionStatus.first { it !is SessionStatus.Initializing } }
            assertTrue("Đăng nhập tài khoản test trên thiết bị trước khi chạy", session is SessionStatus.Authenticated)
        }
        val original = runBlocking { fridges.getActiveFridgeId().getOrThrow() }
        val suffix = UUID.randomUUID().toString().take(8)
        val temp = runBlocking { fridges.createFridge("F23 QA $suffix", UUID.randomUUID().toString()).getOrThrow() }
        try {
            assertEquals(temp.id, runBlocking { fridges.setActiveFridgeId(temp.id).getOrThrow() })
            val uiLot = addLot(temp.id, "Sữa chua F23", qty = 4, unit = "hộp", price = 45_000)
            val apiLot = addLot(temp.id, "Phô mai F23", qty = 2, unit = "miếng", price = 20_000)

            serverRules(apiLot)
            uiSmoke(temp.name, uiLot)
        } finally {
            runBlocking {
                try {
                    assertEquals(original, fridges.setActiveFridgeId(original).getOrThrow())
                } finally {
                    client.from("fridges").delete { filter { eq("id", temp.id) } }
                    assertTrue(fridges.getFridges().getOrThrow().none { it.id == temp.id })
                    Log.i(TAG, "temporaryTestFridgeDeleted=true")
                }
            }
        }
    }

    /** §7.6: sửa giá khi lô còn nguyên, idempotency, khóa giá, chặn ghi lô không ACTIVE — qua repository thật. */
    private fun serverRules(foodId: String) =
        runBlocking {
            // Happy path API: sửa giá khi lô chưa dùng phần nào (§9 Q1).
            assertEquals(25_000L, foods.updateDetails(foodId, FoodEdit.SetPrice(25_000)).priceVnd)

            // Idempotency: cùng key + cùng payload ⇒ chỉ 1 event, kết quả giống nhau.
            val key = UUID.randomUUID().toString()
            val consumeOne = StockMutationRequest(StockEventType.CONSUME, BigDecimal.ONE, null)
            val first = foods.changeStock(foodId, consumeOne, key)
            val replay = foods.changeStock(foodId, consumeOne, key)
            assertEquals(first, replay)
            assertEquals(0, BigDecimal.ONE.compareTo(replay.qty))
            assertEquals(1, events(foodId).count { it.type == "CONSUME" })

            // Edge 1: cùng key, khác payload ⇒ IDEMPOTENCY_KEY_CONFLICT, không ghi gì.
            expect<FoodError.Conflict> {
                foods.changeStock(foodId, consumeOne.copy(delta = BigDecimal("0.5")), key)
            }
            // Edge 2: lô đã dùng một phần ⇒ PRICE_LOCKED.
            expect<FoodError.PriceLocked> { foods.updateDetails(foodId, FoodEdit.SetPrice(30_000)) }
            // Edge 3: dùng nhiều hơn lượng còn ⇒ INSUFFICIENT_STOCK (client bỏ qua kiểm tra, server vẫn chặn).
            expect<FoodError.InsufficientStock> {
                foods.changeStock(foodId, consumeOne.copy(delta = BigDecimal(5)), UUID.randomUUID().toString())
            }

            // Bỏ đi toàn bộ phần còn lại ⇒ DISCARDED, settled = price.
            val discarded =
                foods.changeStock(
                    foodId,
                    StockMutationRequest(StockEventType.DISCARD, BigDecimal.ONE, "SPOILED"),
                    UUID.randomUUID().toString(),
                )
            assertEquals(FoodStatus.DISCARDED, discarded.status)
            val row = lot(foodId)
            assertEquals("DISCARDED", row.status)
            assertEquals(25_000L, row.settledValueVnd)

            // Edge 4: lô đã bỏ đi ⇒ cả 2 RPC đều từ chối (migration 20261130000001 chặn update_food_details).
            expect<FoodError.NotActive> { foods.updateDetails(foodId, FoodEdit.Rename("Tên mới")) }
            expect<FoodError.NotActive> {
                foods.changeStock(foodId, consumeOne, UUID.randomUUID().toString())
            }
            assertEquals(
                listOf("DISCARD", "CONSUME", "PURCHASE"),
                events(foodId).map { it.type },
            )
            Log.i(
                TAG,
                "serverRules=pass idempotent=true conflict=true priceLocked=true insufficient=true notActive=true",
            )
        }

    /** §7.7: mở chi tiết từ Dashboard → sửa HSD → Đã dùng 1 → Sửa số lượng lên 4 → Bỏ đi (Hết hạn). */
    private fun uiSmoke(
        fridgeName: String,
        foodId: String,
    ) {
        ActivityScenario.launch(MainActivity::class.java).use {
            openInventory(fridgeName)
            clickTag("inventoryFood_$foodId")
            awaitTag(FoodDetailTags.CONTENT)
            screenshot("f23c-01-detail.png")

            // Sửa HSD: lô chưa có HSD nên picker chọn sẵn hôm nay → Lưu.
            clickTag(FoodDetailTags.edit(FoodSheet.EXPIRY))
            await("Hạn sử dụng")
            screenshot("f23c-02-expiry-sheet.png")
            clickTag(FoodDetailTags.SHEET_CONFIRM)
            awaitSheetClosed()

            // Edge (client, E3): dùng nhiều hơn lượng còn ⇒ báo lỗi ngay khi gõ và khóa nút, không gọi server.
            clickTag(FoodDetailTags.STOCK_BUTTON)
            compose.onNodeWithTag(FoodDetailTags.SHEET_INPUT).performTextReplacement("9")
            awaitTag(FoodDetailTags.INPUT_ERROR)
            await("Chỉ còn 4 hộp — nhập tối đa 4")
            compose.onNodeWithTag(FoodDetailTags.SHEET_CONFIRM).assertIsNotEnabled()
            screenshot("f23c-03-consume-too-much.png")
            // Happy: Đã dùng 1 ⇒ lỗi biến mất, nút mở lại.
            compose.onNodeWithTag(FoodDetailTags.SHEET_INPUT).performTextReplacement("1")
            compose.onNodeWithTag(FoodDetailTags.SHEET_CONFIRM).assertIsEnabled()
            assertTrue(compose.onAllNodes(hasTestTag(FoodDetailTags.INPUT_ERROR)).fetchSemanticsNodes().isEmpty())
            clickTag(FoodDetailTags.SHEET_CONFIRM)
            awaitSheetClosed()

            // Edge (client, D4/E7): sửa số lượng về 0 ⇒ gợi ý Đã dùng hết / Bỏ đi, nút khóa.
            clickTag(FoodDetailTags.RECOUNT_BUTTON)
            compose.onNodeWithTag(FoodDetailTags.SHEET_INPUT).performTextReplacement("0")
            awaitTag(FoodDetailTags.RECOUNT_ZERO_HINT)
            await("Đã dùng hết 3 hộp")
            await("Bỏ đi lô này")
            compose.onNodeWithTag(FoodDetailTags.SHEET_CONFIRM).assertIsNotEnabled()
            screenshot("f23c-04-recount-zero.png")
            // Happy: sửa số lượng 3 → 4 (ADJUSTMENT_IN +1).
            compose.onNodeWithTag(FoodDetailTags.SHEET_INPUT).performTextReplacement("4")
            clickTag(FoodDetailTags.SHEET_CONFIRM)
            awaitSheetClosed()

            // Bỏ đi với lý do Hết hạn → xác nhận.
            clickTag(FoodDetailTags.DISCARD_BUTTON)
            tap("Hết hạn")
            clickTag(FoodDetailTags.SHEET_CONFIRM)
            awaitTag(FoodDetailTags.DISCARD_DIALOG_CONFIRM)
            screenshot("f23c-05-discard-confirm.png")
            clickTag(FoodDetailTags.DISCARD_DIALOG_CONFIRM)
            awaitSheetClosed()
            awaitTag(FoodDetailTags.READ_ONLY_BANNER)
            await("Lô đã rời khỏi tủ · chỉ xem, không sửa được")
            // Thẻ tóm tắt tính từ ledger (không còn "Đã dùng 4 hộp"), chip trên cùng đổi sang "Đã bỏ đi".
            await("Đã bỏ đi 4 hộp")
            await("Đã dùng 1 hộp · Sửa số lượng +1 hộp")
            compose.waitUntil(TIMEOUT) {
                compose
                    .onAllNodes(hasTestTag(FoodDetailTags.EXPIRY_CHIP) and hasText("Đã bỏ đi"), useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .isNotEmpty() ||
                    compose
                        .onAllNodes(
                            hasAnyAncestor(hasTestTag(FoodDetailTags.EXPIRY_CHIP)) and hasText("Đã bỏ đi"),
                            true,
                        ).fetchSemanticsNodes()
                        .isNotEmpty()
            }
            assertTrue(compose.onAllNodes(hasText("Dùng hôm nay")).fetchSemanticsNodes().isEmpty())
            screenshot("f23c-06-discarded-readonly.png")
            tap("Lịch sử · 4")
            screenshot("f23c-07-history.png")

            // Ledger + lô trên server khớp với những gì UI đã làm.
            val today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).toString()
            val row = lot(foodId)
            assertEquals("DISCARDED", row.status)
            assertEquals(0.0, row.qty, 0.0001)
            assertEquals(today, row.expiryDate)
            assertEquals("USER_INPUT", row.expirySource)
            assertEquals(45_000L, row.settledValueVnd)
            val events = events(foodId)
            assertEquals(listOf("DISCARD", "ADJUSTMENT_IN", "CONSUME", "PURCHASE"), events.map { it.type })
            assertEquals(listOf(-4.0, 1.0, -1.0, 4.0), events.map { it.delta })
            assertEquals("EXPIRED", events.first().reason)
            assertEquals("RECOUNT", events[1].reason)
            assertNull(events[2].reason)

            // Dashboard nhất quán: quay lại thì lô đã bỏ đi không còn trong danh sách active.
            clickTag(FoodDetailTags.BACK)
            await(fridgeName)
            compose.waitUntil(TIMEOUT) {
                compose.onAllNodes(hasTestTag("inventoryFood_$foodId")).fetchSemanticsNodes().isEmpty()
            }
            screenshot("f23c-08-dashboard-after.png")
            Log.i(TAG, "uiSmoke=pass events=${events.size} status=${row.status} expiry=${row.expiryDate}")
        }
    }

    private fun addLot(
        fridgeId: String,
        name: String,
        qty: Int,
        unit: String,
        price: Long,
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
                            put("price_vnd", price)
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
                .single()
                .id
        }

    private fun lot(foodId: String): LotRow =
        runBlocking {
            client
                .from("foods")
                .select(Columns.raw(LOT_COLUMNS)) { filter { eq("id", foodId) } }
                .decodeSingle<LotRow>()
        }

    private fun events(foodId: String): List<EventRow> =
        runBlocking {
            client
                .from("stock_events")
                .select(Columns.raw("event_type,delta_qty_display,reason")) {
                    filter { eq("food_id", foodId) }
                    order("created_at", Order.DESCENDING)
                }.decodeList<EventRow>()
        }

    private inline fun <reified E : FoodError> expect(block: () -> Unit) {
        try {
            block()
        } catch (error: FoodError) {
            assertTrue("Mong đợi ${E::class.simpleName}, nhận ${error::class.simpleName}", error is E)
            return
        }
        fail("Mong đợi ${E::class.simpleName} nhưng thao tác thành công")
    }

    private fun openInventory(fridgeName: String) {
        val tab = "fwNav_inventory"
        compose.waitUntil(TIMEOUT) { compose.onNodeWithTag(tab).isDisplayed() }
        compose.onNodeWithTag(tab).performClick()
        await(fridgeName)
    }

    private fun await(text: String) =
        compose.waitUntil(TIMEOUT) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun awaitTag(tag: String) =
        compose.waitUntil(TIMEOUT) { compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun awaitSheetClosed() {
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodes(hasTestTag(FoodDetailTags.SHEET_CONFIRM)).fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()
    }

    private fun tap(text: String) {
        await(text)
        compose.onNodeWithText(text).performClick()
    }

    private fun clickTag(tag: String) {
        awaitTag(tag)
        val node = compose.onNodeWithTag(tag)
        runCatching { node.performScrollTo() }
        node.assertIsDisplayed().performClick()
    }

    /** Chụp toàn màn hình (gồm cả bottom sheet/dialog ở cửa sổ riêng) vào filesDir/f23-ui-evidence. */
    private fun screenshot(name: String) {
        compose.waitForIdle()
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "f23-ui-evidence")
        directory.mkdirs()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        File(directory, name).outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    @Serializable
    private data class IdRow(
        val id: String,
    )

    @Serializable
    private data class LotRow(
        val status: String,
        @SerialName("qty_display") val qty: Double,
        @SerialName("expiry_date") val expiryDate: String? = null,
        @SerialName("expiry_source") val expirySource: String,
        @SerialName("settled_value_vnd") val settledValueVnd: Long,
    )

    @Serializable
    private data class EventRow(
        @SerialName("event_type") val type: String,
        @SerialName("delta_qty_display") val delta: Double,
        val reason: String? = null,
    )

    private companion object {
        const val TAG = "F23LiveSmoke"
        const val TIMEOUT = 30_000L
        const val LOT_COLUMNS = "status,qty_display,expiry_date,expiry_source,settled_value_vnd"
    }
}
