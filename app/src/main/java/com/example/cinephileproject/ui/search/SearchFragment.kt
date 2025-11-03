package com.example.cinephileproject.ui.search

import android.os.Bundle
import android.os.Parcelable
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AbstractSavedStateViewModelFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.cinephileproject.R
import com.example.cinephileproject.data.Repository
import com.example.cinephileproject.data.local.MovieLite
import com.example.cinephileproject.di.NetworkModule
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch



class SearchFragment : Fragment() {

    private val vm: SearchViewModel by viewModels(factoryProducer = {
        val apiKey = System.getenv("TMDB_API_KEY") ?: "34d308c7022783eeaf3b21097d60a575"
        val api = com.example.cinephileproject.di.NetworkModule.tmdbClient(requireContext(), apiKey)
        val repo = com.example.cinephileproject.data.Repository.build(requireContext(), api)
        object : androidx.lifecycle.AbstractSavedStateViewModelFactory(this@SearchFragment, null) {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(
                key: String,
                modelClass: Class<T>,
                handle: androidx.lifecycle.SavedStateHandle
            ): T = SearchViewModel(repo, handle) as T
        }
    })


    private var recycler: RecyclerView? = null
    private var input: EditText? = null
    private var btn: MaterialButton? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_search, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        input = view.findViewById(R.id.searchInput)
        btn = view.findViewById(R.id.searchButton)
        recycler = view.findViewById(R.id.recycler)

        val adapter = MovieGridAdapter(
            onClick = { movie ->
                findNavController().navigate(
                    R.id.action_search_to_details,
                    bundleOf("movieId" to movie.movieId)
                )
            },
            onLongClick = { movie ->
                vm.addToWatchlist(movie)
                Toast.makeText(requireContext(), "Added to watchlist.", Toast.LENGTH_SHORT).show()
                true
            }
        )

        recycler?.apply {
            layoutManager = GridLayoutManager(requireContext(), 2)
            this.adapter = adapter
        }

        // Ensure RV can restore once data exists
        adapter.stateRestorationPolicy =
            RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY

        // Restore the query text from VM
        viewLifecycleOwner.lifecycleScope.launch {
            vm.query.collectLatest { q ->
                val current = input?.text?.toString() ?: ""
                if (current != q) input?.setText(q)
            }
        }

        // Save query as user types (search is triggered by button)
        input?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                vm.setQuery(s?.toString() ?: "")
            }
        })

        // Search button → use latest saved query
        btn?.setOnClickListener { vm.search() }

        // Observe results and restore scroll AFTER submit
        viewLifecycleOwner.lifecycleScope.launch {
            vm.results.collectLatest { list ->
                adapter.submitList(list) {
                    vm.rvLayoutState?.let { state: Parcelable ->
                        recycler?.layoutManager?.onRestoreInstanceState(state)
                        vm.rvLayoutState = null // restore only once
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        // Save current scroll position
        vm.rvLayoutState = recycler?.layoutManager?.onSaveInstanceState()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        recycler = null
        input = null
        btn = null
    }
}

class MovieGridAdapter(
    private val onClick: (MovieLite) -> Unit,
    private val onLongClick: (MovieLite) -> Boolean
) : ListAdapter<MovieLite, MovieVH>(diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MovieVH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_movie_grid, parent, false)
        return MovieVH(v)
    }

    override fun onBindViewHolder(holder: MovieVH, position: Int) {
        val item = getItem(position)
        holder.bind(item, onClick, onLongClick)
    }

    companion object {
        val diff = object : DiffUtil.ItemCallback<MovieLite>() {
            override fun areItemsTheSame(oldItem: MovieLite, newItem: MovieLite) =
                oldItem.movieId == newItem.movieId
            override fun areContentsTheSame(oldItem: MovieLite, newItem: MovieLite) =
                oldItem == newItem
        }
    }
}

class MovieVH(v: View) : RecyclerView.ViewHolder(v) {
    private val poster: ImageView = itemView.findViewById(R.id.poster)
    private val title: TextView = itemView.findViewById(R.id.title)
    private val director: TextView = itemView.findViewById(R.id.director)
    private val release: TextView = itemView.findViewById(R.id.releaseDate)

    fun bind(item: MovieLite, onClick: (MovieLite) -> Unit, onLongClick: (MovieLite) -> Boolean) {
        poster.load("https://image.tmdb.org/t/p/w342${item.posterPath ?: ""}")
        title.text = item.title
        director.text = item.director ?: "Director: —"
        release.text = item.releaseDate ?: "Release: —"
        itemView.setOnClickListener { onClick(item) }
        itemView.setOnLongClickListener { onLongClick(item) }
    }
}
