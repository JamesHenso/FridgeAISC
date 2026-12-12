package com.fridgewise.app.feature.recipe.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fridgewise.app.data.remote.AuthSessionProvider
import com.fridgewise.app.feature.recipe.domain.model.FavoriteCursor
import com.fridgewise.app.feature.recipe.domain.model.FavoriteError
import com.fridgewise.app.feature.recipe.domain.model.FavoriteException
import com.fridgewise.app.feature.recipe.domain.model.Recipe
import com.fridgewise.app.feature.recipe.domain.repository.RecipeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FavoritesState(
    val sessionId: String? = null,
    val recipes: List<Recipe>? = null,
    val nextCursor: FavoriteCursor? = null,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val pageError: FavoriteError? = null,
    val loadMoreError: FavoriteError? = null,
    val favoriteIds: Set<String>? = null,
    val unknownIds: Set<String> = emptySet(),
    val isLoadingIds: Boolean = false,
    val statusError: FavoriteError? = null,
    val pendingRecipeIds: Set<String> = emptySet(),
    val sessionExpired: Boolean = false,
) {
    val totalCount: Int? get() = favoriteIds?.size?.takeIf { unknownIds.isEmpty() }
    val hasMore: Boolean get() = nextCursor != null

    fun contains(recipeId: String): Boolean? = favoriteIds?.contains(recipeId)?.takeUnless { recipeId in unknownIds }
}

@HiltViewModel
class FavoritesViewModel
    @Inject
    constructor(
        private val repository: RecipeRepository,
        private val auth: AuthSessionProvider,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(FavoritesState())
        val state = mutableState.asStateFlow()

        private var pageJob: Job? = null
        private var idsJob: Job? = null
        private val writes = mutableMapOf<String, Job>()
        private var generation = 0L
        private var pageVersion = 0L

        // Confirmed changes that arrived after the current membership read began.
        private var membershipChanges: MutableMap<String, Boolean?>? = null

        fun selectSession(sessionId: String?) {
            if (mutableState.value.sessionId == sessionId) return
            reset(FavoritesState(sessionId = sessionId))
            refreshStatus()
        }

        fun ensurePage() {
            val current = mutableState.value
            if (current.recipes == null && current.pageError == null) loadPage(append = false)
        }

        fun refresh() {
            val current = mutableState.value
            if (current.isRefreshing) return
            loadPage(append = false)
            refreshStatus()
        }

        fun loadMore() = loadPage(append = true)

        fun retryPage() = loadPage(append = false)

        fun refreshStatus() {
            val current = mutableState.value
            val user = current.sessionId ?: return
            if (current.isLoadingIds || current.sessionExpired) return
            val revision = generation
            val changes = mutableMapOf<String, Boolean?>()
            membershipChanges = changes
            mutableState.value = current.copy(isLoadingIds = true, statusError = null)
            idsJob =
                viewModelScope.launch {
                    try {
                        val ids = inSession(user) { repository.getFavoriteIds() }.toMutableSet()
                        if (revision != generation) return@launch
                        for ((id, liked) in changes) {
                            when (liked) {
                                true -> ids.add(id)
                                false -> ids.remove(id)
                                null -> Unit
                            }
                        }
                        mutableState.value =
                            mutableState.value.copy(
                                favoriteIds = ids,
                                unknownIds = changes.filterValues { it == null }.keys.toSet(),
                                isLoadingIds = false,
                            )
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        if (revision == generation && !expireIfNeeded(exception.favoriteError())) {
                            mutableState.value =
                                mutableState.value.copy(
                                    isLoadingIds = false,
                                    statusError = exception.favoriteError(),
                                )
                        }
                    } finally {
                        if (membershipChanges === changes) membershipChanges = null
                    }
                }
        }

        private fun loadPage(append: Boolean) {
            val current = mutableState.value
            val user = current.sessionId ?: return
            val cursor = if (append) current.nextCursor ?: return else null
            if (current.sessionExpired || current.isRefreshing || (append && current.isLoadingMore)) return
            pageJob?.cancel()
            val revision = generation
            mutableState.value =
                current.copy(
                    isRefreshing = !append,
                    isLoadingMore = append,
                    pageError = null,
                    loadMoreError = null,
                )
            pageJob =
                viewModelScope.launch {
                    try {
                        // Retry only the requested page if a confirmed write raced its read.
                        do {
                            val version = pageVersion
                            val page = inSession(user) { repository.getFavorites(cursor) }
                            coroutineContext.ensureActive()
                            if (revision != generation) return@launch
                            if (version != pageVersion) continue
                            if (append && page.nextCursor == cursor) throw FavoriteException(FavoriteError.Data)
                            val latest = mutableState.value
                            val prefix = if (append) latest.recipes.orEmpty() else emptyList()
                            mutableState.value =
                                latest.copy(
                                    recipes = (prefix + page.recipes).distinctBy(Recipe::id),
                                    nextCursor = page.nextCursor,
                                    isRefreshing = false,
                                    isLoadingMore = false,
                                )
                            break
                        } while (true)
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        coroutineContext.ensureActive()
                        val error = exception.favoriteError()
                        if (revision == generation && !expireIfNeeded(error)) {
                            mutableState.value =
                                mutableState.value.copy(
                                    isRefreshing = false,
                                    isLoadingMore = false,
                                    pageError = error.takeUnless { append },
                                    loadMoreError = error.takeIf { append },
                                )
                        }
                    }
                }
        }

        fun setFavorite(
            recipe: Recipe,
            desired: Boolean,
            onError: (FavoriteError) -> Unit = {},
        ) {
            val current = mutableState.value
            val user = current.sessionId ?: return
            val liked = current.contains(recipe.id) ?: return
            if (liked == desired || recipe.id in current.pendingRecipeIds || current.sessionExpired) return
            val revision = generation
            mutableState.value = current.copy(pendingRecipeIds = current.pendingRecipeIds + recipe.id)
            writes[recipe.id] =
                viewModelScope.launch(start = CoroutineStart.LAZY) {
                    try {
                        inSession(user) { repository.setFavorite(recipe.id, desired) }
                        if (revision == generation) confirm(recipe, desired)
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        if (revision != generation) return@launch
                        val error = exception.favoriteError()
                        if (expireIfNeeded(error)) return@launch
                        val reconciled =
                            if (error == FavoriteError.Network || error == FavoriteError.Service) {
                                reconcile(user, revision, recipe)
                            } else {
                                if (error == FavoriteError.RecipeNotFound) confirm(recipe, false)
                                null
                            }
                        if (revision == generation && reconciled != desired) onError(error)
                    } finally {
                        if (revision == generation) {
                            writes.remove(recipe.id)
                            val latest = mutableState.value
                            mutableState.value = latest.copy(pendingRecipeIds = latest.pendingRecipeIds - recipe.id)
                        }
                    }
                }
            writes[recipe.id]?.start()
        }

        private suspend fun reconcile(
            user: String,
            revision: Long,
            recipe: Recipe,
        ): Boolean? =
            try {
                val liked = inSession(user) { repository.isFavorite(recipe.id) }
                if (revision == generation) confirm(recipe, liked)
                liked
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                val error = exception.favoriteError()
                if (revision == generation && !expireIfNeeded(error)) {
                    val latest = mutableState.value
                    membershipChanges?.put(recipe.id, null)
                    mutableState.value = latest.copy(unknownIds = latest.unknownIds + recipe.id, statusError = error)
                }
                null
            }

        private fun confirm(
            recipe: Recipe,
            liked: Boolean,
        ) {
            val latest = mutableState.value
            val id = recipe.id
            pageVersion++
            membershipChanges?.put(id, liked)
            mutableState.value =
                latest.copy(
                    favoriteIds = latest.favoriteIds?.let { if (liked) it + id else it - id },
                    unknownIds = latest.unknownIds - id,
                    recipes = if (liked) latest.recipes else latest.recipes?.filterNot { it.id == id },
                )
            // The server supplies the insertion order, including ties when multiple writes finish together.
            if (liked && latest.recipes?.none { it.id == id } == true) loadPage(append = false)
        }

        private fun expireIfNeeded(error: FavoriteError): Boolean {
            if (error != FavoriteError.Unauthenticated) return false
            reset(FavoritesState(sessionId = mutableState.value.sessionId, sessionExpired = true))
            return true
        }

        private fun reset(next: FavoritesState) {
            generation++
            pageJob?.cancel()
            idsJob?.cancel()
            writes.values.toList().forEach(Job::cancel)
            writes.clear()
            membershipChanges = null
            mutableState.value = next
        }

        private suspend fun <T> inSession(
            user: String,
            read: suspend () -> T,
        ): T {
            requireSession(user)
            return read().also { requireSession(user) }
        }

        private fun requireSession(user: String) {
            if (auth.currentUserId() != user) throw FavoriteException(FavoriteError.Unauthenticated)
        }

        private fun Exception.favoriteError(): FavoriteError =
            (this as? FavoriteException)?.error ?: FavoriteError.Service
    }
