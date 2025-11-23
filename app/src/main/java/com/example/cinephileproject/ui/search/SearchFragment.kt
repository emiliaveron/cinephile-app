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
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.cinephileproject.R
import com.example.cinephileproject.data.local.MovieLite
import com.example.cinephileproject.di.NetworkModule
import com.example.cinephileproject.data.Repository
import android.widget.LinearLayout
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SearchFragment : Fragment() {
    private val vm: SearchViewModel by viewModels {
        // build repo here (the lambda runs when the Fragment is attached)
        val apiKey = BuildConfig.TMDB_API_KEY
        val api = NetworkModule.tmdbClient(requireContext(), apiKey)
        val repo = Repository.build(requireContext(), api)

        SearchViewModelFactory(repo, this) // 'this' is SavedStateRegistryOwner (Fragment)
    }


    private var recycler: RecyclerView? = null
    private var input: EditText? = null
    private var btn: MaterialButton? = null
    private var btnToggleFilters: MaterialButton? = null
    private var filterSection: LinearLayout? = null
    private var spinnerGenre: Spinner? = null
    private var spinnerYear: Spinner? = null
    private var seekBarRating: SeekBar? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_search, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        input = view.findViewById(R.id.searchInput)
        btn = view.findViewById(R.id.searchButton)
        recycler = view.findViewById(R.id.recycler)
        btnToggleFilters = view.findViewById(R.id.btnToggleFilters)
        filterSection = view.findViewById(R.id.filterSection)
        spinnerGenre = view.findViewById(R.id.spinnerGenre)
        spinnerYear = view.findViewById(R.id.spinnerYear)
        seekBarRating = view.findViewById(R.id.seekBarRating)

        val adapter = MovieAdapter(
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

        adapter.stateRestorationPolicy =
            RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY

        // Restore the query text from VM
        viewLifecycleOwner.lifecycleScope.launch {
            vm.query.collectLatest { q ->
                val current = input?.text?.toString() ?: ""
                if (current != q) input?.setText(q)
            }
        }

        // Save query as user types (search triggered by button)
        input?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                vm.setQuery(s?.toString() ?: "")
            }
        })

        // Search button → use latest saved query
        btn?.setOnClickListener {
            val selectedGenre = spinnerGenre?.selectedItem?.toString() ?: ""
            val selectedYear = spinnerYear?.selectedItem?.toString()?.toIntOrNull() ?: 0
            val rating = seekBarRating?.progress ?: 0
            vm.search(selectedGenre, selectedYear, rating)
        }

        // Observe results and restore scroll AFTER submit
        viewLifecycleOwner.lifecycleScope.launch {
            vm.results.collectLatest { list ->
                adapter.submitList(list) {
                    vm.rvLayoutState?.let { state: Parcelable ->
                        recycler?.layoutManager?.onRestoreInstanceState(state)
                        vm.rvLayoutState = null
                    }
                }
            }
        }

        // Toggle filter visibility
        btnToggleFilters?.setOnClickListener {
            if (filterSection?.visibility == View.VISIBLE) {
                filterSection?.visibility = View.GONE
                btnToggleFilters?.text = "Show Filters"
            } else {
                filterSection?.visibility = View.VISIBLE
                btnToggleFilters?.text = "Hide Filters"
            }
        }
    }

    override fun onPause() {
        super.onPause()
        vm.rvLayoutState = recycler?.layoutManager?.onSaveInstanceState()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        recycler = null
        input = null
        btn = null
        btnToggleFilters = null
        filterSection = null
        spinnerGenre = null
        spinnerYear = null
        seekBarRating = null
    }

    // -------------------------------------------------------------------
    // Inline Adapter (no separate file needed)
    // -------------------------------------------------------------------
    class MovieAdapter(
        private val onClick: (MovieLite) -> Unit,
        private val onLongClick: (MovieLite) -> Boolean
    ) : ListAdapter<MovieLite, MovieVH>(diff) {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MovieVH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_movie_grid, parent, false)
            return MovieVH(v)
        }

        override fun onBindViewHolder(holder: MovieVH, position: Int) {
            holder.bind(getItem(position), onClick, onLongClick)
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

        fun bind(
            item: MovieLite,
            onClick: (MovieLite) -> Unit,
            onLongClick: (MovieLite) -> Boolean
        ) {
            poster.load("https://image.tmdb.org/t/p/w342${item.posterPath ?: ""}")
            title.text = item.title
            director.text = item.director ?: "Director: —"
            release.text = item.releaseDate ?: "Release: —"
            itemView.setOnClickListener { onClick(item) }
            itemView.setOnLongClickListener { onLongClick(item) }
        }
    }
}

