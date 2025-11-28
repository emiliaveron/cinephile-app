package com.example.cinephileproject.data.remote

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

data class TmdbSearchResponse(
    val page: Int,
    val results: List<TmdbMovie> = emptyList()
)

data class TmdbMovie(
    val id: Long,
    val title: String,
    @SerializedName("poster_path") val posterPath: String?,
    @SerializedName("release_date") val releaseDate: String?,
    @SerializedName("genre_ids") val genreIds: List<Int>? = emptyList()
)

data class TmdbMovieDetails(
    val id: Long,
    val title: String,
    val overview: String?,
    @SerializedName("poster_path") val posterPath: String?,
    @SerializedName("release_date") val releaseDate: String?
)

data class TmdbCredits(
    val id: Long,
    val cast: List<TmdbCast> = emptyList(),
    val crew: List<TmdbCrew> = emptyList()
)

data class TmdbCast(val name: String, val character: String?)
data class TmdbCrew(val job: String?, val name: String)

interface TmdbApi {
    @GET("search/movie")
    suspend fun search(
        @Query("query") query: String,
        @Query("year") year: Int? = null,
        @Query("page") page: Int = 1,
        @Query("include_adult") includeAdult: Boolean = false
    ): TmdbSearchResponse

    @GET("movie/{id}")
    suspend fun movieDetails(@Path("id") id: Long): TmdbMovieDetails

    @GET("movie/{id}/credits")
    suspend fun credits(@Path("id") id: Long): TmdbCredits

    @GET("discover/movie")
    suspend fun discoverByGenres(
        @Query("with_genres") withGenres: String,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("page") page: Int = 1
    ): TmdbSearchResponse
}
