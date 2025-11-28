package com.example.cinephileproject.ui.watchlist

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.*
import coil.load
import com.example.cinephileproject.BuildConfig
import com.example.cinephileproject.R
import com.example.cinephileproject.data.Repository
import com.example.cinephileproject.data.local.MovieLite
import com.example.cinephileproject.di.NetworkModule
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class WatchlistMovieWithRating(
    val movie: MovieLite,
    val rating: Double
)

class WatchlistFragment : Fragment() {

    private val vm: WatchlistViewModel by viewModels {
        val apiKey = BuildConfig.TMDB_API_KEY
        val api = NetworkModule.tmdbClient(requireContext(), apiKey)
        val repo = Repository.build(requireContext(), api)
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                WatchlistViewModel(repo) as T
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.fragment_watchlists, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val recycler = view.findViewById<RecyclerView>(R.id.recycler)
        val emptyText = view.findViewById<TextView>(R.id.emptyText)

        val adapter = WatchlistMovieAdapter(
            onClick = { movie ->
                findNavController().navigate(
                    R.id.action_watchlist_to_details,
                    bundleOf("movieId" to movie.movie.movieId)
                )
            },
            onRemove = { movie ->
                viewLifecycleOwner.lifecycleScope.launch {
                    vm.removeMovie(movie.movie.movieId)
                    Toast.makeText(requireContext(), "Removed from watchlist", Toast.LENGTH_SHORT).show()
                }
            }
        )

        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        // Observe watchlist
        viewLifecycleOwner.lifecycleScope.launch {
            vm.currentWatchlistMovies.collect { movies ->
                if (movies.isEmpty()) {
                    emptyText.visibility = View.VISIBLE
                    recycler.visibility = View.GONE
                } else {
                    emptyText.visibility = View.GONE
                    recycler.visibility = View.VISIBLE
                    adapter.updateMovies(movies)
                }
            }
        }

        vm.loadCurrentWatchlist()
    }
}

class WatchlistViewModel(private val repo: Repository) : ViewModel() {

    private val _currentWatchlistMovies = MutableStateFlow<List<WatchlistMovieWithRating>>(emptyList())
    val currentWatchlistMovies: StateFlow<List<WatchlistMovieWithRating>> = _currentWatchlistMovies

    fun loadCurrentWatchlist() {
        viewModelScope.launch {
            repo.ensureDefaultWatchlist()
            repo.currentWatchlist().collect { watchlistWithMovies ->
                val ratings = repo.ratings().first().associate { it.movieId to it.rating }
                val moviesWithRatings = watchlistWithMovies?.movies?.map { movie ->
                    WatchlistMovieWithRating(
                        movie = movie,
                        rating = ratings[movie.movieId] ?: 0.0
                    )
                } ?: emptyList()
                _currentWatchlistMovies.value = moviesWithRatings
            }
        }
    }

    suspend fun removeMovie(movieId: Long) {
        repo.removeMovieFromWatchlist(movieId)
    }
}

class WatchlistMovieAdapter(
    private val onClick: (WatchlistMovieWithRating) -> Unit,
    private val onRemove: (WatchlistMovieWithRating) -> Unit
) : RecyclerView.Adapter<WatchlistMovieVH>() {

    private var movies = listOf<WatchlistMovieWithRating>()

    fun updateMovies(newMovies: List<WatchlistMovieWithRating>) {
        movies = newMovies
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        WatchlistMovieVH(LayoutInflater.from(parent.context).inflate(R.layout.item_favorite, parent, false))

    override fun onBindViewHolder(holder: WatchlistMovieVH, position: Int) =
        holder.bind(movies[position], onClick, onRemove)

    override fun getItemCount() = movies.size
}

class WatchlistMovieVH(v: View) : RecyclerView.ViewHolder(v) {
    fun bind(item: WatchlistMovieWithRating, onClick: (WatchlistMovieWithRating) -> Unit, onRemove: (WatchlistMovieWithRating) -> Unit) {
        itemView.findViewById<ImageView>(R.id.poster).load("https://image.tmdb.org/t/p/w185${item.movie.posterPath ?: ""}")
        itemView.findViewById<TextView>(R.id.title).text = item.movie.title
        itemView.findViewById<TextView>(R.id.director).text = "Director: ${item.movie.director ?: "—"}"
        itemView.findViewById<TextView>(R.id.releaseDate).text = item.movie.releaseDate ?: "—"

        val ratingBar = itemView.findViewById<RatingBar>(R.id.ratingBar)
        ratingBar.rating = item.rating.toFloat()
        ratingBar.isEnabled = false

        itemView.findViewById<MaterialButton>(R.id.btnRemove).setOnClickListener { onRemove(item) }
        itemView.setOnClickListener { onClick(item) }
    }
}