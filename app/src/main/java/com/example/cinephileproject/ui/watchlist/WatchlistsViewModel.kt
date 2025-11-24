package com.example.cinephileproject.ui.watchlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cinephileproject.data.Repository
import com.example.cinephileproject.data.local.Watchlist
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class WatchlistsViewModel(private val repo: Repository) : ViewModel() {

    private val _watchlists = MutableStateFlow<List<Watchlist>>(emptyList())
    val watchlists: StateFlow<List<Watchlist>> = _watchlists

    init {
        loadWatchlists()
    }

    private fun loadWatchlists() {
        viewModelScope.launch {
            repo.watchlists().collect { list ->
                _watchlists.value = list
            }
        }
    }

    suspend fun ensureDefaultWatchlist() {
        repo.ensureDefaultWatchlist()
    }

    suspend fun setCurrentWatchlist(id: Long) {
        repo.setCurrentWatchlist(id)
    }
}