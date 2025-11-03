package com.example.cinephileproject.ui.quiz

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.*
import com.example.cinephileproject.R
import com.example.cinephileproject.domain.Quiz

class QuizListFragment: Fragment(){
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? =
        inflater.inflate(R.layout.fragment_quiz_list, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val recycler = view.findViewById<RecyclerView>(R.id.recycler)
        val adapter = QuizAdapter(onPlay = {})
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter
        view.findViewById<Button>(R.id.btnCreateQuiz).setOnClickListener {
            // TODO: generate quiz from current watchlist with QuizEngine and store/display it
        }
    }
}

class QuizAdapter(private val onPlay: (Quiz)->Unit): ListAdapter<Quiz, QuizVH>(
    object: DiffUtil.ItemCallback<Quiz>(){
        override fun areItemsTheSame(o: Quiz, n: Quiz) = o.id == n.id
        override fun areContentsTheSame(o: Quiz, n: Quiz) = o == n
    }
){
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        QuizVH(LayoutInflater.from(parent.context).inflate(R.layout.item_quiz, parent, false))
    override fun onBindViewHolder(holder: QuizVH, position: Int) = holder.bind(getItem(position), onPlay)
}

class QuizVH(v: View): RecyclerView.ViewHolder(v){
    fun bind(item: Quiz, onPlay: (Quiz)->Unit){
        itemView.findViewById<TextView>(R.id.title).text = item.name
        itemView.findViewById<TextView>(R.id.watchlistName).text = "Watchlist: ${item.watchlistId}"
        itemView.findViewById<Button>(R.id.btnPlay).setOnClickListener { onPlay(item) }
    }
}