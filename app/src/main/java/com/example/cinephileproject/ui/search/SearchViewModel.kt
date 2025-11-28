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

    fun clearSearch() {
        _query.value = ""
        _results.value = emptyList()
        savedState[KEY_QUERY] = ""
        savedState[KEY_RESULTS] = emptyList<MovieLite>()
    }

    fun search(selectedYear: Int, genreFilter: String, directorFilter: String, actorFilter: String) = viewModelScope.launch {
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
                genresCsv = t.genreIds?.mapNotNull { genreId ->
                    mapGenreIdToName(genreId)
                }?.joinToString(","),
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

        if (genreFilter.isNotBlank()) {
            filtered = filtered.filter {
                it.genresCsv?.contains(genreFilter, ignoreCase = true) == true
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

    private fun mapGenreIdToName(genreId: Int): String? {
        return when(genreId) {
            28 -> "Action"
            12 -> "Adventure"
            16 -> "Animation"
            35 -> "Comedy"
            80 -> "Crime"
            99 -> "Documentary"
            18 -> "Drama"
            10751 -> "Family"
            14 -> "Fantasy"
            36 -> "History"
            27 -> "Horror"
            10402 -> "Music"
            9648 -> "Mystery"
            10749 -> "Romance"
            878 -> "Science Fiction"
            10770 -> "TV Movie"
            53 -> "Thriller"
            10752 -> "War"
            37 -> "Western"
            else -> null
        }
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