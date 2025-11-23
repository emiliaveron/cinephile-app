package com.example.cinephileproject.ui.watchlist

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.*
import com.example.cinephileproject.R
import com.example.cinephileproject.data.local.Watchlist

class WatchlistsFragment: Fragment(){
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? =
        inflater.inflate(R.layout.fragment_watchlists, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val recycler = view.findViewById<RecyclerView>(R.id.recycler)
        val adapter = WatchlistAdapter(onClick = {}, onMakeCurrent = {})
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter
        // TODO: collect from ViewModel and submitList(adapter::submitList)
    }
}

class WatchlistAdapter(
    private val onClick: (Watchlist) -> Unit,
    private val onMakeCurrent: (Watchlist) -> Unit
): ListAdapter<Watchlist, WLViewHolder>(object: DiffUtil.ItemCallback<Watchlist>(){
    override fun areItemsTheSame(o: Watchlist, n: Watchlist) = o.id == n.id
    override fun areContentsTheSame(o: Watchlist, n: Watchlist) = o == n
}){
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        WLViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_watchlist, parent, false))
    override fun onBindViewHolder(holder: WLViewHolder, position: Int) =
        holder.bind(getItem(position), onClick, onMakeCurrent)
}

class WLViewHolder(v: View): RecyclerView.ViewHolder(v){
    fun bind(item: Watchlist, onClick: (Watchlist) -> Unit, onMakeCurrent: (Watchlist) -> Unit){
        itemView.findViewById<TextView>(R.id.name).text = (if (item.isCurrent) "★ " else "") + item.name
        itemView.setOnClickListener { onClick(item) }
        itemView.findViewById<Button>(R.id.btnMakeCurrent).setOnClickListener { onMakeCurrent(item) }
    }
}