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

    // Search query
    private val _query = MutableStateFlow(savedState[KEY_QUERY] ?: "")
    val query: StateFlow<String> = _query

    // Search results list
    private val _results = MutableStateFlow(savedState.get<List<MovieLite>>(KEY_RESULTS) ?: emptyList())
    val results: StateFlow<List<MovieLite>> = _results

    // RecyclerView layout manager state (Parcelable)
    var rvLayoutState: Parcelable?
        get() = savedState[KEY_SCROLL]
        set(value) {
            savedState[KEY_SCROLL] = value
        }

    fun setQuery(q: String) {
        _query.value = q
        savedState[KEY_QUERY] = q
    }

    fun search(selectedGenre: String, selectedYear: Int, rating: Int) = viewModelScope.launch {
        val q = (savedState[KEY_QUERY] ?: "").trim()
        if (q.isBlank()) return@launch

        // Fetch results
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

        // Filter locally (example logic)
        if (selectedGenre.isNotBlank()) {
            base = base.filter { it.genresCsv?.contains(selectedGenre, ignoreCase = true) == true }
        }
        if (selectedYear != 0) {
            base = base.filter { it.releaseDate?.startsWith(selectedYear.toString()) == true }
        }
        if (rating > 0) {
            // You would need to store rating info in MovieLite to make this real
        }

        // Enrich with directors concurrently
        val enriched = coroutineScope {
            base.map { m ->
                async {
                    val credits = repo.credits(m.movieId)
                    val director = credits.crew.firstOrNull { it.job == "Director" }?.name
                    m.copy(director = director)
                }
            }.awaitAll()
        }

        _results.value = enriched
        savedState[KEY_RESULTS] = enriched
    }


    fun addToWatchlist(movie: MovieLite) {
        viewModelScope.launch {
            repo.addMovieToCurrentWatchlist(movie)
        }
    }
}
