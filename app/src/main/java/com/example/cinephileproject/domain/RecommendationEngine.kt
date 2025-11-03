package com.example.cinephileproject.domain

import com.example.cinephileproject.data.local.MovieLite
import kotlin.math.sqrt

object RecommendationEngine {
    fun recommend(candidates: List<MovieLite>, liked: List<MovieLite>): List<Pair<MovieLite, Double>> {
        if (liked.isEmpty()) return candidates.map { it to 0.0 }

        val genreWeights = mutableMapOf<String, Double>()
        val directorWeights = mutableMapOf<String, Double>()
        val actorWeights = mutableMapOf<String, Double>()

        liked.forEach { m ->
            m.genresCsv?.split(",")?.map { it.trim() }?.forEach { g -> genreWeights[g] = genreWeights.getOrDefault(g, 0.0) + 1 }
            m.director?.let { d -> directorWeights[d] = directorWeights.getOrDefault(d, 0.0) + 1.5 }
            m.castCsv?.split(",")?.map { it.trim() }?.forEach { a -> actorWeights[a] = actorWeights.getOrDefault(a, 0.0) + 0.5 }
        }

        fun normalize(map: MutableMap<String, Double>) {
            val norm = sqrt(map.values.sumOf { it * it })
            if (norm != 0.0) map.keys.forEach { k -> map[k] = map[k]!! / norm }
        }
        normalize(genreWeights); normalize(directorWeights); normalize(actorWeights)

        fun score(movie: MovieLite): Double {
            var s = 0.0
            movie.genresCsv?.split(",")?.map { it.trim() }?.forEach { s += genreWeights[it] ?: 0.0 }
            movie.director?.let { s += 1.5 * (directorWeights[it] ?: 0.0) }
            movie.castCsv?.split(",")?.map { it.trim() }?.forEach { s += 0.5 * (actorWeights[it] ?: 0.0) }
            return s
        }

        return candidates
            .distinctBy { it.movieId }
            .map { it to score(it) }
            .sortedByDescending { it.second }
    }
}