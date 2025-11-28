package com.example.cinephileproject.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM Watchlist")
    fun watchlists(): Flow<List<Watchlist>>

    @Insert
    suspend fun insert(w: Watchlist): Long

    @Update
    suspend fun update(w: Watchlist)

    @Query("UPDATE Watchlist SET isCurrent = (id = :id)")
    suspend fun setCurrent(id: Long): Int

    @Transaction
    @Query("SELECT * FROM Watchlist WHERE id = :id")
    fun watchlistWithMovies(id: Long): Flow<List<WatchlistWithMovies>>

    @Query("UPDATE Watchlist SET isCurrent = 0")
    suspend fun clearCurrent(): Int

    @Query("SELECT * FROM Watchlist WHERE isCurrent = 1 LIMIT 1")
    suspend fun current(): Watchlist?
}

@Dao
interface WatchlistMovieDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(link: WatchlistMovieCrossRef): Long

    @Query("DELETE FROM WatchlistMovieCrossRef WHERE watchlistId = :watchlistId AND movieId = :movieId")
    suspend fun delete(watchlistId: Long, movieId: Long)
}

@Dao
interface MovieLiteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(movie: MovieLite)

    @Query("SELECT * FROM MovieLite WHERE movieId IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<MovieLite>

    @Query("SELECT * FROM MovieLite")
    suspend fun getAll(): List<MovieLite>
}

@Dao
interface RatingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(r: Rating)

    @Query("SELECT * FROM Rating")
    fun ratings(): Flow<List<Rating>>
}

@Dao
interface FavoriteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(f: Favorite)

    @Query("SELECT * FROM Favorite WHERE isFavorite = 1")
    fun favorites(): Flow<List<Favorite>>

    @Query("SELECT * FROM Favorite WHERE movieId = :movieId LIMIT 1")
    suspend fun byId(movieId: Long): Favorite?

    @Query("DELETE FROM Favorite WHERE movieId = :movieId")
    suspend fun deleteById(movieId: Long): Int
}

// NEW: Quiz DAOs
@Dao
interface QuizDao {
    @Query("SELECT * FROM QuizEntity ORDER BY createdAt DESC")
    fun allQuizzes(): Flow<List<QuizEntity>>

    @Query("SELECT * FROM QuizEntity WHERE id = :id")
    suspend fun getById(id: Long): QuizEntity?

    @Insert
    suspend fun insert(quiz: QuizEntity): Long

    @Delete
    suspend fun delete(quiz: QuizEntity)

    @Query("SELECT * FROM QuizEntity WHERE watchlistId = :watchlistId")
    fun getByWatchlistId(watchlistId: Long): Flow<List<QuizEntity>>
}

@Dao
interface QuizHistoryDao {
    @Query("SELECT * FROM QuizHistory WHERE quizId = :quizId ORDER BY playedAt DESC")
    fun getHistoryForQuiz(quizId: Long): Flow<List<QuizHistory>>

    @Query("SELECT * FROM QuizHistory ORDER BY playedAt DESC LIMIT 10")
    fun getRecentHistory(): Flow<List<QuizHistory>>

    @Insert
    suspend fun insert(history: QuizHistory): Long
}

@Database(
    entities = [
        Watchlist::class,
        WatchlistMovieCrossRef::class,
        MovieLite::class,
        Rating::class,
        Favorite::class,
        QuizEntity::class,
        QuizHistory::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDb : RoomDatabase() {
    abstract fun watchlistDao(): WatchlistDao
    abstract fun watchlistMovieDao(): WatchlistMovieDao
    abstract fun movieLiteDao(): MovieLiteDao
    abstract fun ratingDao(): RatingDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun quizDao(): QuizDao
    abstract fun quizHistoryDao(): QuizHistoryDao

    companion object { const val NAME = "cinephile.db" }
}