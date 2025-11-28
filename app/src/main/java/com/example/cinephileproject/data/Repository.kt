package com.example.cinephileproject.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.cinephileproject.data.local.*
import com.example.cinephileproject.data.remote.TmdbApi
import com.example.cinephileproject.data.remote.TmdbCredits
import com.example.cinephileproject.data.remote.TmdbMovieDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class Repository(
    private val api: TmdbApi,
    val db: AppDb
) {
    // Search / details
    suspend fun searchMovies(query: String) = api.search(query)
    suspend fun movieDetails(movieId: Long) = api.movieDetails(movieId)
    suspend fun credits(movieId: Long) = api.credits(movieId)

    suspend fun getAllLocalMovies(): List<MovieLite> = withContext(Dispatchers.IO) {
        db.movieLiteDao().getAll()
    }

    suspend fun getRemoteCandidateMovies(): List<MovieLite> = withContext(Dispatchers.IO) {
        try {
            // 1. Fetch a list of popular movie IDs (e.g., page 1, using popularity sort)
            // We use an empty string for withGenres to effectively get a popular list
            val discoveryResponse = api.discoverByGenres(
                withGenres = "", // No genre filter, use general popularity
                sortBy = "popularity.desc",
                page = 1
            )

            val initialCandidates = discoveryResponse.results

            // 2. Fetch full details (details + credits) for all initial candidates concurrently
            val fullDetailsAndCredits = initialCandidates.map { movie ->
                async {
                    try {
                        val details = api.movieDetails(movie.id)
                        val credits = api.credits(movie.id)
                        Pair(details, credits)
                    } catch (e: Exception) {
                        null
                    }
                }
            }.awaitAll().filterNotNull()

            // 3. Map the rich data into the MovieLite format
            return@withContext fullDetailsAndCredits.map { (details, credits) ->
                mapToMovieLite(details, credits)
            }
        } catch (e: Exception) {
            println("Error fetching rich remote candidates: ${e.message}")
            return@withContext emptyList()
        }
    }

    // Helper function to map TMDB detailed response to MovieLite
    private fun mapToMovieLite(details: TmdbMovieDetails, credits: TmdbCredits): MovieLite {
        val director = credits.crew.firstOrNull { it.job == "Director" }?.name
        val castCsv = credits.cast.take(5).joinToString { it.name }

        // Since TmdbMovieDetails wasn't provided, assuming we stick to basics:
        val genresCsv = ""

        // ASSUMPTION: You have the MovieLite data class defined with Long movieId
        return MovieLite(
            movieId = details.id,
            title = details.title,
            posterPath = details.posterPath,
            releaseDate = details.releaseDate,
            director = director,
            genresCsv = genresCsv,
            castCsv = castCsv
        )
    }

    // Watchlists
    fun watchlists(): Flow<List<Watchlist>> = db.watchlistDao().watchlists()

    suspend fun ensureDefaultWatchlist(): Watchlist = withContext(Dispatchers.IO) {
        db.watchlistDao().current()?.let { return@withContext it }
        val id = db.watchlistDao().insert(Watchlist(name = "My Watchlist", isCurrent = true))
        db.watchlistDao().clearCurrent()
        db.watchlistDao().setCurrent(id)
        db.watchlistDao().current()!!
    }

    suspend fun setCurrentWatchlist(id: Long) = withContext(Dispatchers.IO) {
        db.watchlistDao().clearCurrent()
        db.watchlistDao().setCurrent(id)
    }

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

    // MovieLite access
    suspend fun getMoviesByIds(ids: List<Long>) = db.movieLiteDao().byIds(ids)

    // Quiz methods
    fun allQuizzes(): Flow<List<QuizEntity>> = db.quizDao().allQuizzes()
    suspend fun getQuizById(id: Long) = db.quizDao().getById(id)
    suspend fun insertQuiz(quiz: QuizEntity) = db.quizDao().insert(quiz)
    suspend fun deleteQuiz(quiz: QuizEntity) = db.quizDao().delete(quiz)
    fun getQuizzesByWatchlistId(watchlistId: Long) = db.quizDao().getByWatchlistId(watchlistId)

    // Quiz history methods
    fun getQuizHistory(quizId: Long) = db.quizHistoryDao().getHistoryForQuiz(quizId)
    fun getRecentHistory() = db.quizHistoryDao().getRecentHistory()
    suspend fun insertQuizHistory(history: QuizHistory) = db.quizHistoryDao().insert(history)

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS QuizEntity (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        watchlistId INTEGER NOT NULL,
                        questionsJson TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                """)
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS QuizHistory (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        quizId INTEGER NOT NULL,
                        score INTEGER NOT NULL,
                        totalQuestions INTEGER NOT NULL,
                        timeTaken INTEGER NOT NULL,
                        playedAt INTEGER NOT NULL
                    )
                """)
            }
        }

        fun build(context: Context, api: TmdbApi): Repository {
            val db = Room.databaseBuilder(context, AppDb::class.java, AppDb.NAME)
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration()
                .build()
            return Repository(api, db)
        }
    }
}