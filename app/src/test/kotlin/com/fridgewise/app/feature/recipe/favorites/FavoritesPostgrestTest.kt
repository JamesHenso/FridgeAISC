package com.fridgewise.app.feature.recipe.favorites

import com.fridgewise.app.core.network.SupabaseClientProvider
import com.fridgewise.app.data.remote.SupabaseAuthSessionProvider
import com.fridgewise.app.feature.recipe.data.SupabaseRecipeRepositoryImpl
import com.fridgewise.app.feature.recipe.data.remote.SupabaseRecipeRemoteDataSource
import com.fridgewise.app.feature.recipe.domain.model.FavoriteError
import com.fridgewise.app.feature.recipe.domain.model.FavoriteException
import com.fridgewise.app.testsupport.SupabaseTestClient
import com.fridgewise.app.testsupport.SupabaseTestClient.json
import io.github.jan.supabase.auth.auth
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoritesPostgrestTest {
    private val first = "f1800000-0000-4000-8000-000000000101"
    private val second = "f1800000-0000-4000-8000-000000000102"

    @Test
    fun `reads signed in rows and advances keyset on tied timestamps`() =
        runTest {
            var calls = 0
            val client =
                SupabaseTestClient.create { request ->
                    calls++
                    assertEquals("/rest/v1/favorites", request.url.encodedPath)
                    assertEquals("Bearer fake-access-token", request.headers[HttpHeaders.Authorization])
                    assertEquals("eq.${SupabaseTestClient.TEST_USER_ID}", request.url.parameters["user_id"])
                    assertEquals("created_at.desc.nullslast,recipe_id.asc.nullslast", request.url.parameters["order"])
                    assertEquals("2", request.url.parameters["limit"])
                    when (calls) {
                        1 -> {
                            assertNull(request.url.parameters["or"])
                            json("[${row(first)},${row(second)}]")
                        }

                        else -> {
                            assertTrue(
                                request.url.parameters["or"]
                                    .orEmpty()
                                    .contains("recipe_id.gt.$first"),
                            )
                            json("[${row(second)}]")
                        }
                    }
                }
            try {
                client.auth.importSession(SupabaseTestClient.session(), autoRefresh = false)
                val provider = SupabaseClientProvider(client)
                val repository =
                    SupabaseRecipeRepositoryImpl(
                        SupabaseRecipeRemoteDataSource(provider),
                        SupabaseAuthSessionProvider(provider),
                    )
                val page = repository.getFavorites(limit = 1)
                assertEquals(first, page.recipes.single().id)
                val remaining = repository.getFavorites(checkNotNull(page.nextCursor), limit = 1)
                assertEquals(second, remaining.recipes.single().id)
                assertNull(remaining.nextCursor)
            } finally {
                client.close()
            }
        }

    @Test
    fun `missing recipe foreign key response is mapped for UI`() =
        runTest {
            val client =
                SupabaseTestClient.create {
                    json(
                        """{"code":"23503","details":null,"hint":null,"message":"Foreign key violation"}""",
                        HttpStatusCode.Conflict,
                    )
                }
            try {
                client.auth.importSession(SupabaseTestClient.session(), autoRefresh = false)
                val provider = SupabaseClientProvider(client)
                val repository =
                    SupabaseRecipeRepositoryImpl(
                        SupabaseRecipeRemoteDataSource(provider),
                        SupabaseAuthSessionProvider(provider),
                    )
                val error = runCatching { repository.setFavorite(first, true) }.exceptionOrNull()
                assertEquals(FavoriteError.RecipeNotFound, (error as FavoriteException).error)
            } finally {
                client.close()
            }
        }

    @Test
    fun `membership fetches only owner recipe ids across batch boundaries`() =
        runTest {
            val ids = (1..101).map { "f1800000-0000-4000-8000-" + it.toString().padStart(12, '0') }
            var calls = 0
            val client =
                SupabaseTestClient.create { request ->
                    calls++
                    val params = request.url.parameters
                    assertEquals("/rest/v1/favorites", request.url.encodedPath)
                    assertEquals("Bearer fake-access-token", request.headers[HttpHeaders.Authorization])
                    assertEquals("recipe_id", params["select"])
                    assertEquals("eq.${SupabaseTestClient.TEST_USER_ID}", params["user_id"])
                    assertEquals("recipe_id.asc.nullslast", params["order"])
                    assertEquals("100", params["limit"])
                    assertEquals(if (calls == 1) null else "gt.${ids[99]}", params["recipe_id"])
                    val batch = if (calls == 1) ids.take(100) else ids.drop(100)
                    json(batch.joinToString(prefix = "[", postfix = "]") { """{"recipe_id":"$it"}""" })
                }
            try {
                client.auth.importSession(SupabaseTestClient.session(), autoRefresh = false)
                val provider = SupabaseClientProvider(client)
                val repository =
                    SupabaseRecipeRepositoryImpl(
                        SupabaseRecipeRemoteDataSource(provider),
                        SupabaseAuthSessionProvider(provider),
                    )
                assertEquals(ids.toSet(), repository.getFavoriteIds())
                assertEquals(2, calls)
            } finally {
                client.close()
            }
        }

    private fun row(id: String): String =
        """{"recipe_id":"$id","created_at":"2026-11-30T08:00:00+00:00","recipes":{"id":"$id","name":"Món kiểm thử"}}"""
}
