package com.example.cinephileproject.ui.quiz

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.cinephileproject.BuildConfig
import com.example.cinephileproject.R
import com.example.cinephileproject.data.Repository
import com.example.cinephileproject.di.NetworkModule
import com.example.cinephileproject.domain.Quiz
import com.example.cinephileproject.domain.QuizDifficulty
import com.example.cinephileproject.domain.QuizEngine
import com.example.cinephileproject.domain.QuizMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class QuizListFragment : Fragment() {

    private lateinit var adapter: QuizAdapter
    private lateinit var repo: Repository
    private val quizzes = mutableListOf<Quiz>()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.fragment_quiz_list, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val apiKey = BuildConfig.TMDB_API_KEY
        val api = NetworkModule.tmdbClient(requireContext(), apiKey)
        repo = Repository.build(requireContext(), api)

        val recycler = view.findViewById<RecyclerView>(R.id.recycler)
        adapter = QuizAdapter(onPlay = { quiz ->
            val bundle = Bundle().apply {
                putParcelable("quiz", quiz)
            }
            findNavController().navigate(R.id.action_quizListFragment_to_quizPlayFragment, bundle)
        })
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        view.findViewById<Button>(R.id.btnCreateQuiz).setOnClickListener {
            showQuizCreationDialog()
        }
    }

    private fun showQuizCreationDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_create_quiz, null)
        val difficultySpinner = dialogView.findViewById<Spinner>(R.id.spinnerDifficulty)
        val modeSpinner = dialogView.findViewById<Spinner>(R.id.spinnerMode)
        val questionCountSeekBar = dialogView.findViewById<SeekBar>(R.id.seekBarQuestionCount)
        val questionCountText = dialogView.findViewById<TextView>(R.id.textQuestionCount)

        // Setup difficulty spinner
        difficultySpinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            listOf("Easy", "Medium", "Hard")
        )
        difficultySpinner.setSelection(1) // Default to Medium

        // Setup mode spinner
        modeSpinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            listOf("Classic", "Survival", "Time Attack")
        )

        // Setup question count
        questionCountSeekBar.max = 20
        questionCountSeekBar.progress = 10
        questionCountText.text = "Questions: 10"
        questionCountSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val count = maxOf(5, progress)
                questionCountText.text = "Questions: $count"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        AlertDialog.Builder(requireContext())
            .setTitle("Create Quiz")
            .setView(dialogView)
            .setPositiveButton("Create") { _, _ ->
                val difficulty = when (difficultySpinner.selectedItemPosition) {
                    0 -> QuizDifficulty.EASY
                    1 -> QuizDifficulty.MEDIUM
                    2 -> QuizDifficulty.HARD
                    else -> QuizDifficulty.MEDIUM
                }

                val mode = when (modeSpinner.selectedItemPosition) {
                    0 -> QuizMode.CLASSIC
                    1 -> QuizMode.SURVIVAL
                    2 -> QuizMode.TIME_ATTACK
                    else -> QuizMode.CLASSIC
                }

                val questionCount = maxOf(5, questionCountSeekBar.progress)

                createQuiz(difficulty, mode, questionCount)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun createQuiz(difficulty: QuizDifficulty, mode: QuizMode, questionCount: Int) {
        viewLifecycleOwner.lifecycleScope.launch {
            val watchlistWithMovies = repo.currentWatchlist().first()

            if (watchlistWithMovies == null || watchlistWithMovies.movies.isEmpty()) {
                Toast.makeText(requireContext(), "No movies in current watchlist", Toast.LENGTH_SHORT).show()
                return@launch
            }

            if (watchlistWithMovies.movies.size < 3) {
                Toast.makeText(requireContext(), "Need at least 3 movies to create a quiz", Toast.LENGTH_SHORT).show()
                return@launch
            }

            val difficultyName = when(difficulty) {
                QuizDifficulty.EASY -> "Easy"
                QuizDifficulty.MEDIUM -> "Medium"
                QuizDifficulty.HARD -> "Hard"
            }

            val modeName = when(mode) {
                QuizMode.CLASSIC -> "Classic"
                QuizMode.SURVIVAL -> "Survival"
                QuizMode.TIME_ATTACK -> "Time Attack"
            }

            val quiz = QuizEngine.generate(
                name = "${watchlistWithMovies.watchlist.name} - $difficultyName $modeName",
                watchlistId = watchlistWithMovies.watchlist.id,
                movies = watchlistWithMovies.movies,
                difficulty = difficulty,
                mode = mode,
                questionCount = questionCount
            )

            if (quiz.questions.isEmpty()) {
                Toast.makeText(requireContext(), "Not enough data to create quiz", Toast.LENGTH_SHORT).show()
                return@launch
            }

            quizzes.add(quiz)
            adapter.submitList(quizzes.toList())
            Toast.makeText(requireContext(), "Quiz created with ${quiz.questions.size} questions!", Toast.LENGTH_SHORT).show()
        }
    }
}