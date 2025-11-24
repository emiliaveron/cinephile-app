package com.example.cinephileproject.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    val db: AppDb
) {
    // Search / details
    suspend fun searchMovies(query: String) = api.search(query)
    suspend fun movieDetails(movieId: Long) = api.movieDetails(movieId)
    suspend fun credits(movieId: Long) = api.credits(movieId)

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