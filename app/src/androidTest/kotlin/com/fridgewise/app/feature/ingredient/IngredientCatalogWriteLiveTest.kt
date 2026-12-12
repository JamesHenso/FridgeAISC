package com.fridgewise.app.feature.ingredient

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewise.app.MainActivity
import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.data.FridgeRepositoryImpl
import com.fridgewise.app.data.remote.SupabaseAuthSessionProvider
import com.fridgewise.app.di.NetworkModule
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class IngredientCatalogWriteLiveTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun savesFromAndroidAndReadsTheLotAfterRefreshAndActivityRecreation() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("f21LiveWrite") == "true")
        val provider = SupabaseClientProvider()
        val client = provider.get()
        runBlocking {
            val session = withTimeout(20_000) { client.auth.sessionStatus.first { it !is SessionStatus.Initializing } }
            assertTrue("Sign into the test device before running", session is SessionStatus.Authenticated)
        }
        val json = NetworkModule.provideJson()
        val http = NetworkModule.provideOkHttpClient(SupabaseAuthSessionProvider(provider))
        val api = NetworkModule.provideFridgeApiService(NetworkModule.provideRetrofit(http, json))
        val fridges = FridgeRepositoryImpl(api, json)
        val original = runBlocking { fridges.getActiveFridgeId().getOrThrow() }
        val temp =
            runBlocking {
                fridges
                    .createFridge("F21 QA ${UUID.randomUUID().toString().take(8)}", UUID.randomUUID().toString())
                    .getOrThrow()
            }
        try {
            assertEquals(temp.id, runBlocking { fridges.setActiveFridgeId(temp.id).getOrThrow() })
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                openInventory(temp.name)
                tap("Danh mục nguyên liệu")
                await("Tìm tên hoặc tên gọi khác")
                compose.onNode(hasSetTextAction()).performTextInput("ca chua")
                tap("Cà chua")
                await("Đơn vị gợi ý")
                capture("live-detail.png")
                tap("Thêm vào tủ lạnh")
                await("Thêm vào ${temp.name}")
                capture("live-add-form.png")
                compose.onNode(hasSetTextAction()).performTextReplacement("0")
                tap("Lưu thực phẩm")
                await("Nhập số lượng dương, tối đa 4 chữ số thập phân.")
                capture("live-invalid-quantity.png")
                compose.onNode(hasSetTextAction()).performTextReplacement("1")
                tap("Lưu thực phẩm")
                await("Danh mục nguyên liệu")
                await("Cà chua")
                val lot =
                    runBlocking {
                        client
                            .from("foods")
                            .select(Columns.list("id", "ingredient_id", "qty_display", "unit_display")) {
                                filter { eq("fridge_id", temp.id) }
                            }.decodeList<Lot>()
                            .single()
                    }
                assertEquals(1.0, lot.quantity, 0.0001)
                assertEquals("g", lot.unit)
                val catalogId =
                    runBlocking { SupabaseIngredientRepository(provider).search("ca chua", 0) }
                        .items
                        .single { it.name == "Cà chua" }
                        .id
                assertEquals(catalogId, lot.ingredientId)
                capture("live-saved-lot.png")
                tap("Làm mới")
                await("Cà chua")
                scenario.recreate()
                openInventory(temp.name)
                await("Cà chua")
                compose.onNodeWithTag("inventoryFood_${lot.id}").assertIsDisplayed()
                capture("live-reopened-lot.png")
                val events =
                    runBlocking {
                        client
                            .from("stock_events")
                            .select(Columns.list("event_type")) {
                                filter { eq("food_id", lot.id) }
                            }.decodeList<Event>()
                    }
                assertEquals("PURCHASE", events.single().type)
                Log.i(
                    "F21LiveSmoke",
                    "writeUi=true linkedIngredient=true qty=1 unit=g refresh=true recreate=true events=1",
                )
            }
        } finally {
            runBlocking {
                try {
                    assertEquals(original, fridges.setActiveFridgeId(original).getOrThrow())
                } finally {
                    client.from("fridges").delete { filter { eq("id", temp.id) } }
                    assertTrue(fridges.getFridges().getOrThrow().none { it.id == temp.id })
                    Log.i("F21LiveSmoke", "temporaryTestFridgeDeleted=true")
                }
            }
        }
    }

    private fun openInventory(fridgeName: String) {
        val tab = "fwNav_inventory"
        compose.waitUntil(30_000) { compose.onNodeWithTag(tab).isDisplayed() }
        compose.onNodeWithTag(tab).performClick()
        await(fridgeName)
    }

    private fun await(text: String) =
        compose.waitUntil(30_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun tap(text: String) {
        await(text)
        compose.onNodeWithText(text).performClick()
    }

    private fun capture(name: String) {
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "f21-ui-evidence")
        directory.mkdirs()
        File(directory, name).outputStream().use {
            check(
                compose
                    .onRoot()
                    .captureToImage()
                    .asAndroidBitmap()
                    .compress(Bitmap.CompressFormat.PNG, 100, it),
            )
        }
    }

    @Serializable
    private data class Lot(
        val id: String,
        @SerialName("ingredient_id") val ingredientId: String,
        @SerialName("qty_display") val quantity: Double,
        @SerialName("unit_display") val unit: String,
    )

    @Serializable
    private data class Event(
        @SerialName("event_type") val type: String,
    )
}
