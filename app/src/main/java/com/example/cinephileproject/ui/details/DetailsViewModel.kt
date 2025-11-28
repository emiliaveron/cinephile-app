package com.example.cinephileproject.ui.details

import androidx.lifecycle.ViewModel
import com.example.cinephileproject.data.Repository
import com.example.cinephileproject.data.local.MovieLite

class DetailsViewModel(private val repo: Repository): ViewModel() {
    suspend fun loadDetails(movieId: Long) = repo.movieDetails(movieId)
    suspend fun loadCredits(movieId: Long) = repo.credits(movieId)

    suspend fun toggleFavorite(movieId: Long) = repo.toggleFavorite(movieId)

    suspend fun setRating(movieId: Long, rating: Double) = repo.setRating(movieId, rating)

    suspend fun addToCurrentWatchlist(movieId: Long) {
        val d = repo.movieDetails(movieId)
        val credits = repo.credits(movieId)
        val director = credits.crew.firstOrNull { it.job == "Director" }?.name
        val castCsv = credits.cast.take(5).mapNotNull { it.name }.joinToString(",")
        val m = MovieLite(
            movieId = d.id,
            title = d.title,
            posterPath = d.posterPath,
            releaseDate = d.releaseDate,
            director = director,
            genresCsv = null,
            castCsv = castCsv
        )
        repo.addMovieToCurrentWatchlist(m)
    }
}