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
import com.example.cinephileproject.data.local.QuizEntity
import com.example.cinephileproject.di.NetworkModule
import com.example.cinephileproject.domain.Quiz
import com.example.cinephileproject.domain.QuizDifficulty
import com.example.cinephileproject.domain.QuizEngine
import com.example.cinephileproject.domain.QuizMode
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class QuizListFragment : Fragment() {

    private lateinit var adapter: EnhancedQuizAdapter
    private lateinit var repo: Repository
    private lateinit var progressBar: ProgressBar
    private lateinit var emptyText: TextView

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.fragment_quiz_list, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val apiKey = BuildConfig.TMDB_API_KEY
        val api = NetworkModule.tmdbClient(requireContext(), apiKey)
        repo = Repository.build(requireContext(), api)

        val recycler = view.findViewById<RecyclerView>(R.id.recycler)
        progressBar = view.findViewById(R.id.progressBar)
        emptyText = view.findViewById(R.id.emptyText)

        adapter = EnhancedQuizAdapter(
            onPlay = { quiz ->
                val bundle = Bundle().apply {
                    putParcelable("quiz", quiz)
                }
                findNavController().navigate(R.id.action_quizListFragment_to_quizPlayFragment, bundle)
            },
            onDelete = { quiz ->
                deleteQuiz(quiz)
            }
        )
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        view.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnCreateQuiz).setOnClickListener {
            showQuizCreationDialog()
        }

        loadQuizzes()
    }

    private fun loadQuizzes() {
        viewLifecycleOwner.lifecycleScope.launch {
            progressBar.visibility = View.VISIBLE
            emptyText.visibility = View.GONE

            val quizEntities = repo.allQuizzes().first()
            val quizzes = quizEntities.map { entity ->
                deserializeQuiz(entity)
            }

            progressBar.visibility = View.GONE
            if (quizzes.isEmpty()) {
                emptyText.visibility = View.VISIBLE
            } else {
                adapter.submitList(quizzes)
            }
        }
    }

    private fun deleteQuiz(quiz: Quiz) {
        AlertDialog.Builder(requireContext())
            .setTitle("Delete Quiz")
            .setMessage("Are you sure you want to delete \"${quiz.name}\"?")
            .setPositiveButton("Delete") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    val entity = QuizEntity(
                        id = quiz.id,
                        name = quiz.name,
                        watchlistId = quiz.watchlistId,
                        questionsJson = ""
                    )
                    repo.deleteQuiz(entity)
                    Toast.makeText(requireContext(), "Quiz deleted", Toast.LENGTH_SHORT).show()
                    loadQuizzes()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showQuizCreationDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_create_quiz, null)
        val difficultySpinner = dialogView.findViewById<Spinner>(R.id.spinnerDifficulty)
        val modeSpinner = dialogView.findViewById<Spinner>(R.id.spinnerMode)
        val questionCountSeekBar = dialogView.findViewById<SeekBar>(R.id.seekBarQuestionCount)
        val questionCountText = dialogView.findViewById<TextView>(R.id.textQuestionCount)

        difficultySpinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            listOf("Easy", "Medium", "Hard")
        )
        difficultySpinner.setSelection(1)

        modeSpinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            listOf("Classic", "Survival", "Time Attack")
        )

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
            progressBar.visibility = View.VISIBLE

            val watchlistWithMovies = repo.currentWatchlist().first()

            if (watchlistWithMovies == null || watchlistWithMovies.movies.isEmpty()) {
                progressBar.visibility = View.GONE
                Toast.makeText(requireContext(), "No movies in current watchlist", Toast.LENGTH_SHORT).show()
                return@launch
            }

            if (watchlistWithMovies.movies.size < 3) {
                progressBar.visibility = View.GONE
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
                progressBar.visibility = View.GONE
                Toast.makeText(requireContext(), "Not enough data to create quiz", Toast.LENGTH_SHORT).show()
                return@launch
            }

            // Save to database
            val quizEntity = QuizEntity(
                name = quiz.name,
                watchlistId = quiz.watchlistId,
                questionsJson = serializeQuestions(quiz)
            )
            repo.insertQuiz(quizEntity)

            progressBar.visibility = View.GONE
            Toast.makeText(requireContext(), "Quiz created with ${quiz.questions.size} questions!", Toast.LENGTH_SHORT).show()
            loadQuizzes()
        }
    }

    private fun serializeQuestions(quiz: Quiz): String {
        val gson = Gson()
        val data = mapOf(
            "questions" to quiz.questions,
            "difficulty" to quiz.difficulty.name,
            "mode" to quiz.mode.name
        )
        return gson.toJson(data)
    }

    private fun deserializeQuiz(entity: QuizEntity): Quiz {
        val gson = Gson()
        val type = object : TypeToken<Map<String, Any>>() {}.type
        val data = gson.fromJson<Map<String, Any>>(entity.questionsJson, type)

        val questionsJson = gson.toJson(data["questions"])
        val questionsType = object : TypeToken<List<com.example.cinephileproject.domain.Question>>() {}.type
        val questions = gson.fromJson<List<com.example.cinephileproject.domain.Question>>(questionsJson, questionsType)

        val difficulty = QuizDifficulty.valueOf(data["difficulty"] as? String ?: "MEDIUM")
        val mode = QuizMode.valueOf(data["mode"] as? String ?: "CLASSIC")

        return Quiz(
            id = entity.id,
            name = entity.name,
            watchlistId = entity.watchlistId,
            questions = questions,
            difficulty = difficulty,
            mode = mode
        )
    }
}