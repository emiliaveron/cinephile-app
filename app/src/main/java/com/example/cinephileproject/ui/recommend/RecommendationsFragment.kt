package com.example.cinephileproject.ui.recommend

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.*
import coil.load
import com.example.cinephileproject.BuildConfig
import com.example.cinephileproject.R
import com.example.cinephileproject.data.Repository
import com.example.cinephileproject.data.local.MovieLite
import com.example.cinephileproject.di.NetworkModule
import com.example.cinephileproject.domain.RecommendationEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class RecommendationsFragment: Fragment() {
    private lateinit var repo: Repository

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? =
        inflater.inflate(R.layout.fragment_recommendations, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize repo
        val apiKey = BuildConfig.TMDB_API_KEY
        val api = NetworkModule.tmdbClient(requireContext(), apiKey)
        repo = Repository.build(requireContext(), api)

        val recycler = view.findViewById<RecyclerView>(R.id.recycler)
        val progressBar = view.findViewById<ProgressBar>(R.id.progressBar)
        val emptyText = view.findViewById<TextView>(R.id.emptyText)

        val adapter = RecAdapter()
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            progressBar.visibility = View.VISIBLE

            try {
                // Get favorites and rated movies
                val favorites = repo.favorites().first()
                val ratings = repo.ratings().first()

                // Get movie IDs that user liked
                val likedMovieIds = mutableSetOf<Long>()
                likedMovieIds.addAll(favorites.map { it.movieId })
                likedMovieIds.addAll(ratings.filter { it.rating >= 3.5 }.map { it.movieId })

                if (likedMovieIds.isEmpty()) {
                    emptyText.visibility = View.VISIBLE
                    emptyText.text = "Rate movies or add favorites to get recommendations!"
                    recycler.visibility = View.GONE
                    progressBar.visibility = View.GONE
                    return@launch
                }

                // Fetch liked movies details from API
                val likedMovies = likedMovieIds.map { movieId ->
                    async {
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
                    }
                }.awaitAll().filterNotNull()

                // Get candidates from search
                val searchResult = repo.searchMovies("popular")
                val candidates = searchResult.results.map { t ->
                    MovieLite(
                        movieId = t.id,
                        title = t.title,
                        posterPath = t.posterPath,
                        releaseDate = t.releaseDate,
                        director = null,
                        genresCsv = null,
                        castCsv = null
                    )
                }.filterNot { likedMovieIds.contains(it.movieId) }

                // Get recommendations
                val recommended = RecommendationEngine.recommend(candidates, likedMovies)
                    .take(20)
                    .map { it.first }

                if (recommended.isEmpty()) {
                    emptyText.visibility = View.VISIBLE
                    emptyText.text = "No recommendations found"
                    recycler.visibility = View.GONE
                } else {
                    emptyText.visibility = View.GONE
                    recycler.visibility = View.VISIBLE
                    adapter.submitList(recommended)
                }
            } catch (e: Exception) {
                emptyText.visibility = View.VISIBLE
                emptyText.text = "Error loading recommendations"
                recycler.visibility = View.GONE
                e.printStackTrace()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }
}

class RecAdapter : ListAdapter<MovieLite, RecVH>(
    object : DiffUtil.ItemCallback<MovieLite>() {
        override fun areItemsTheSame(o: MovieLite, n: MovieLite) = o.movieId == n.movieId
        override fun areContentsTheSame(o: MovieLite, n: MovieLite) = o == n
    }
) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecVH {
        return RecVH(LayoutInflater.from(parent.context).inflate(R.layout.item_watchlist_movie, parent, false))
    }

    override fun onBindViewHolder(holder: RecVH, position: Int) {
        holder.bind(getItem(position))
    }
}

class RecVH(v: View) : RecyclerView.ViewHolder(v) {
    fun bind(item: MovieLite) {
        itemView.findViewById<android.widget.ImageView>(R.id.poster)
            .load("https://image.tmdb.org/t/p/w185${item.posterPath ?: ""}")
        itemView.findViewById<android.widget.TextView>(R.id.title).text = item.title
    }
}