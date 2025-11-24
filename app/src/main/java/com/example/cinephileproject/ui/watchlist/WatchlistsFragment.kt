package com.example.cinephileproject.ui.watchlist

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.*
import com.example.cinephileproject.BuildConfig
import com.example.cinephileproject.R
import com.example.cinephileproject.data.Repository
import com.example.cinephileproject.data.local.Watchlist
import com.example.cinephileproject.di.NetworkModule
import kotlinx.coroutines.launch

class WatchlistsFragment : Fragment() {

    private val vm: WatchlistsViewModel by viewModels {
        val apiKey = BuildConfig.TMDB_API_KEY
        val api = NetworkModule.tmdbClient(requireContext(), apiKey)
        val repo = Repository.build(requireContext(), api)
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                WatchlistsViewModel(repo) as T
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.fragment_watchlists, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val recycler = view.findViewById<RecyclerView>(R.id.recycler)

        val adapter = WatchlistAdapter(
            onClick = { watchlist ->
                // Navigate to watchlist detail
                val bundle = Bundle().apply {
                    putLong("watchlistId", watchlist.id)
                }
                findNavController().navigate(R.id.action_watchlist_to_details, bundle)
            },
            onMakeCurrent = { watchlist ->
                viewLifecycleOwner.lifecycleScope.launch {
                    vm.setCurrentWatchlist(watchlist.id)
                    Toast.makeText(requireContext(), "${watchlist.name} is now current", Toast.LENGTH_SHORT).show()
                }
            }
        )

        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        // Observe watchlists
        viewLifecycleOwner.lifecycleScope.launch {
            vm.watchlists.collect { watchlists ->
                adapter.updateWatchlists(watchlists)
            }
        }

        // Ensure default watchlist exists
        viewLifecycleOwner.lifecycleScope.launch {
            vm.ensureDefaultWatchlist()
        }
    }
}

class WatchlistAdapter(
    private val onClick: (Watchlist) -> Unit,
    private val onMakeCurrent: (Watchlist) -> Unit
) : RecyclerView.Adapter<WLViewHolder>() {

    private var watchlists = listOf<Watchlist>()

    fun updateWatchlists(newList: List<Watchlist>) {
        watchlists = newList
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        WLViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_watchlist, parent, false))

    override fun onBindViewHolder(holder: WLViewHolder, position: Int) =
        holder.bind(watchlists[position], onClick, onMakeCurrent)

    override fun getItemCount() = watchlists.size
}

class WLViewHolder(v: View) : RecyclerView.ViewHolder(v) {
    fun bind(item: Watchlist, onClick: (Watchlist) -> Unit, onMakeCurrent: (Watchlist) -> Unit) {
        itemView.findViewById<TextView>(R.id.name).text = (if (item.isCurrent) "★ " else "") + item.name
        itemView.setOnClickListener { onClick(item) }
        itemView.findViewById<Button>(R.id.btnMakeCurrent).setOnClickListener { onMakeCurrent(item) }
    }
}