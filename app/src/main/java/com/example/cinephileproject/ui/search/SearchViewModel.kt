package com.example.cinephileproject.ui.search

import android.os.Parcelable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cinephileproject.data.Repository
import com.example.cinephileproject.data.local.MovieLite
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SearchViewModel(
    private val repo: Repository,
    private val savedState: SavedStateHandle
) : ViewModel() {

    companion object {
        private const val KEY_QUERY = "search.query"
        private const val KEY_RESULTS = "search.results"
        private const val KEY_SCROLL = "search.rv.scroll.state"
    }

    private val _query = MutableStateFlow(savedState[KEY_QUERY] ?: "")
    val query: StateFlow<String> = _query

    private val _results = MutableStateFlow(savedState.get<List<MovieLite>>(KEY_RESULTS) ?: emptyList())
    val results: StateFlow<List<MovieLite>> = _results

    var rvLayoutState: Parcelable?
        get() = savedState[KEY_SCROLL]
        set(value) {
            savedState[KEY_SCROLL] = value
        }

    fun setQuery(q: String) {
        _query.value = q
        savedState[KEY_QUERY] = q
    }

    fun search(selectedYear: Int, directorFilter: String, actorFilter: String) = viewModelScope.launch {
        val q = (savedState[KEY_QUERY] ?: "").trim()
        if (q.isBlank()) return@launch

        val search = repo.searchMovies(q)
        var base = search.results.map { t ->
            MovieLite(
                movieId = t.id,
                title = t.title,
                posterPath = t.posterPath,
                releaseDate = t.releaseDate,
                director = null,
                genresCsv = null,
                castCsv = null
            )
        }

        // Enrich with directors and cast concurrently
        val enriched = coroutineScope {
            base.map { m ->
                async {
                    try {
                        val credits = repo.credits(m.movieId)
                        val director = credits.crew.firstOrNull { it.job == "Director" }?.name
                        val castCsv = credits.cast.take(5).joinToString(",") { it.name }
                        m.copy(director = director, castCsv = castCsv)
                    } catch (e: Exception) {
                        m
                    }
                }
            }.awaitAll()
        }

        // Apply filters
        var filtered = enriched

        if (selectedYear != 0) {
            filtered = filtered.filter {
                it.releaseDate?.startsWith(selectedYear.toString()) == true
            }
        }

        if (directorFilter.isNotBlank()) {
            filtered = filtered.filter {
                it.director?.contains(directorFilter, ignoreCase = true) == true
            }
        }

        if (actorFilter.isNotBlank()) {
            filtered = filtered.filter {
                it.castCsv?.contains(actorFilter, ignoreCase = true) == true
            }
        }

        _results.value = filtered
        savedState[KEY_RESULTS] = filtered
    }

    fun addToWatchlist(movie: MovieLite) {
        viewModelScope.launch {
            val enrichedMovie = if (movie.director == null || movie.castCsv == null) {
                try {
                    val credits = repo.credits(movie.movieId)
                    val director = credits.crew.firstOrNull { it.job == "Director" }?.name
                    val castCsv = credits.cast.take(5).joinToString(",") { it.name }
                    movie.copy(director = director, castCsv = castCsv)
                } catch (e: Exception) {
                    movie
                }
            } else {
                movie
            }
            repo.addMovieToCurrentWatchlist(enrichedMovie)
        }
    }
}