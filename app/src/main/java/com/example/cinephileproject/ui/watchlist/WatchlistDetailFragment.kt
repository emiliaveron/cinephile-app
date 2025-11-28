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

/**
 * Fragment for displaying the details of a specific watchlist
 * This is different from WatchlistFragment which shows the current watchlist
 */
class WatchlistDetailFragment : Fragment() {

    private val vm: WatchlistDetailViewModel by viewModels {
        val apiKey = BuildConfig.TMDB_API_KEY
        val api = NetworkModule.tmdbClient(requireContext(), apiKey)
        val repo = Repository.build(requireContext(), api)
        val watchlistId = arguments?.getLong("watchlistId") ?: 0L
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                WatchlistDetailViewModel(repo, watchlistId) as T
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.fragment_watchlist_detail, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val recycler = view.findViewById<RecyclerView>(R.id.recycler)

        val adapter = WatchlistDetailAdapter(
            onClick = { movie ->
                findNavController().navigate(
                    R.id.detailsFragment,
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

        // Observe watchlist movies
        viewLifecycleOwner.lifecycleScope.launch {
            vm.watchlistMovies.collect { movies ->
                adapter.updateMovies(movies)
            }
        }

        vm.loadWatchlist()
    }
}

class WatchlistDetailViewModel(
    private val repo: Repository,
    private val watchlistId: Long
) : ViewModel() {

    private val _watchlistMovies = MutableStateFlow<List<WatchlistMovieWithRating>>(emptyList())
    val watchlistMovies: StateFlow<List<WatchlistMovieWithRating>> = _watchlistMovies

    fun loadWatchlist() {
        viewModelScope.launch {
            repo.watchlists().collect { watchlists ->
                val watchlist = watchlists.firstOrNull { it.id == watchlistId }
                if (watchlist != null) {
                    // Load movies for this watchlist
                    // Note: You'll need to implement a method in Repository to get movies by watchlist ID
                    // For now, this is a placeholder
                    _watchlistMovies.value = emptyList()
                }
            }
        }
    }

    suspend fun removeMovie(movieId: Long) {
        repo.removeMovieFromWatchlist(movieId)
    }
}

class WatchlistDetailAdapter(
    private val onClick: (WatchlistMovieWithRating) -> Unit,
    private val onRemove: (WatchlistMovieWithRating) -> Unit
) : RecyclerView.Adapter<WatchlistDetailVH>() {

    private var movies = listOf<WatchlistMovieWithRating>()

    fun updateMovies(newMovies: List<WatchlistMovieWithRating>) {
        movies = newMovies
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        WatchlistDetailVH(LayoutInflater.from(parent.context).inflate(R.layout.item_favorite, parent, false))

    override fun onBindViewHolder(holder: WatchlistDetailVH, position: Int) =
        holder.bind(movies[position], onClick, onRemove)

    override fun getItemCount() = movies.size
}

class WatchlistDetailVH(v: View) : RecyclerView.ViewHolder(v) {
    fun bind(
        item: WatchlistMovieWithRating,
        onClick: (WatchlistMovieWithRating) -> Unit,
        onRemove: (WatchlistMovieWithRating) -> Unit
    ) {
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