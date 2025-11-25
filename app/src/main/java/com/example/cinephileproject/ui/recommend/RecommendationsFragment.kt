package com.example.cinephileproject.ui.recommend

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.*
import coil.load
import com.example.cinephileproject.BuildConfig
import com.example.cinephileproject.R
import com.example.cinephileproject.data.Repository
import com.example.cinephileproject.data.local.MovieLite
import com.example.cinephileproject.di.NetworkModule
import com.example.cinephileproject.domain.RecommendationResult
import com.example.cinephileproject.domain.ImprovedRecommendationEngine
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

        adapter = EnhancedRecAdapter { movie ->
            findNavController().navigate(
                R.id.detailsFragment,
                bundleOf("movieId" to movie.movie.movieId)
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
                    ImprovedRecommendationEngine.filterByGenre(allRecommendations, filterText)
                }
                filterText.matches(Regex("\\d{4}s")) -> {
                    val decade = filterText.take(4).toIntOrNull() ?: 2000
                    ImprovedRecommendationEngine.filterByDecade(allRecommendations, decade)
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
                val favorites = repo.favorites().first()
                val ratings = repo.ratings().first()
                val ratingMap = ratings.associate { it.movieId to it.rating }

                val likedMovieIds = mutableSetOf<Long>()
                likedMovieIds.addAll(favorites.map { it.movieId })
                likedMovieIds.addAll(ratings.filter { it.rating >= 3.5 }.map { it.movieId })

                if (likedMovieIds.isEmpty()) {
                    progressBar.visibility = View.GONE
                    emptyText.visibility = View.VISIBLE
                    emptyText.text = "Rate movies (3.5+ stars) or add favorites to get personalized recommendations!"
                    return@launch
                }

                // Fetch liked movies with full details
                val likedMovies = likedMovieIds.mapNotNull { movieId ->
                    try {
                        val details = repo.movieDetails(movieId)
                        val credits = repo.credits(movieId)
                        val director = credits.crew.firstOrNull { it.job == "Director" }?.name
                        val castCsv = credits.cast.take(5).joinToString(",") { it.name }

                        MovieLite(
                            movieId = details.id,
                            title = details.title,
                            posterPath = details.posterPath,
                            releaseDate = details.releaseDate,
                            director = director,
                            genresCsv = null,
                            castCsv = castCsv
                        )
                    } catch (e: Exception) {
                        null
                    }
                }.toList()

                // Get candidate movies from various sources
                val searchQueries = listOf(
                    "popular", "action", "drama", "comedy",
                    "thriller", "adventure", "science fiction",
                    "romance", "horror", "mystery"
                )

                val searchResults = searchQueries.map { query ->
                    async {
                        try {
                            repo.searchMovies(query).results.take(15)
                        } catch (e: Exception) {
                            emptyList()
                        }
                    }
                }.awaitAll().flatten()

                // Enrich candidate movies with full details
                val enrichedCandidates = searchResults.distinctBy { it.id }
                    .take(150)
                    .map { t ->
                        async {
                            try {
                                val credits = repo.credits(t.id)
                                val director = credits.crew.firstOrNull { it.job == "Director" }?.name
                                val castCsv = credits.cast.take(5).joinToString(",") { it.name }

                                val genreNames = t.genreIds?.mapNotNull { genreId ->
                                    when(genreId) {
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
                                null
                            }
                        }
                    }.awaitAll().filterNotNull()

                // Use the improved TF-IDF based recommendation engine
                allRecommendations = ImprovedRecommendationEngine.recommend(
                    candidates = enrichedCandidates,
                    likedMovies = likedMovies,
                    ratings = ratingMap,
                    limit = 30
                )

                progressBar.visibility = View.GONE
                if (allRecommendations.isEmpty()) {
                    emptyText.visibility = View.VISIBLE
                    emptyText.text = "No recommendations found. Try rating more movies or adding favorites!"
                } else {
                    recycler.visibility = View.VISIBLE
                    adapter.updateRecommendations(allRecommendations)
                }
            } catch (e: Exception) {
                progressBar.visibility = View.GONE
                emptyText.visibility = View.VISIBLE
                emptyText.text = "Error loading recommendations: ${e.message}"
                e.printStackTrace()
            }
        }
    }
}

class EnhancedRecAdapter(
    private val onClick: (RecommendationResult) -> Unit
) : RecyclerView.Adapter<EnhancedRecVH>() {

    private var recommendations = listOf<RecommendationResult>()

    fun updateRecommendations(newRecs: List<RecommendationResult>) {
        recommendations = newRecs
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EnhancedRecVH {
        return EnhancedRecVH(
            LayoutInflater.from(parent.context)
                .inflate(R.layout.item_recommendation, parent, false)
        )
    }

    override fun onBindViewHolder(holder: EnhancedRecVH, position: Int) {
        holder.bind(recommendations[position], onClick)
    }

    override fun getItemCount() = recommendations.size
}

class EnhancedRecVH(v: View) : RecyclerView.ViewHolder(v) {
    fun bind(item: RecommendationResult, onClick: (RecommendationResult) -> Unit) {
        itemView.findViewById<ImageView>(R.id.poster)
            .load("https://image.tmdb.org/t/p/w185${item.movie.posterPath ?: ""}")
        itemView.findViewById<TextView>(R.id.title).text = item.movie.title
        itemView.findViewById<TextView>(R.id.matchScore).text =
            "${(item.score * 100).toInt()}% match"
        itemView.findViewById<TextView>(R.id.reason).text = item.reason

        itemView.setOnClickListener { onClick(item) }
    }
}