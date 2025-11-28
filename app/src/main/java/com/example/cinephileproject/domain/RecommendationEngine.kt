package com.example.cinephileproject.domain

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.cinephileproject.R
import com.example.cinephileproject.data.local.MovieLite
import kotlin.math.abs
import kotlin.math.sqrt

data class RecommendationResult(
    val movie: MovieLite,
    val score: Double,
    val reason: String
)

/**
 * Advanced recommendation engine using proper similarity calculation
 * Based on genres, directors, actors, and release dates
 */
object RecommendationEngine {

    data class MovieFeatures(
        val movieId: Long,
        val movie: MovieLite,
        val genreVector: Map<String, Double>,
        val directorSet: Set<String>,
        val actorSet: Set<String>,
        val releaseDecade: Int
    )

    /**
     * Main recommendation function
     */
    fun recommend(
        candidates: List<MovieLite>,
        likedMovies: List<MovieLite>,
        ratings: Map<Long, Double> = emptyMap(),
        limit: Int = 30
    ): List<RecommendationResult> {
        if (likedMovies.isEmpty() || candidates.isEmpty()) return emptyList()

        // Calculate IDF weights for better genre/director/actor scoring
        val allMovies = likedMovies + candidates
        val genreIDF = calculateIDF(allMovies) { it.genresCsv }
        val directorIDF = calculateIDF(allMovies) { it.director }
        val actorIDF = calculateIDF(allMovies) { it.castCsv }

        // Extract features with TF-IDF weighting
        val likedFeatures = likedMovies.map { extractFeaturesWithTFIDF(it, genreIDF, directorIDF, actorIDF) }
        val candidateFeatures = candidates
            .distinctBy { it.movieId }
            .filterNot { candidate -> likedMovies.any { it.movieId == candidate.movieId } }
            .map { extractFeaturesWithTFIDF(it, genreIDF, directorIDF, actorIDF) }

        if (candidateFeatures.isEmpty()) return emptyList()

        // Calculate similarity scores for each candidate
        val recommendations = candidateFeatures.mapNotNull { candidate ->
            // Calculate individual similarities to each liked movie
            val similarityScores = likedFeatures.map { liked ->
                val rating = ratings[liked.movieId] ?: 3.5
                val weight = ((rating - 2.5) / 2.5).coerceIn(0.0, 1.0)
                val rawSimilarity = calculateEnhancedSimilarity(candidate, liked)

                // Return tuple of (weighted similarity, raw similarity, liked movie)
                Triple(rawSimilarity * weight, rawSimilarity, liked)
            }

            // Find the most similar liked movie (by raw similarity, not weighted)
            val bestMatch = similarityScores.maxByOrNull { it.second }
            val maxRawSimilarity = bestMatch?.second ?: 0.0
            val mostSimilarMovie = bestMatch?.third?.movie

            // FIXED: Lower threshold from 70% to 30% for better results
            // This allows more diverse recommendations while still maintaining quality
            if (maxRawSimilarity < 0.30) {
                return@mapNotNull null
            }

            // Calculate final score from weighted similarities
            val weightedSimilarities = similarityScores.map { it.first }
            val maxWeightedSimilarity = weightedSimilarities.maxOrNull() ?: 0.0
            val avgWeightedSimilarity = if (weightedSimilarities.isNotEmpty()) {
                weightedSimilarities.average()
            } else 0.0

            val combinedScore = (maxWeightedSimilarity * 0.7 + avgWeightedSimilarity * 0.3)

            // Generate reason showing which movie it's similar to
            val reason = generateReasonWithSimilarMovie(candidate, mostSimilarMovie, maxRawSimilarity)

            RecommendationResult(
                movie = candidate.movie,
                score = combinedScore,
                reason = reason
            )
        }

        // Sort by score and apply diversity
        val sortedRecommendations = recommendations.sortedByDescending { it.score }
        return applyDiversity(sortedRecommendations, limit)
    }

    /**
     * Calculate IDF (Inverse Document Frequency) for better weighting
     */
    private fun calculateIDF(movies: List<MovieLite>, extractor: (MovieLite) -> String?): Map<String, Double> {
        val termDocCount = mutableMapOf<String, Int>()
        val totalDocs = movies.size.toDouble()

        movies.forEach { movie ->
            val terms = extractor(movie)?.split(",")
                ?.map { it.trim().lowercase() }
                ?.filter { it.isNotEmpty() }
                ?.toSet() ?: emptySet()
            terms.forEach { term ->
                termDocCount[term] = termDocCount.getOrDefault(term, 0) + 1
            }
        }

        return termDocCount.mapValues { (_, count) ->
            kotlin.math.ln(totalDocs / count.toDouble())
        }
    }

    /**
     * Extract features with TF-IDF weighting
     */
    private fun extractFeaturesWithTFIDF(
        movie: MovieLite,
        genreIDF: Map<String, Double>,
        directorIDF: Map<String, Double>,
        actorIDF: Map<String, Double>
    ): MovieFeatures {
        // Extract and weight genres
        val genres = movie.genresCsv?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotEmpty() } ?: emptyList()

        val genreVector = genres.associateWith { genre ->
            val tf = 1.0 / genres.size.coerceAtLeast(1)
            val idf = genreIDF[genre] ?: 1.0
            tf * idf
        }

        // Extract directors and actors
        val directors = movie.director?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotEmpty() }
            ?.toSet() ?: emptySet()

        val actors = movie.castCsv?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotEmpty() }
            ?.take(10)
            ?.toSet() ?: emptySet()

        // Extract decade
        val year = movie.releaseDate?.take(4)?.toIntOrNull() ?: 2000
        val decade = (year / 10) * 10

        return MovieFeatures(
            movieId = movie.movieId,
            movie = movie,
            genreVector = genreVector,
            directorSet = directors,
            actorSet = actors,
            releaseDecade = decade
        )
    }

    /**
     * Calculate enhanced similarity between two movies
     */
    private fun calculateEnhancedSimilarity(movie1: MovieFeatures, movie2: MovieFeatures): Double {
        var similarity = 0.0

        // 1. Genre similarity (40% weight) - slightly reduced
        val genreSimilarity = weightedCosineSimilarity(movie1.genreVector, movie2.genreVector)
        similarity += genreSimilarity * 0.40

        // 2. Director similarity (30% weight) - increased importance
        val directorSimilarity = jaccardSimilarity(movie1.directorSet, movie2.directorSet)
        val directorBoost = if (movie1.directorSet.intersect(movie2.directorSet).isNotEmpty()) 0.3 else 0.0
        similarity += (directorSimilarity + directorBoost) * 0.30

        // 3. Actor similarity (20% weight)
        val actorSimilarity = jaccardSimilarity(movie1.actorSet, movie2.actorSet)
        similarity += actorSimilarity * 0.20

        // 4. Decade similarity (10% weight)
        val decadeSimilarity = when {
            movie1.releaseDecade == movie2.releaseDecade -> 1.0
            abs(movie1.releaseDecade - movie2.releaseDecade) <= 10 -> 0.6
            abs(movie1.releaseDecade - movie2.releaseDecade) <= 20 -> 0.3
            else -> 0.0
        }
        similarity += decadeSimilarity * 0.10

        return similarity.coerceIn(0.0, 1.0)
    }

    /**
     * Weighted cosine similarity
     */
    private fun weightedCosineSimilarity(vec1: Map<String, Double>, vec2: Map<String, Double>): Double {
        if (vec1.isEmpty() || vec2.isEmpty()) return 0.0

        val allKeys = vec1.keys + vec2.keys
        var dotProduct = 0.0
        var mag1 = 0.0
        var mag2 = 0.0

        for (key in allKeys) {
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
     * Jaccard similarity for sets
     */
    private fun jaccardSimilarity(set1: Set<String>, set2: Set<String>): Double {
        if (set1.isEmpty() && set2.isEmpty()) return 0.0
        if (set1.isEmpty() || set2.isEmpty()) return 0.0

        val intersection = set1.intersect(set2).size.toDouble()
        val union = set1.union(set2).size.toDouble()

        return if (union > 0) intersection / union else 0.0
    }

    /**
     * Generate a human-readable reason showing which movie it's similar to
     */
    private fun generateReasonWithSimilarMovie(
        candidate: MovieFeatures,
        similarMovie: MovieLite?,
        similarityScore: Double
    ): String {
        if (similarMovie == null) return "Recommended for you"

        val reasons = mutableListOf<String>()
        val percentage = (similarityScore * 100).toInt()

        // Check why they're similar
        val candidateGenres = candidate.genreVector.keys
        val similarGenres = similarMovie.genresCsv?.split(",")?.map { it.trim().lowercase() }?.toSet() ?: emptySet()
        val sharedGenres = candidateGenres.intersect(similarGenres)

        val candidateDirectors = candidate.directorSet
        val similarDirectors = similarMovie.director?.split(",")?.map { it.trim().lowercase() }?.toSet() ?: emptySet()
        val sharedDirectors = candidateDirectors.intersect(similarDirectors)

        val candidateActors = candidate.actorSet
        val similarActors = similarMovie.castCsv?.split(",")?.map { it.trim().lowercase() }?.toSet() ?: emptySet()
        val sharedActors = candidateActors.intersect(similarActors)

        // Build reason based on what matches
        if (sharedDirectors.isNotEmpty()) {
            val directorName = sharedDirectors.first().split(" ").joinToString(" ") {
                it.replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase() else c.toString() }
            }
            reasons.add("Same director ($directorName)")
        }

        if (sharedActors.isNotEmpty() && reasons.size < 2) {
            val actorCount = sharedActors.size
            reasons.add("$actorCount shared cast member${if (actorCount > 1) "s" else ""}")
        }

        if (sharedGenres.isNotEmpty() && reasons.isEmpty()) {
            val genreNames = sharedGenres.take(2).map {
                it.replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase() else c.toString() }
            }
            reasons.add(genreNames.joinToString(" & "))
        }

        val matchDetail = if (reasons.isNotEmpty()) " - ${reasons.joinToString(", ")}" else ""
        return "$percentage% match with ${similarMovie.title}$matchDetail"
    }

    /**
     * Apply diversity to avoid too many similar recommendations
     */
    private fun applyDiversity(
        recommendations: List<RecommendationResult>,
        limit: Int
    ): List<RecommendationResult> {
        if (recommendations.size <= limit) return recommendations

        val result = mutableListOf<RecommendationResult>()
        val seenGenres = mutableSetOf<String>()
        val seenDecades = mutableSetOf<Int>()
        val seenDirectors = mutableSetOf<String>()

        // First pass: prioritize high-scoring diverse recommendations
        for (rec in recommendations) {
            if (result.size >= limit) break

            val genres = rec.movie.genresCsv?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet() ?: emptySet()
            val decade = rec.movie.releaseDate?.take(4)?.toIntOrNull()?.let { (it / 10) * 10 }
            val director = rec.movie.director?.trim()

            val bringsNewGenre = genres.any { it !in seenGenres }
            val bringsNewDecade = decade != null && decade !in seenDecades
            val bringsNewDirector = director != null && director !in seenDirectors

            // Add if brings diversity OR is in top half of scores
            if (bringsNewGenre || bringsNewDecade || bringsNewDirector || result.size < limit / 2) {
                result.add(rec)
                seenGenres.addAll(genres)
                if (decade != null) seenDecades.add(decade)
                if (director != null) seenDirectors.add(director)
            }
        }

        // Second pass: fill remaining slots with best remaining movies
        for (rec in recommendations) {
            if (result.size >= limit) break
            if (rec !in result) {
                result.add(rec)
            }
        }

        return result.take(limit)
    }

    /**
     * Filter by genre
     */
    fun filterByGenre(results: List<RecommendationResult>, genre: String): List<RecommendationResult> {
        return results.filter {
            it.movie.genresCsv?.contains(genre, ignoreCase = true) == true
        }
    }

    /**
     * Filter by decade
     */
    fun filterByDecade(results: List<RecommendationResult>, decade: Int): List<RecommendationResult> {
        return results.filter {
            val year = it.movie.releaseDate?.take(4)?.toIntOrNull() ?: 0
            year in decade..(decade + 9)
        }
    }
}

// ------------------------- Adapter & ViewHolder -------------------------

class EnhancedRecAdapter(private val onClick: (RecommendationResult) -> Unit) : RecyclerView.Adapter<EnhancedRecVH>() {
    private var recommendations: List<RecommendationResult> = emptyList()

    fun updateRecommendations(newRecs: List<RecommendationResult>) {
        recommendations = newRecs
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EnhancedRecVH {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_recommendation, parent, false)
        return EnhancedRecVH(view)
    }

    override fun onBindViewHolder(holder: EnhancedRecVH, position: Int) {
        holder.bind(recommendations[position], onClick)
    }

    override fun getItemCount(): Int = recommendations.size
}

class EnhancedRecVH(v: View) : RecyclerView.ViewHolder(v) {
    fun bind(item: RecommendationResult, onClick: (RecommendationResult) -> Unit) {
        val poster = itemView.findViewById<android.widget.ImageView>(R.id.poster)
        val title = itemView.findViewById<TextView>(R.id.title)
        val score = itemView.findViewById<TextView>(R.id.matchScore)
        val reason = itemView.findViewById<TextView>(R.id.reason)

        poster.load("https://image.tmdb.org/t/p/w185${item.movie.posterPath ?: ""}")
        title.text = item.movie.title ?: "Unknown"

        // Extract percentage from reason
        val percentageMatch = item.reason.substringBefore("%").substringAfterLast(" ").toIntOrNull()
        score.text = if (percentageMatch != null) "$percentageMatch% match" else "${(item.score * 100).toInt()}% match"

        reason.text = item.reason

        itemView.setOnClickListener { onClick(item) }
    }
}