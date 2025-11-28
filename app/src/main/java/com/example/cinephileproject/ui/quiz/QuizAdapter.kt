package com.example.cinephileproject.ui.quiz

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.cinephileproject.R
import com.example.cinephileproject.domain.Quiz
import com.example.cinephileproject.domain.QuizDifficulty
import com.google.android.material.button.MaterialButton

class EnhancedQuizAdapter(
    private val onPlay: (Quiz) -> Unit,
    private val onDelete: (Quiz) -> Unit
) : ListAdapter<Quiz, EnhancedQuizAdapter.QuizVH>(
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
        holder.bind(quiz, onPlay, onDelete)
    }

    class QuizVH(v: View) : RecyclerView.ViewHolder(v) {
        private val titleTextView: TextView = itemView.findViewById(R.id.title)
        private val watchlistTextView: TextView = itemView.findViewById(R.id.watchlistName)
        private val difficultyBadge: TextView = itemView.findViewById(R.id.difficultyBadge)
        private val questionCount: TextView = itemView.findViewById(R.id.questionCount)
        private val playButton: MaterialButton = itemView.findViewById(R.id.btnPlay)
        private val deleteButton: MaterialButton = itemView.findViewById(R.id.btnDelete)

        fun bind(quiz: Quiz, onPlay: (Quiz) -> Unit, onDelete: (Quiz) -> Unit) {
            titleTextView.text = quiz.name
            watchlistTextView.text = "Watchlist"
            questionCount.text = "${quiz.questions.size} questions"

            // Set difficulty badge
            difficultyBadge.text = when(quiz.difficulty) {
                QuizDifficulty.EASY -> "EASY"
                QuizDifficulty.MEDIUM -> "MEDIUM"
                QuizDifficulty.HARD -> "HARD"
            }

            // Set badge color based on difficulty
            val context = itemView.context
            difficultyBadge.setBackgroundColor(when(quiz.difficulty) {
                QuizDifficulty.EASY -> context.getColor(android.R.color.holo_green_dark)
                QuizDifficulty.MEDIUM -> context.getColor(R.color.letterboxd_orange)
                QuizDifficulty.HARD -> context.getColor(android.R.color.holo_red_dark)
            })

            playButton.setOnClickListener { onPlay(quiz) }
            deleteButton.setOnClickListener { onDelete(quiz) }
        }
    }
}