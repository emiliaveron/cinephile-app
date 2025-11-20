package com.example.cinephileproject.ui.quiz

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.cinephileproject.R
import com.example.cinephileproject.domain.QuizEngine
import com.example.cinephileproject.data.local.MovieLite

class QuizListFragment : Fragment() {

    private lateinit var adapter: QuizAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.fragment_quiz_list, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize RecyclerView and Adapter
        val recycler = view.findViewById<RecyclerView>(R.id.recycler)
        adapter = QuizAdapter(onPlay = { quiz ->
            // Navigate to the QuizPlayFragment and pass the selected quiz
            val bundle = Bundle().apply {
                putParcelable("quiz", quiz)  // Pass the selected quiz to the next fragment
            }
            findNavController().navigate(R.id.action_quizListFragment_to_quizPlayFragment, bundle)  // Use the defined action
        })
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        // Create Quiz Button logic
        view.findViewById<Button>(R.id.btnCreateQuiz).setOnClickListener {
            // Assuming `getMovies()` gets the list of movies from your data source
            val movies = getMovies()  // Replace with actual method to fetch movie data
            val watchlistId = 123L  // Example watchlist ID; replace with actual

            // Generate a quiz using the QuizEngine
            val quiz = QuizEngine.generate("Movie Quiz", watchlistId, movies)

            // Update the adapter with the generated quiz
            adapter.submitList(listOf(quiz))
        }
    }

    // Fetching movies (replace with actual data fetching logic)
    private fun getMovies(): List<MovieLite> {
        // This method should fetch movies, e.g., from a database or API
        return listOf()  // Replace with actual movie data
    }
}
