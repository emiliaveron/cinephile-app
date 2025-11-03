package com.example.cinephileproject.ui.watchlist

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.*
import coil.load
import com.example.cinephileproject.R
import com.example.cinephileproject.data.local.MovieLite

class WatchlistDetailFragment: Fragment(){
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? =
        inflater.inflate(R.layout.fragment_watchlist_detail, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val recycler = view.findViewById<RecyclerView>(R.id.recycler)
        val adapter = WLMoviesAdapter(onDelete = {})
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter
        // TODO: collect movies from ViewModel and submit list
    }
}

class WLMoviesAdapter(private val onDelete: (MovieLite)->Unit): ListAdapter<MovieLite, WLMovieVH>(
    object : DiffUtil.ItemCallback<MovieLite>(){
        override fun areItemsTheSame(o: MovieLite, n: MovieLite) = o.movieId == n.movieId
        override fun areContentsTheSame(o: MovieLite, n: MovieLite) = o == n
    }
){
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        WLMovieVH(LayoutInflater.from(parent.context).inflate(R.layout.item_watchlist_movie, parent, false))
    override fun onBindViewHolder(holder: WLMovieVH, position: Int) =
        holder.bind(getItem(position), onDelete)
}

class WLMovieVH(v: View): RecyclerView.ViewHolder(v){
    fun bind(item: MovieLite, onDelete: (MovieLite)->Unit){
        itemView.findViewById<ImageView>(R.id.poster).load("https://image.tmdb.org/t/p/w185${item.posterPath ?: ""}")
        itemView.findViewById<TextView>(R.id.title).text = item.title
        itemView.findViewById<ImageButton>(R.id.btnDelete).setOnClickListener { onDelete(item) }
    }
}