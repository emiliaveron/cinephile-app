package com.example.cinephileproject.domain

import com.example.cinephileproject.data.local.MovieLite
import kotlin.math.abs
import kotlin.math.sqrt

data class RecommendationResult(
    val movie: MovieLite,
    val score: Double,
    val reason: String
)

object RecommendationEngine {

    /**
     * Advanced multi-factor recommendation algorithm
     * Considers: genres, directors, actors, release years, and diversity
     */
    fun recommend(
        candidates: List<MovieLite>,
        likedMovies: List<MovieLite>,
        ratings: Map<Long, Double> = emptyMap()
    ): List<RecommendationResult> {
        if (likedMovies.isEmpty()) return emptyList()

        // Build user profile from liked movies
        val profile = buildUserProfile(likedMovies, ratings)

        // Score each candidate
        val scored = candidates
            .distinctBy { it.movieId }
            .filterNot { candidate -> likedMovies.any { it.movieId == candidate.movieId } }
            .map { candidate ->
                val (score, reason) = scoreMovie(candidate, profile, likedMovies)
                RecommendationResult(candidate, score, reason)
            }
            .sortedByDescending { it.score }

        // Apply diversity: 70% close matches, 30% discovery
        val topMatches = scored.take((scored.size * 0.7).toInt())
        val discovery = scored.drop(topMatches.size)
            .shuffled()
            .take((scored.size * 0.3).toInt())

        return (topMatches + discovery).sortedByDescending { it.score }
    }

    private data class UserProfile(
        val genreWeights: Map<String, Double>,
        val directorWeights: Map<String, Double>,
        val actorWeights: Map<String, Double>,
        val averageYear: Int,
        val yearStdDev: Double,
        val highlyRatedMovies: List<MovieLite>
    )

    private fun buildUserProfile(
        likedMovies: List<MovieLite>,
        ratings: Map<Long, Double>
    ): UserProfile {
        // Genre analysis with TF-IDF style weighting
        val genreFrequency = mutableMapOf<String, Int>()
        val directorFrequency = mutableMapOf<String, Int>()
        val actorFrequency = mutableMapOf<String, Int>()

        likedMovies.forEach { movie ->
            // Count genres
            movie.genresCsv?.split(",")?.forEach { genre ->
                val g = genre.trim()
                if (g.isNotEmpty()) {
                    genreFrequency[g] = genreFrequency.getOrDefault(g, 0) + 1
                }
            }

            // Count directors (weighted more heavily)
            movie.director?.let { director ->
                directorFrequency[director] = directorFrequency.getOrDefault(director, 0) + 1
            }

            // Count actors
            movie.castCsv?.split(",")?.forEach { actor ->
                val a = actor.trim()
                if (a.isNotEmpty()) {
                    actorFrequency[a] = actorFrequency.getOrDefault(a, 0) + 1
                }
            }
        }

        // Normalize weights
        val genreWeights = normalizeWeights(genreFrequency)
        val directorWeights = normalizeWeights(directorFrequency)
        val actorWeights = normalizeWeights(actorFrequency)

        // Calculate year statistics
        val years = likedMovies.mapNotNull {
            it.releaseDate?.take(4)?.toIntOrNull()
        }
        val avgYear = if (years.isNotEmpty()) years.average().toInt() else 2020
        val yearStdDev = if (years.size > 1) {
            sqrt(years.map { (it - avgYear).toDouble().let { d -> d * d } }.average())
        } else 10.0

        // Identify highly rated movies
        val highlyRated = likedMovies.filter {
            ratings[it.movieId]?.let { rating -> rating >= 4.0 } ?: false
        }

        return UserProfile(
            genreWeights = genreWeights,
            directorWeights = directorWeights,
            actorWeights = actorWeights,
            averageYear = avgYear,
            yearStdDev = yearStdDev,
            highlyRatedMovies = highlyRated
        )
    }

    private fun normalizeWeights(frequency: Map<String, Int>): Map<String, Double> {
        val total = frequency.values.sum().toDouble()
        if (total == 0.0) return emptyMap()

        // Apply TF-IDF style: rare items get higher weight
        val maxFreq = frequency.values.maxOrNull() ?: 1
        return frequency.mapValues { (_, freq) ->
            val tf = freq / total
            val idf = kotlin.math.ln(maxFreq.toDouble() / freq)
            tf * (1 + idf) // Boost rare but present items
        }
    }

    private fun scoreMovie(
        movie: MovieLite,
        profile: UserProfile,
        likedMovies: List<MovieLite>
    ): Pair<Double, String> {
        var score = 0.0
        val reasons = mutableListOf<String>()

        // 1. Genre matching (30% weight)
        val genreScore = calculateGenreScore(movie, profile.genreWeights)
        score += genreScore * 0.30
        if (genreScore > 0.5) {
            val topGenre = movie.genresCsv?.split(",")?.firstOrNull()?.trim()
            if (topGenre != null) reasons.add("Similar genre: $topGenre")
        }

        // 2. Director matching (25% weight)
        val directorScore = calculateDirectorScore(movie, profile.directorWeights, likedMovies)
        score += directorScore * 0.25
        if (directorScore > 0.7) {
            reasons.add("Same director: ${movie.director}")
        }

        // 3. Actor matching (20% weight)
        val actorScore = calculateActorScore(movie, profile.actorWeights)
        score += actorScore * 0.20
        if (actorScore > 0.5) {
            reasons.add("Features favorite actors")
        }

        // 4. Year similarity (10% weight)
        val yearScore = calculateYearScore(movie, profile.averageYear, profile.yearStdDev)
        score += yearScore * 0.10

        // 5. Popularity boost for highly-rated similar movies (15% weight)
        val similarityScore = calculateSimilarityToHighlyRated(movie, profile.highlyRatedMovies)
        score += similarityScore * 0.15
        if (similarityScore > 0.7) {
            reasons.add("Similar to your favorites")
        }

        val reason = if (reasons.isEmpty()) "Recommended for you" else reasons.joinToString(" • ")
        return Pair(score, reason)
    }

    private fun calculateGenreScore(movie: MovieLite, genreWeights: Map<String, Double>): Double {
        val movieGenres = movie.genresCsv?.split(",")?.map { it.trim() } ?: return 0.0
        var score = 0.0
        movieGenres.forEach { genre ->
            score += genreWeights[genre] ?: 0.0
        }
        return score.coerceIn(0.0, 1.0)
    }

    private fun calculateDirectorScore(
        movie: MovieLite,
        directorWeights: Map<String, Double>,
        likedMovies: List<MovieLite>
    ): Double {
        val director = movie.director ?: return 0.0

        // If director appears in multiple liked movies, give strong boost
        val directorCount = likedMovies.count { it.director == director }
        return when {
            directorCount >= 3 -> 1.0 // Love this director!
            directorCount == 2 -> 0.8
            directorCount == 1 -> 0.6
            else -> directorWeights[director] ?: 0.0
        }
    }

    private fun calculateActorScore(movie: MovieLite, actorWeights: Map<String, Double>): Double {
        val movieActors = movie.castCsv?.split(",")?.map { it.trim() } ?: return 0.0
        var score = 0.0
        movieActors.forEach { actor ->
            score += actorWeights[actor] ?: 0.0
        }
        return (score / 3.0).coerceIn(0.0, 1.0) // Normalize by typical cast size
    }

    private fun calculateYearScore(movie: MovieLite, avgYear: Int, stdDev: Double): Double {
        val movieYear = movie.releaseDate?.take(4)?.toIntOrNull() ?: return 0.5
        val yearDiff = abs(movieYear - avgYear).toDouble()

        // Gaussian distribution: closer years = higher score
        val normalizedDiff = yearDiff / (stdDev * 2)
        return (1.0 - normalizedDiff).coerceIn(0.0, 1.0)
    }

    private fun calculateSimilarityToHighlyRated(
        movie: MovieLite,
        highlyRated: List<MovieLite>
    ): Double {
        if (highlyRated.isEmpty()) return 0.5

        // Calculate similarity to highly rated movies
        val similarities = highlyRated.map { rated ->
            var sim = 0.0

            // Genre overlap
            val ratedGenres = rated.genresCsv?.split(",")?.map { it.trim() }?.toSet() ?: emptySet()
            val movieGenres = movie.genresCsv?.split(",")?.map { it.trim() }?.toSet() ?: emptySet()
            val genreOverlap = ratedGenres.intersect(movieGenres).size.toDouble() /
                    (ratedGenres.union(movieGenres).size + 0.1)
            sim += genreOverlap * 0.6

            // Director match
            if (rated.director == movie.director && movie.director != null) {
                sim += 0.4
            }

            sim
        }

        return similarities.maxOrNull() ?: 0.5
    }

    /**
     * Filter recommendations by criteria
     */
    fun filterByGenre(results: List<RecommendationResult>, genre: String): List<RecommendationResult> {
        return results.filter {
            it.movie.genresCsv?.contains(genre, ignoreCase = true) == true
        }
    }

    fun filterByDirector(results: List<RecommendationResult>, director: String): List<RecommendationResult> {
        return results.filter {
            it.movie.director?.contains(director, ignoreCase = true) == true
        }
    }

    fun filterByDecade(results: List<RecommendationResult>, decade: Int): List<RecommendationResult> {
        return results.filter {
            val year = it.movie.releaseDate?.take(4)?.toIntOrNull() ?: 0
            year in decade..(decade + 9)
        }
    }
}