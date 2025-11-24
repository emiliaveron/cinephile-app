package com.example.cinephileproject.ui.quiz

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.cinephileproject.R
import com.example.cinephileproject.domain.Quiz

class QuizAdapter(private val onPlay: (Quiz) -> Unit) : ListAdapter<Quiz, QuizAdapter.QuizVH>(
    object : DiffUtil.ItemCallback<Quiz>() {
        override fun areItemsTheSame(o: Quiz, n: Quiz) = o.id == n.id
        override fun areContentsTheSame(o: Quiz, n: Quiz) = o == n
    }
) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): QuizVH {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_quiz, parent, false)
        return QuizVH(view)
    }

    override fun onBindViewHolder(holder: QuizVH, position: Int) {
        val quiz = getItem(position)
        holder.bind(quiz, onPlay)
    }

    // ViewHolder class to bind data to the RecyclerView
    class QuizVH(v: View) : RecyclerView.ViewHolder(v) {
        private val titleTextView: TextView = itemView.findViewById(R.id.title)
        private val watchlistTextView: TextView = itemView.findViewById(R.id.watchlistName)
        private val playButton: Button = itemView.findViewById(R.id.btnPlay)

        fun bind(quiz: Quiz, onPlay: (Quiz) -> Unit) {
            titleTextView.text = quiz.name
            watchlistTextView.text = "Watchlist: ${quiz.watchlistId}"
            playButton.setOnClickListener { onPlay(quiz) }
        }
    }
}
