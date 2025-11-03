package com.example.cinephileproject.ui.recommend

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.*
import coil.load
import com.example.cinephileproject.R
import com.example.cinephileproject.data.local.MovieLite

class RecommendationsFragment: Fragment(){
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? =
        inflater.inflate(R.layout.fragment_recommendations, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val recycler = view.findViewById<RecyclerView>(R.id.recycler)
        val adapter = RecAdapter()
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter
        // TODO: compute recommendations via RecommendationEngine and submit list
    }
}

class RecAdapter: ListAdapter<MovieLite, RecVH>(
    object: DiffUtil.ItemCallback<MovieLite>(){
        override fun areItemsTheSame(o: MovieLite, n: MovieLite) = o.movieId == n.movieId
        override fun areContentsTheSame(o: MovieLite, n: MovieLite) = o == n
    }
){
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        RecVH(LayoutInflater.from(parent.context).inflate(R.layout.item_watchlist_movie, parent, false))
    override fun onBindViewHolder(holder: RecVH, position: Int) = holder.bind(getItem(position))
}

class RecVH(v: View): RecyclerView.ViewHolder(v){
    fun bind(item: MovieLite){
        itemView.findViewById<android.widget.ImageView>(R.id.poster)
            .load("https://image.tmdb.org/t/p/w185${item.posterPath ?: ""}")
        itemView.findViewById<android.widget.TextView>(R.id.title).text = item.title
    }
}