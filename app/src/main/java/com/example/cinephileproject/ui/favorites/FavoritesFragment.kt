package com.example.cinephileproject.ui.favorites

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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class FavoriteMovieWithRating(
    val movie: MovieLite,
    val rating: Double
)

class FavoritesFragment : Fragment() {

    private val vm: FavoritesViewModel by viewModels {
        val apiKey = BuildConfig.TMDB_API_KEY
        val api = NetworkModule.tmdbClient(requireContext(), apiKey)
        val repo = Repository.build(requireContext(), api)
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                FavoritesViewModel(repo) as T
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.fragment_favorites, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val recycler = view.findViewById<RecyclerView>(R.id.recycler)
        val emptyText = view.findViewById<TextView>(R.id.emptyText)
        val progressBar = view.findViewById<android.widget.ProgressBar>(R.id.progressBar)

        val adapter = FavoritesAdapter(
            onClick = { movie ->
                findNavController().navigate(
                    R.id.action_favorites_to_details,
                    bundleOf("movieId" to movie.movie.movieId)
                )
            },
            onRemove = { movie ->
                viewLifecycleOwner.lifecycleScope.launch {
                    vm.removeFavorite(movie.movie.movieId)
                    Toast.makeText(requireContext(), "Removed from favorites", Toast.LENGTH_SHORT).show()
                }
            }
        )

        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        // Observe favorites
        viewLifecycleOwner.lifecycleScope.launch {
            vm.isLoading.collect { loading ->
                progressBar.visibility = if (loading) View.VISIBLE else View.GONE
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.favorites.collect { favorites ->
                if (favorites.isEmpty()) {
                    emptyText.visibility = View.VISIBLE
                    recycler.visibility = View.GONE
                } else {
                    emptyText.visibility = View.GONE
                    recycler.visibility = View.VISIBLE
                    adapter.updateFavorites(favorites)
                }
            }
        }

        vm.loadFavorites()
    }
}

class FavoritesViewModel(private val repo: Repository) : ViewModel() {

    private val _favorites = MutableStateFlow<List<FavoriteMovieWithRating>>(emptyList())
    val favorites: StateFlow<List<FavoriteMovieWithRating>> = _favorites

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    fun loadFavorites() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val favoritesList = repo.favorites().first()
                val ratings = repo.ratings().first().associate { it.movieId to it.rating }

                val favoritesWithDetails = favoritesList.map { favorite ->
                    async {
                        try {
                            val details = repo.movieDetails(favorite.movieId)
                            val credits = repo.credits(favorite.movieId)
                            val director = credits.crew.firstOrNull { it.job == "Director" }?.name

                            val movie = MovieLite(
                                movieId = details.id,
                                title = details.title,
                                posterPath = details.posterPath,
                                releaseDate = details.releaseDate,
                                director = director,
                                genresCsv = null,
                                castCsv = null
                            )

                            FavoriteMovieWithRating(
                                movie = movie,
                                rating = ratings[favorite.movieId] ?: 0.0
                            )
                        } catch (e: Exception) {
                            null
                        }
                    }
                }.awaitAll().filterNotNull()

                _favorites.value = favoritesWithDetails
            } finally {
                _isLoading.value = false
            }
        }
    }

    suspend fun removeFavorite(movieId: Long) {
        repo.toggleFavorite(movieId)
        loadFavorites()
    }
}

class FavoritesAdapter(
    private val onClick: (FavoriteMovieWithRating) -> Unit,
    private val onRemove: (FavoriteMovieWithRating) -> Unit
) : RecyclerView.Adapter<FavoriteVH>() {

    private var favorites = listOf<FavoriteMovieWithRating>()

    fun updateFavorites(newFavorites: List<FavoriteMovieWithRating>) {
        favorites = newFavorites
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        FavoriteVH(LayoutInflater.from(parent.context).inflate(R.layout.item_favorite, parent, false))

    override fun onBindViewHolder(holder: FavoriteVH, position: Int) =
        holder.bind(favorites[position], onClick, onRemove)

    override fun getItemCount() = favorites.size
}

class FavoriteVH(v: View) : RecyclerView.ViewHolder(v) {
    fun bind(item: FavoriteMovieWithRating, onClick: (FavoriteMovieWithRating) -> Unit, onRemove: (FavoriteMovieWithRating) -> Unit) {
        itemView.findViewById<ImageView>(R.id.poster).load("https://image.tmdb.org/t/p/w185${item.movie.posterPath ?: ""}")
        itemView.findViewById<TextView>(R.id.title).text = item.movie.title
        itemView.findViewById<TextView>(R.id.director).text = "Director: ${item.movie.director ?: "—"}"
        itemView.findViewById<TextView>(R.id.releaseDate).text = "Released: ${item.movie.releaseDate ?: "—"}"

        val ratingBar = itemView.findViewById<RatingBar>(R.id.ratingBar)
        ratingBar.rating = item.rating.toFloat()
        ratingBar.isEnabled = false

        itemView.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnRemove).setOnClickListener { onRemove(item) }
        itemView.setOnClickListener { onClick(item) }
    }
}