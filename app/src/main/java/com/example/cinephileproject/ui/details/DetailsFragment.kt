package com.example.cinephileproject.ui.details

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import coil.load
import com.example.cinephileproject.BuildConfig
import com.example.cinephileproject.R
import com.example.cinephileproject.data.Repository
import com.example.cinephileproject.di.NetworkModule
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

class DetailsFragment : Fragment() {

    private val vm: DetailsViewModel by viewModels(factoryProducer = {
        val apiKey = BuildConfig.TMDB_API_KEY
        val api = NetworkModule.tmdbClient(requireContext(), apiKey)
        val repo = Repository.build(requireContext(), api)
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                DetailsViewModel(repo) as T
        }
    })

    override fun onCreateView(inflater: LayoutInflater, c: ViewGroup?, s: Bundle?): View =
        inflater.inflate(R.layout.fragment_details, c, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val movieId = requireArguments().getLong("movieId")

        val poster = view.findViewById<ImageView>(R.id.detailsPoster)
        val title = view.findViewById<TextView>(R.id.detailsTitle)
        val info = view.findViewById<TextView>(R.id.detailsInfo)
        val ratingBar = view.findViewById<RatingBar>(R.id.ratingBar)
        val favBtn = view.findViewById<MaterialButton>(R.id.favoriteBtn)
        val wlBtn = view.findViewById<MaterialButton>(R.id.watchlistBtn)

        viewLifecycleOwner.lifecycleScope.launch {
            val details = vm.loadDetails(movieId)
            val credits = vm.loadCredits(movieId)
            val director = credits.crew.firstOrNull { it.job == "Director" }?.name ?: "—"

            poster.load("https://image.tmdb.org/t/p/w500${details.posterPath ?: ""}")
            title.text = details.title
            info.text = "Director: $director\nRelease: ${details.releaseDate ?: "—"}\n\n${details.overview ?: ""}"
        }

        // Rating bar listener
        ratingBar.setOnRatingBarChangeListener { _, rating, fromUser ->
            if (fromUser) {
                viewLifecycleOwner.lifecycleScope.launch {
                    vm.setRating(movieId, rating.toDouble())
                    Toast.makeText(requireContext(), "Rated $rating stars", Toast.LENGTH_SHORT).show()
                }
            }
        }

        favBtn.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                vm.toggleFavorite(movieId)
                Toast.makeText(requireContext(), "Favorite toggled", Toast.LENGTH_SHORT).show()
            }
        }

        wlBtn.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                vm.addToCurrentWatchlist(movieId)
                Toast.makeText(requireContext(), "Added to watchlist", Toast.LENGTH_SHORT).show()
            }
        }
    }
}