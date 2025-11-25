package com.example.cinephileproject.domain

import com.example.cinephileproject.data.local.MovieLite
import kotlin.math.ln
import kotlin.math.sqrt

data class RecommendationResult(
    val movie: MovieLite,
    val score: Double,
    val reason: String
)

/**
 * Improved recommendation engine using TF-IDF weighted cosine similarity
 * More sophisticated than simple similarity - accounts for term importance
 */
object ImprovedRecommendationEngine {

    data class MovieFeatures(
        val movieId: Long,
        val movie: MovieLite,
        val featureVector: Map<String, Double>, // Combined TF-IDF weighted features
        val genres: Set<String>,
        val directors: Set<String>,
        val actors: Set<String>,
        val decade: Int
    )

    /**
     * Main recommendation function with TF-IDF weighting
     */
    fun recommend(
        candidates: List<MovieLite>,
        likedMovies: List<MovieLite>,
        ratings: Map<Long, Double> = emptyMap(),
        limit: Int = 30
    ): List<RecommendationResult> {
        if (likedMovies.isEmpty()) return emptyList()

        // Build corpus statistics for TF-IDF
        val allMovies = candidates + likedMovies
        val corpusStats = buildCorpusStatistics(allMovies)

        // Extract TF-IDF weighted features
        val likedFeatures = likedMovies.map { extractFeatures(it, corpusStats, allMovies.size) }
        val candidateFeatures = candidates
            .distinctBy { it.movieId }
            .filterNot { candidate -> likedMovies.any { it.movieId == candidate.movieId } }
            .map { extractFeatures(it, corpusStats, allMovies.size) }

        // Build user preference profile (weighted average of liked movies)
        val userProfile = buildUserProfile(likedFeatures, ratings)

        // Calculate similarity scores
        val recommendations = candidateFeatures.map { candidate ->
            val similarity = cosineSimilarity(candidate.featureVector, userProfile)

            // Boost for exact matches in key features
            val boostScore = calculateBoostScore(candidate, likedFeatures, ratings)
            val finalScore = (similarity * 0.7 + boostScore * 0.3).coerceIn(0.0, 1.0)

            val reason = generateReason(candidate, likedFeatures)

            RecommendationResult(
                movie = candidate.movie,
                score = finalScore,
                reason = reason
            )
        }

        return applyDiversity(recommendations.sortedByDescending { it.score }, limit)
    }

    /**
     * Build corpus statistics for TF-IDF calculation
     */
    private fun buildCorpusStatistics(movies: List<MovieLite>): Map<String, Int> {
        val termDocumentFrequency = mutableMapOf<String, Int>()

        movies.forEach { movie ->
            val terms = mutableSetOf<String>()

            // Add genres
            movie.genresCsv?.split(",")?.forEach {
                terms.add("genre:${it.trim().lowercase()}")
            }

            // Add directors
            movie.director?.split(",")?.forEach {
                terms.add("director:${it.trim().lowercase()}")
            }

            // Add actors (top ones)
            movie.castCsv?.split(",")?.take(3)?.forEach {
                terms.add("actor:${it.trim().lowercase()}")
            }

            // Add decade
            val year = movie.releaseDate?.take(4)?.toIntOrNull()
            if (year != null) {
                terms.add("decade:${(year / 10) * 10}")
            }

            // Count document frequency
            terms.forEach { term ->
                termDocumentFrequency[term] = termDocumentFrequency.getOrDefault(term, 0) + 1
            }
        }

        return termDocumentFrequency
    }

    /**
     * Extract TF-IDF weighted features from a movie
     */
    private fun extractFeatures(
        movie: MovieLite,
        corpusStats: Map<String, Int>,
        totalDocuments: Int
    ): MovieFeatures {
        val featureVector = mutableMapOf<String, Double>()
        val genres = mutableSetOf<String>()
        val directors = mutableSetOf<String>()
        val actors = mutableSetOf<String>()

        // Process genres with TF-IDF
        movie.genresCsv?.split(",")?.forEach { genre ->
            val g = genre.trim().lowercase()
            if (g.isNotEmpty()) {
                genres.add(g)
                val term = "genre:$g"
                val tf = 1.0 // Term frequency (1 for presence)
                val df = corpusStats[term] ?: 1
                val idf = ln(totalDocuments.toDouble() / df)
                featureVector[term] = tf * idf * 2.0 // Weight genres higher
            }
        }

        // Process directors with TF-IDF
        movie.director?.split(",")?.forEach { director ->
            val d = director.trim().lowercase()
            if (d.isNotEmpty()) {
                directors.add(d)
                val term = "director:$d"
                val tf = 1.0
                val df = corpusStats[term] ?: 1
                val idf = ln(totalDocuments.toDouble() / df)
                featureVector[term] = tf * idf * 1.5 // Weight directors high
            }
        }

        // Process actors with TF-IDF (top 3)
        movie.castCsv?.split(",")?.take(3)?.forEach { actor ->
            val a = actor.trim().lowercase()
            if (a.isNotEmpty()) {
                actors.add(a)
                val term = "actor:$a"
                val tf = 1.0
                val df = corpusStats[term] ?: 1
                val idf = ln(totalDocuments.toDouble() / df)
                featureVector[term] = tf * idf * 1.0 // Weight actors moderately
            }
        }

        // Process decade
        val year = movie.releaseDate?.take(4)?.toIntOrNull() ?: 2000
        val decade = (year / 10) * 10
        val term = "decade:$decade"
        val df = corpusStats[term] ?: 1
        val idf = ln(totalDocuments.toDouble() / df)
        featureVector[term] = idf * 0.5 // Weight decade lower

        return MovieFeatures(
            movieId = movie.movieId,
            movie = movie,
            featureVector = featureVector,
            genres = genres,
            directors = directors,
            actors = actors,
            decade = decade
        )
    }

    /**
     * Build user preference profile as weighted centroid of liked movies
     */
    private fun buildUserProfile(
        likedFeatures: List<MovieFeatures>,
        ratings: Map<Long, Double>
    ): Map<String, Double> {
        val profile = mutableMapOf<String, Double>()
        var totalWeight = 0.0

        likedFeatures.forEach { movie ->
            val rating = ratings[movie.movieId] ?: 3.5
            val weight = ((rating - 2.5) / 2.5).coerceIn(0.1, 1.0) // Convert to 0.1-1.0

            movie.featureVector.forEach { (feature, value) ->
                profile[feature] = profile.getOrDefault(feature, 0.0) + (value * weight)
            }

            totalWeight += weight
        }

        // Normalize by total weight
        if (totalWeight > 0) {
            profile.keys.forEach { key ->
                profile[key] = profile[key]!! / totalWeight
            }
        }

        return profile
    }

    /**
     * Calculate cosine similarity between feature vectors
     */
    private fun cosineSimilarity(vec1: Map<String, Double>, vec2: Map<String, Double>): Double {
        if (vec1.isEmpty() || vec2.isEmpty()) return 0.0

        var dotProduct = 0.0
        var mag1 = 0.0
        var mag2 = 0.0

        val allKeys = vec1.keys + vec2.keys
        allKeys.forEach { key ->
            val v1 = vec1[key] ?: 0.0
            val v2 = vec2[key] ?: 0.0
            dotProduct += v1 * v2
            mag1 += v1 * v1
            mag2 += v2 * v2
        }

        val magnitude = sqrt(mag1) * sqrt(mag2)
        return if (magnitude > 0) dotProduct / magnitude else 0.0
    }

    /**
     * Calculate boost score for exact matches
     */
    private fun calculateBoostScore(
        candidate: MovieFeatures,
        likedFeatures: List<MovieFeatures>,
        ratings: Map<Long, Double>
    ): Double {
        var boost = 0.0

        likedFeatures.forEach { liked ->
            val rating = ratings[liked.movieId] ?: 3.5
            val weight = ((rating - 2.5) / 2.5).coerceIn(0.1, 1.0)

            // Exact director match
            val directorMatch = candidate.directors.intersect(liked.directors)
            if (directorMatch.isNotEmpty()) {
                boost += 0.4 * weight
            }

            // Multiple genre matches
            val genreMatches = candidate.genres.intersect(liked.genres).size
            boost += (genreMatches * 0.15 * weight).coerceAtMost(0.3)

            // Actor matches
            val actorMatches = candidate.actors.intersect(liked.actors).size
            boost += (actorMatches * 0.1 * weight).coerceAtMost(0.2)
        }

        return boost.coerceIn(0.0, 1.0)
    }

    /**
     * Generate human-readable reason
     */
    private fun generateReason(
        candidate: MovieFeatures,
        likedFeatures: List<MovieFeatures>
    ): String {
        val reasons = mutableListOf<String>()

        // Check for shared directors
        val sharedDirectors = likedFeatures.flatMap { it.directors }
            .intersect(candidate.directors)
        if (sharedDirectors.isNotEmpty()) {
            val name = sharedDirectors.first().split(" ")
                .joinToString(" ") { it.replaceFirstChar { c -> c.uppercaseChar() } }
            reasons.add("Same director: $name")
        }

        // Check for popular genre combinations
        val sharedGenres = likedFeatures.flatMap { it.genres }
            .intersect(candidate.genres)
        if (sharedGenres.isNotEmpty() && reasons.isEmpty()) {
            val genre = sharedGenres.first().replaceFirstChar { it.uppercaseChar() }
            reasons.add("Similar genre: $genre")
        }

        // Check for shared actors
        val sharedActors = likedFeatures.flatMap { it.actors }
            .intersect(candidate.actors)
        if (sharedActors.size >= 2 && reasons.isEmpty()) {
            reasons.add("Features favorite actors")
        }

        return if (reasons.isEmpty()) "Recommended for you" else reasons.first()
    }

    /**
     * Apply diversity to recommendations
     */
    private fun applyDiversity(
        recommendations: List<RecommendationResult>,
        limit: Int
    ): List<RecommendationResult> {
        val result = mutableListOf<RecommendationResult>()
        val seenGenres = mutableSetOf<String>()
        val seenDirectors = mutableSetOf<String>()

        for (rec in recommendations) {
            if (result.size >= limit) break

            val genres = rec.movie.genresCsv?.split(",")?.map { it.trim() }?.toSet() ?: emptySet()
            val director = rec.movie.director

            val bringsNewGenre = genres.any { it !in seenGenres }
            val bringsNewDirector = director != null && director !in seenDirectors

            if (result.size < 5 || bringsNewGenre || bringsNewDirector || result.size < limit / 2) {
                result.add(rec)
                seenGenres.addAll(genres)
                if (director != null) seenDirectors.add(director)
            }
        }

        for (rec in recommendations) {
            if (result.size >= limit) break
            if (rec !in result) result.add(rec)
        }

        return result
    }

    fun filterByGenre(results: List<RecommendationResult>, genre: String) =
        results.filter { it.movie.genresCsv?.contains(genre, ignoreCase = true) == true }

    fun filterByDecade(results: List<RecommendationResult>, decade: Int) =
        results.filter {
            val year = it.movie.releaseDate?.take(4)?.toIntOrNull() ?: 0
            year in decade..(decade + 9)
        }
}