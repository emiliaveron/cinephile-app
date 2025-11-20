package com.example.cinephileproject.data.local
import androidx.room.*
import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import androidx.room.Entity
import androidx.room.PrimaryKey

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
@Entity            // default table name = "MovieLite"
data class MovieLite(
    @PrimaryKey val movieId: Long,
    val title: String,
    val posterPath: String?,
    val releaseDate: String?,
    val director: String?,
    val genresCsv: String?,
    val castCsv: String?
) : Parcelable


data class WatchlistWithMovies(
    @Embedded val watchlist: Watchlist,
    @Relation(
        parentColumn = "id",              // PK of Watchlist
        entityColumn = "movieId",         // PK of MovieLite
        associateBy = Junction(
            value = WatchlistMovieCrossRef::class,
            parentColumn = "watchlistId", // column in junction referencing Watchlist.id
            entityColumn = "movieId"      // column in junction referencing MovieLite.movieId
        )
    )
    val movies: List<MovieLite>
)
