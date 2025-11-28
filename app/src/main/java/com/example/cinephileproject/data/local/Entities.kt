package com.example.cinephileproject.data.local
import androidx.room.*
import android.os.Parcelable
import kotlinx.parcelize.Parcelize

@Entity
data class Watchlist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    var name: String,
    var isCurrent: Boolean = false
)

@Entity(primaryKeys = ["watchlistId", "movieId"])
data class WatchlistMovieCrossRef(
    val watchlistId: Long,
    val movieId: Long
)

@Entity
data class Rating(
    @PrimaryKey val movieId: Long,
    val rating: Double // 0.5..5.0
)

@Entity
data class Favorite(
    @PrimaryKey val movieId: Long,
    val isFavorite: Boolean = true
)

@Parcelize
@Entity
data class MovieLite(
    @PrimaryKey val movieId: Long,
    val title: String,
    val posterPath: String?,
    val releaseDate: String?,
    val director: String?,
    val genresCsv: String?,
    val castCsv: String?
) : Parcelable

// NEW: Quiz storage in database
@Entity
data class QuizEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val watchlistId: Long,
    val questionsJson: String, // Store questions as JSON
    val createdAt: Long = System.currentTimeMillis()
)

// NEW: Quiz play history
@Entity
data class QuizHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val quizId: Long,
    val score: Int,
    val totalQuestions: Int,
    val timeTaken: Long, // in milliseconds
    val playedAt: Long = System.currentTimeMillis()
)

data class WatchlistWithMovies(
    @Embedded val watchlist: Watchlist,
    @Relation(
        parentColumn = "id",
        entityColumn = "movieId",
        associateBy = Junction(
            value = WatchlistMovieCrossRef::class,
            parentColumn = "watchlistId",
            entityColumn = "movieId"
        )
    )
    val movies: List<MovieLite>
)