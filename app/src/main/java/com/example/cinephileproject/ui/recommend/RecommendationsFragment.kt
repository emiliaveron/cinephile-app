package com.example.cinephileproject.ui.recommend

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.*
import coil.load
import com.example.cinephileproject.R
import com.example.cinephileproject.data.local.MovieLite
import com.example.cinephileproject.domain.RecommendationEngine

class RecommendationsFragment: Fragment() {
    private lateinit var recommendationEngine: RecommendationEngine

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? =
        inflater.inflate(R.layout.fragment_recommendations, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize the recommendation engine
        recommendationEngine = RecommendationEngine

        // Setup the RecyclerView and Adapter
        val recycler = view.findViewById<RecyclerView>(R.id.recycler)
        val adapter = RecAdapter()
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        // Fetch all movies (replace with your actual data fetching method)
        val allMovies = getMovies()  // Replace with actual movies data
        // Fetch movies the user has liked (replace with actual data fetching)
        val likedMovies = getLikedMovies()  // Replace with actual liked movies data

        // Get the recommendations based on the liked movies
        val recommendedMovies = recommendationEngine.recommend(allMovies, likedMovies)

        // Submit the recommended movies to the adapter
        adapter.submitList(recommendedMovies.map { it.first })  // Only passing the MovieLite objects to the adapter
    }

    // Example method to fetch all movies (replace with actual method)
    private fun getMovies(): List<MovieLite> {
        // This should return a list of all available movies, you can fetch from a repository or API
        return listOf()  // Replace with actual movie data
    }

    // Example method to fetch liked movies (replace with actual method)
    private fun getLikedMovies(): List<MovieLite> {
        // This should return a list of movies the user has liked or interacted with
        return listOf()  // Replace with actual liked movies data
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
