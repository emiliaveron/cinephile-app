package com.example.cinephileproject.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.example.cinephileproject.data.local.*
import com.example.cinephileproject.data.remote.TmdbApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class Repository(
    private val api: TmdbApi,
    private val db: AppDb
) {
    // Search / details
    suspend fun searchMovies(query: String) = api.search(query)
    suspend fun movieDetails(movieId: Long) = api.movieDetails(movieId)
    suspend fun credits(movieId: Long) = api.credits(movieId)

    // Watchlists
    fun watchlists(): Flow<List<Watchlist>> = db.watchlistDao().watchlists()

    suspend fun ensureDefaultWatchlist(): Watchlist = withContext(Dispatchers.IO) {
        db.watchlistDao().current()?.let { return@withContext it }
        val id = db.watchlistDao().insert(Watchlist(name = "Watchlist 1", isCurrent = true))
        db.watchlistDao().clearCurrent()
        db.watchlistDao().setCurrent(id)
        db.watchlistDao().current()!!
    }

    // Getter: current watchlist + movies
    fun currentWatchlist(): Flow<WatchlistWithMovies?> =
        flow {
            val wl = db.watchlistDao().current()
            if (wl == null) emit(null)
            else emitAll(db.watchlistDao().watchlistWithMovies(wl.id).map { it.firstOrNull() })
        }

    suspend fun addMovieToCurrentWatchlist(movie: MovieLite): Boolean =
        db.withTransaction {
            db.movieLiteDao().upsert(movie)
            val wlId = db.watchlistDao().current()?.id ?: run {
                val id = db.watchlistDao().insert(Watchlist(name = "My Watchlist", isCurrent = true))
                db.watchlistDao().clearCurrent()
                db.watchlistDao().setCurrent(id)
                id
            }
            val res = db.watchlistMovieDao().insert(WatchlistMovieCrossRef(wlId, movie.movieId))
            res != -1L
        }

    suspend fun removeMovieFromWatchlist(movieId: Long) {
        val wl = db.watchlistDao().current() ?: return
        db.watchlistMovieDao().delete(wl.id, movieId)
    }

    // Ratings & favorites
    suspend fun setRating(movieId: Long, rating: Double) =
        db.ratingDao().upsert(Rating(movieId, rating))

    suspend fun toggleFavorite(movieId: Long) = withContext(Dispatchers.IO) {
        val existing = db.favoriteDao().byId(movieId)
        if (existing?.isFavorite == true) {
            db.favoriteDao().deleteById(movieId)
        } else {
            db.favoriteDao().upsert(Favorite(movieId, true))
        }
    }

    fun ratings(): Flow<List<Rating>> = db.ratingDao().ratings()
    fun favorites(): Flow<List<Favorite>> = db.favoriteDao().favorites()

    companion object {
        fun build(context: Context, api: TmdbApi): Repository {
            val db = Room.databaseBuilder(context, AppDb::class.java, AppDb.NAME).build()
            return Repository(api, db)
        }
    }
}
