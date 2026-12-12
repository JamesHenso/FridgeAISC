package com.fridgewise.app.feature.recipe.favorites

import com.fridgewise.app.data.remote.AuthSessionProvider
import com.fridgewise.app.feature.recipe.domain.model.FavoriteCursor
import com.fridgewise.app.feature.recipe.domain.model.FavoriteError
import com.fridgewise.app.feature.recipe.domain.model.FavoriteException
import com.fridgewise.app.feature.recipe.domain.model.FavoritePage
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.repository.RecipePage
import com.fridgewise.app.feature.recipe.domain.repository.RecipeRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.OffsetDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class FavoritesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val recipe = Recipe(id = "f1800000-0000-4000-8000-000000000101")
    private val other = Recipe(id = "f1800000-0000-4000-8000-000000000102")
    private val auth = FakeAuth()
    private val repository = FakeRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `only the visible page is fetched and membership includes favorites on later pages`() =
        runTest(dispatcher) {
            val model = FavoritesViewModel(repository, auth)
            repository.rows += listOf(recipe, other)
            val cursor = cursor()
            repository.readPage = {
                if (it == null) FavoritePage(listOf(recipe), cursor) else FavoritePage(listOf(recipe, other), null)
            }
            model.selectSession("a")
            advanceUntilIdle()
            assertEquals(emptyList<FavoriteCursor?>(), repository.pageReads)
            model.ensurePage()
            model.ensurePage()
            advanceUntilIdle()
            assertEquals(listOf(null), repository.pageReads)
            assertEquals(listOf(recipe), model.state.value.recipes)
            assertTrue(model.state.value.contains(other.id)!!)
            assertEquals(2, model.state.value.totalCount)

            repository.pageError = FavoriteError.Network
            model.loadMore()
            model.loadMore()
            advanceUntilIdle()
            assertEquals(listOf(null, cursor), repository.pageReads)
            assertEquals(listOf(recipe), model.state.value.recipes)
            assertEquals(FavoriteError.Network, model.state.value.loadMoreError)
            assertTrue(model.state.value.hasMore)

            repository.pageError = null
            model.loadMore()
            advanceUntilIdle()
            assertEquals(listOf(null, cursor, cursor), repository.pageReads)
            assertEquals(listOf(recipe, other), model.state.value.recipes)
            assertFalse(model.state.value.hasMore)

            model.refresh()
            model.refresh()
            advanceUntilIdle()
            assertEquals(listOf(null, cursor, cursor, null), repository.pageReads)
            assertEquals(listOf(recipe), model.state.value.recipes)
            assertEquals(2, repository.idReads)
        }

    @Test
    fun `refresh keeps hearts usable and stale reads cannot overwrite confirmed writes`() =
        runTest(dispatcher) {
            val model = FavoritesViewModel(repository, auth)
            repository.rows += recipe
            model.selectSession("a")
            model.ensurePage()
            advanceUntilIdle()
            val readGate = CompletableDeferred<Unit>()
            val writeGate = CompletableDeferred<Unit>()
            repository.beforeIds = { readGate.await() }
            repository.readPage = { before ->
                val captured = repository.rows.toList()
                readGate.await()
                assertNull(before)
                FavoritePage(captured, null)
            }
            repository.beforeWrite = { id -> if (id == recipe.id) writeGate.await() }
            model.refresh()
            runCurrent()
            assertTrue(model.state.value.isRefreshing)
            assertEquals(emptySet<String>(), model.state.value.pendingRecipeIds)

            model.setFavorite(recipe, false)
            model.setFavorite(recipe, false)
            runCurrent()
            assertEquals(setOf(recipe.id), model.state.value.pendingRecipeIds)
            assertTrue(model.state.value.contains(recipe.id)!!)
            model.setFavorite(other, true)
            runCurrent()
            assertTrue(model.state.value.contains(other.id)!!)
            assertEquals(listOf(recipe.id, other.id), repository.writes)
            writeGate.complete(Unit)
            runCurrent()
            assertFalse(model.state.value.contains(recipe.id)!!)

            readGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(other), model.state.value.recipes)
            assertFalse(model.state.value.contains(recipe.id)!!)
            assertEquals(1, model.state.value.totalCount)
        }

    @Test
    fun `lost write result reconciles just that recipe and preserves other hearts`() =
        runTest(dispatcher) {
            val model = FavoritesViewModel(repository, auth)
            repository.rows += other
            model.selectSession("a")
            advanceUntilIdle()
            repository.afterWrite = { throw FavoriteException(FavoriteError.Network) }
            val errors = mutableListOf<FavoriteError>()
            model.setFavorite(recipe, true, errors::add)
            advanceUntilIdle()
            assertTrue(model.state.value.contains(recipe.id)!!)
            assertTrue(errors.isEmpty())

            repository.statusError = FavoriteError.Network
            model.setFavorite(recipe, false, errors::add)
            advanceUntilIdle()
            assertEquals(listOf(FavoriteError.Network), errors)
            assertNull(model.state.value.contains(recipe.id))
            assertTrue(model.state.value.contains(other.id)!!)
            assertNull(model.state.value.totalCount)
            repository.statusError = null
            model.refreshStatus()
            advanceUntilIdle()
            assertFalse(model.state.value.contains(recipe.id)!!)
            assertEquals(1, model.state.value.totalCount)
            assertTrue(repository.pageReads.isEmpty())
        }

    @Test
    fun `account switch resets pages and discards a response that ignores cancellation`() =
        runTest(dispatcher) {
            val model = FavoritesViewModel(repository, auth)
            repository.rows += recipe
            model.selectSession("a")
            model.ensurePage()
            advanceUntilIdle()
            val lateResponse = CompletableDeferred<Unit>()
            repository.readPage = {
                withContext(NonCancellable) { lateResponse.await() }
                FavoritePage(listOf(recipe), cursor())
            }
            model.refresh()
            runCurrent()
            auth.id = "b"
            repository.rows.clear()
            repository.rows += other
            model.selectSession("b")
            assertNull(model.state.value.recipes)
            assertNull(model.state.value.contains(recipe.id))
            repository.readPage = null
            model.ensurePage()
            lateResponse.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(other), model.state.value.recipes)
            assertFalse(model.state.value.hasMore)
            assertFalse(model.state.value.contains(recipe.id)!!)
            model.selectSession(null)
            assertNull(model.state.value.totalCount)
            model.selectSession("b")
            advanceUntilIdle()
            assertTrue(model.state.value.contains(other.id)!!)
            assertNull(model.state.value.recipes)
        }

    @Test
    fun `expired session clears previously confirmed data`() =
        runTest(dispatcher) {
            val model = FavoritesViewModel(repository, auth)
            repository.rows += recipe
            model.selectSession("a")
            model.ensurePage()
            advanceUntilIdle()
            repository.beforeWrite = { throw FavoriteException(FavoriteError.Unauthenticated) }
            model.setFavorite(recipe, false)
            advanceUntilIdle()
            assertTrue(model.state.value.sessionExpired)
            assertNull(model.state.value.recipes)
            assertNull(model.state.value.contains(recipe.id))
        }

    private fun cursor() = FavoriteCursor(OffsetDateTime.parse("2026-11-30T08:00:00Z"), recipe.id)

    private class FakeAuth : AuthSessionProvider {
        var id: String? = "a"

        override fun currentUserId(): String? = id

        override fun currentAccessToken(): String? = null
    }

    private class FakeRepository : RecipeRepository {
        val rows = linkedSetOf<Recipe>()
        val pageReads = mutableListOf<FavoriteCursor?>()
        val writes = mutableListOf<String>()
        var idReads = 0
        var pageError: FavoriteError? = null
        var statusError: FavoriteError? = null
        var readPage: (suspend (FavoriteCursor?) -> FavoritePage)? = null
        var beforeIds: suspend () -> Unit = {}
        var beforeWrite: suspend (String) -> Unit = {}
        var afterWrite: () -> Unit = {}

        override suspend fun getFavoriteIds(): Set<String> {
            idReads++
            val captured = rows.mapTo(hashSetOf(), Recipe::id)
            beforeIds()
            return captured
        }

        override suspend fun isFavorite(recipeId: String): Boolean {
            statusError?.let { throw FavoriteException(it) }
            return rows.any { it.id == recipeId }
        }

        override suspend fun getFavorites(
            cursor: FavoriteCursor?,
            limit: Int,
        ): FavoritePage {
            pageReads += cursor
            pageError?.let { throw FavoriteException(it) }
            return readPage?.invoke(cursor) ?: FavoritePage(rows.toList(), null)
        }

        override suspend fun setFavorite(
            recipeId: String,
            favorite: Boolean,
        ) {
            writes += recipeId
            beforeWrite(recipeId)
            if (favorite) rows += Recipe(id = recipeId) else rows.removeAll { it.id == recipeId }
            afterWrite()
        }

        override suspend fun search(
            query: String,
            cookingMethod: String?,
            page: Int,
            limit: Int,
        ): RecipePage = error("Not used by favorites")
    }
}
