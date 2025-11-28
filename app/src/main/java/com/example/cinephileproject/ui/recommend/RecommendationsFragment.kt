package com.example.cinephileproject.ui.recommend

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.*
import com.example.cinephileproject.BuildConfig
import com.example.cinephileproject.R
import com.example.cinephileproject.data.Repository
import com.example.cinephileproject.data.local.MovieLite
import com.example.cinephileproject.di.NetworkModule
import com.example.cinephileproject.domain.EnhancedRecAdapter
import com.example.cinephileproject.domain.RecommendationEngine
import com.example.cinephileproject.domain.RecommendationResult
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class RecommendationsFragment: Fragment() {
    private lateinit var repo: Repository
    private var allRecommendations = listOf<RecommendationResult>()
    private lateinit var adapter: EnhancedRecAdapter

    private val genericTitles = setOf(
        "action", "action!", "comedy", "comedy!", "drama", "drama!",
        "thriller", "thriller!", "horror", "horror!", "romance", "romance!",
        "adventure", "fantasy", "mystery", "sci-fi", "documentary",
        "suspense", "terror", "western"
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? =
        inflater.inflate(R.layout.fragment_recommendations, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val apiKey = BuildConfig.TMDB_API_KEY
        val api = NetworkModule.tmdbClient(requireContext(), apiKey)
        repo = Repository.build(requireContext(), api)

        val recycler = view.findViewById<RecyclerView>(R.id.recycler)
        val progressBar = view.findViewById<ProgressBar>(R.id.progressBar)
        val emptyText = view.findViewById<TextView>(R.id.emptyText)
        val btnRefresh = view.findViewById<MaterialButton>(R.id.btnRefresh)
        val chipGroup = view.findViewById<ChipGroup>(R.id.chipGroupFilters)

        adapter = EnhancedRecAdapter { result ->
            findNavController().navigate(
                R.id.detailsFragment,
                bundleOf("movieId" to result.movie.movieId)
            )
        }
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        setupFilterChips(chipGroup)

        btnRefresh.setOnClickListener {
            loadRecommendations(progressBar, emptyText, recycler)
        }

        loadRecommendations(progressBar, emptyText, recycler)
    }

    private fun setupFilterChips(chipGroup: ChipGroup) {
        chipGroup.setOnCheckedStateChangeListener { group, checkedIds ->
            if (checkedIds.isEmpty()) {
                adapter.updateRecommendations(allRecommendations)
                return@setOnCheckedStateChangeListener
            }

            val selectedChip = view?.findViewById<Chip>(checkedIds.first())
            val filterText = selectedChip?.text?.toString() ?: return@setOnCheckedStateChangeListener

            val filtered = when {
                filterText in listOf("Action", "Drama", "Comedy") -> {
                    RecommendationEngine.filterByGenre(allRecommendations, filterText)
                }
                filterText.matches(Regex("\\d{4}s")) -> {
                    val decade = filterText.take(4).toIntOrNull() ?: 2000
                    RecommendationEngine.filterByDecade(allRecommendations, decade)
                }
                else -> allRecommendations
            }

            adapter.updateRecommendations(filtered)
        }
    }

    private fun loadRecommendations(progressBar: ProgressBar, emptyText: TextView, recycler: RecyclerView) {
        viewLifecycleOwner.lifecycleScope.launch {
            progressBar.visibility = View.VISIBLE
            emptyText.visibility = View.GONE
            recycler.visibility = View.GONE

            try {
                Log.d("Recommendations", "Starting to load recommendations...")

                val favorites = repo.favorites().first()
                val ratings = repo.ratings().first()
                val ratingMap = ratings.associate { it.movieId to it.rating }

                Log.d("Recommendations", "Favorites: ${favorites.size}, Ratings: ${ratings.size}")

                val likedMovieIds = mutableSetOf<Long>()
                likedMovieIds.addAll(favorites.map { it.movieId })
                likedMovieIds.addAll(ratings.filter { it.rating >= 3.5 }.map { it.movieId })

                Log.d("Recommendations", "Total liked movie IDs: ${likedMovieIds.size}")

                if (likedMovieIds.isEmpty()) {
                    progressBar.visibility = View.GONE
                    emptyText.visibility = View.VISIBLE
                    emptyText.text = "Rate movies (3.5+ stars) or add favorites to get personalized recommendations!"
                    return@launch
                }

                // Fetch liked movies WITH genres (simplified approach)
                val likedMovies = likedMovieIds.map { movieId ->
                    async {
                        try {
                            val details = repo.movieDetails(movieId)
                            val credits = repo.credits(movieId)
                            val director = credits.crew.firstOrNull { it.job == "Director" }?.name
                            val castCsv = credits.cast.take(5).joinToString(",") { it.name }

                            // Try to get genres - if it fails, use empty string
                            var genreNames = ""
                            try {
                                val searchResult = repo.searchMovies(details.title).results.firstOrNull { it.id == movieId }
                                genreNames = searchResult?.genreIds?.mapNotNull { genreId ->
                                    mapGenreIdToName(genreId)
                                }?.joinToString(",") ?: ""
                            } catch (e: Exception) {
                                Log.e("Recommendations", "Failed to get genres for ${details.title}: ${e.message}")
                            }

                            Log.d("Recommendations", "Liked movie: ${details.title}, Genres: $genreNames, Director: $director")

                            MovieLite(
                                movieId = details.id,
                                title = details.title,
                                posterPath = details.posterPath,
                                releaseDate = details.releaseDate,
                                director = director,
                                genresCsv = genreNames,
                                castCsv = castCsv
                            )
                        } catch (e: Exception) {
                            Log.e("Recommendations", "Failed to fetch liked movie: ${e.message}")
                            null
                        }
                    }
                }.awaitAll().filterNotNull()

                Log.d("Recommendations", "Fetched ${likedMovies.size} liked movies with details")

                if (likedMovies.isEmpty()) {
                    progressBar.visibility = View.GONE
                    emptyText.visibility = View.VISIBLE
                    emptyText.text = "Could not load your liked movies. Please try again."
                    return@launch
                }

                // Get candidates - simplified list
                val popularMovies = listOf(
                    "inception", "interstellar", "dark knight", "matrix", "forrest gump",
                    "pulp fiction", "shawshank redemption", "godfather", "titanic", "avatar",
                    "parasite", "joker", "dune", "blade runner", "arrival",
                    "gladiator", "braveheart", "fight club", "se7en", "memento"
                )

                Log.d("Recommendations", "Searching for ${popularMovies.size} popular movies...")

                val searchResults = popularMovies.map { query ->
                    async {
                        try {
                            repo.searchMovies(query).results.take(5)
                        } catch (e: Exception) {
                            Log.e("Recommendations", "Search failed for $query: ${e.message}")
                            emptyList()
                        }
                    }
                }.awaitAll().flatten()

                Log.d("Recommendations", "Found ${searchResults.size} search results")

                // Enrich candidates
                val enrichedCandidates = searchResults
                    .distinctBy { it.id }
                    .filterNot { likedMovieIds.contains(it.id) }
                    .filterNot { movie ->
                        val title = movie.title.trim().lowercase()
                        title in genericTitles || title.length < 3
                    }
                    .take(200) // Reduced to 50 for faster processing
                    .map { t ->
                        async {
                            try {
                                val credits = repo.credits(t.id)
                                val director = credits.crew.firstOrNull { it.job == "Director" }?.name
                                val castCsv = credits.cast.take(5).joinToString(",") { it.name }

                                val genreNames = t.genreIds?.mapNotNull { genreId ->
                                    mapGenreIdToName(genreId)
                                }?.joinToString(",") ?: ""

                                MovieLite(
                                    movieId = t.id,
                                    title = t.title,
                                    posterPath = t.posterPath,
                                    releaseDate = t.releaseDate,
                                    director = director,
                                    genresCsv = genreNames,
                                    castCsv = castCsv
                                )
                            } catch (e: Exception) {
                                Log.e("Recommendations", "Failed to enrich candidate ${t.title}: ${e.message}")
                                null
                            }
                        }
                    }.awaitAll().filterNotNull()

                Log.d("Recommendations", "Enriched ${enrichedCandidates.size} candidates")

                if (enrichedCandidates.isEmpty()) {
                    progressBar.visibility = View.GONE
                    emptyText.visibility = View.VISIBLE
                    emptyText.text = "Could not find candidate movies. Please try again."
                    return@launch
                }

                // Run recommendation engine
                Log.d("Recommendations", "Running recommendation engine...")
                allRecommendations = RecommendationEngine.recommend(
                    candidates = enrichedCandidates,
                    likedMovies = likedMovies,
                    ratings = ratingMap,
                    limit = 30
                )

                Log.d("Recommendations", "Got ${allRecommendations.size} recommendations")

                progressBar.visibility = View.GONE
                if (allRecommendations.isEmpty()) {
                    emptyText.visibility = View.VISIBLE
                    emptyText.text = "No recommendations found. Try rating more movies!"
                } else {
                    recycler.visibility = View.VISIBLE
                    adapter.updateRecommendations(allRecommendations)
                    Toast.makeText(requireContext(), "Found ${allRecommendations.size} recommendations!", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Log.e("Recommendations", "Error: ${e.message}", e)
                progressBar.visibility = View.GONE
                emptyText.visibility = View.VISIBLE
                emptyText.text = "Error loading recommendations: ${e.message}"
                e.printStackTrace()
            }
        }
    }

    private fun mapGenreIdToName(genreId: Int): String? {
        return when(genreId) {
            28 -> "Action"
            12 -> "Adventure"
            16 -> "Animation"
            35 -> "Comedy"
            80 -> "Crime"
            99 -> "Documentary"
            18 -> "Drama"
            10751 -> "Family"
            14 -> "Fantasy"
            36 -> "History"
            27 -> "Horror"
            10402 -> "Music"
            9648 -> "Mystery"
            10749 -> "Romance"
            878 -> "Science Fiction"
            10770 -> "TV Movie"
            53 -> "Thriller"
            10752 -> "War"
            37 -> "Western"
            else -> null
        }
    }
}