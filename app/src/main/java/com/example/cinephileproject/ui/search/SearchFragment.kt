package com.example.cinephileproject.ui.search

import android.os.Bundle
import android.os.Parcelable
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.*
import coil.load
import com.example.cinephileproject.BuildConfig
import com.example.cinephileproject.R
import com.example.cinephileproject.data.Repository
import com.example.cinephileproject.data.local.MovieLite
import com.example.cinephileproject.di.NetworkModule
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SearchFragment : Fragment() {
    private val vm: SearchViewModel by viewModels {
        val apiKey = BuildConfig.TMDB_API_KEY
        val api = NetworkModule.tmdbClient(requireContext(), apiKey)
        val repo = Repository.build(requireContext(), api)
        SearchViewModelFactory(repo, this)
    }

    private lateinit var recyclerView: RecyclerView
    private lateinit var searchAdapter: SearchMovieAdapter
    private var input: EditText? = null
    private var btn: MaterialButton? = null
    private var btnToggleFilters: MaterialButton? = null
    private var filterSection: View? = null
    private var spinnerYear: Spinner? = null
    private var spinnerGenre: Spinner? = null
    private var editTextDirector: EditText? = null
    private var editTextActor: EditText? = null

    private var backPressCallback: OnBackPressedCallback? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_search, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        input = view.findViewById(R.id.searchInput)
        btn = view.findViewById(R.id.searchButton)
        recyclerView = view.findViewById(R.id.recycler)
        btnToggleFilters = view.findViewById(R.id.btnToggleFilters)
        filterSection = view.findViewById(R.id.filterSection)
        spinnerYear = view.findViewById(R.id.spinnerYear)
        spinnerGenre = view.findViewById(R.id.spinnerGenre)
        editTextDirector = view.findViewById(R.id.editTextDirector)
        editTextActor = view.findViewById(R.id.editTextActor)

        setupYearSpinner()
        setupGenreSpinner()
        setupBackPressHandler()

        searchAdapter = SearchMovieAdapter(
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

        recyclerView.layoutManager = GridLayoutManager(requireContext(), 2)
        recyclerView.adapter = searchAdapter

        // Toggle filters
        btnToggleFilters?.setOnClickListener {
            if (filterSection?.visibility == View.VISIBLE) {
                filterSection?.visibility = View.GONE
                btnToggleFilters?.text = "Show Filters"
            } else {
                filterSection?.visibility = View.VISIBLE
                btnToggleFilters?.text = "Hide Filters"
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.query.collectLatest { q ->
                val current = input?.text?.toString() ?: ""
                if (current != q) input?.setText(q)
            }
        }

        input?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                vm.setQuery(s?.toString() ?: "")
            }
        })

        btn?.setOnClickListener {
            val year = spinnerYear?.selectedItem?.toString()?.toIntOrNull() ?: 0
            val genre = spinnerGenre?.selectedItem?.toString()?.takeIf { it != "All Genres" } ?: ""
            val director = editTextDirector?.text?.toString()?.trim() ?: ""
            val actor = editTextActor?.text?.toString()?.trim() ?: ""
            vm.search(year, genre, director, actor)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.results.collectLatest { list ->
                searchAdapter.updateMovies(list)
                vm.rvLayoutState?.let { state: Parcelable ->
                    recyclerView.layoutManager?.onRestoreInstanceState(state)
                    vm.rvLayoutState = null
                }
            }
        }
    }

    private fun setupBackPressHandler() {
        backPressCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Check if input field has focus or has text
                if (input?.hasFocus() == true || !input?.text.isNullOrEmpty()) {
                    // Clear search and reset
                    input?.setText("")
                    input?.clearFocus()
                    vm.clearSearch()

                    // Hide keyboard
                    val imm = requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                    imm.hideSoftInputFromWindow(input?.windowToken, 0)
                } else {
                    // Let the system handle back press (exit app or go to previous fragment)
                    isEnabled = false
                    requireActivity().onBackPressed()
                }
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backPressCallback!!)
    }

    private fun setupYearSpinner() {
        val currentYear = 2024
        val years = listOf("All") + (currentYear downTo 1900).map { it.toString() }
        spinnerYear?.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            years
        )
    }

    private fun setupGenreSpinner() {
        val genres = listOf(
            "All Genres",
            "Action",
            "Adventure",
            "Animation",
            "Comedy",
            "Crime",
            "Documentary",
            "Drama",
            "Family",
            "Fantasy",
            "History",
            "Horror",
            "Music",
            "Mystery",
            "Romance",
            "Science Fiction",
            "Thriller",
            "War",
            "Western"
        )
        spinnerGenre?.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            genres
        )
    }

    override fun onPause() {
        super.onPause()
        vm.rvLayoutState = recyclerView.layoutManager?.onSaveInstanceState()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        backPressCallback?.remove()
        input = null
        btn = null
        btnToggleFilters = null
        filterSection = null
        spinnerYear = null
        spinnerGenre = null
        editTextDirector = null
        editTextActor = null
    }
}

class SearchMovieAdapter(
    private val onClick: (MovieLite) -> Unit,
    private val onLongClick: (MovieLite) -> Boolean
) : RecyclerView.Adapter<SearchMovieViewHolder>() {

    private var movies = listOf<MovieLite>()

    fun updateMovies(newMovies: List<MovieLite>) {
        movies = newMovies
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SearchMovieViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_movie_grid, parent, false)
        return SearchMovieViewHolder(view)
    }

    override fun onBindViewHolder(holder: SearchMovieViewHolder, position: Int) {
        holder.bind(movies[position], onClick, onLongClick)
    }

    override fun getItemCount(): Int = movies.size
}

class SearchMovieViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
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