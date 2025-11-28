package com.example.cinephileproject.ui.quiz

import android.os.Bundle
import android.os.CountDownTimer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import coil.load
import com.example.cinephileproject.BuildConfig
import com.example.cinephileproject.R
import com.example.cinephileproject.data.Repository
import com.example.cinephileproject.data.local.QuizHistory
import com.example.cinephileproject.di.NetworkModule
import com.example.cinephileproject.domain.Question
import com.example.cinephileproject.domain.Quiz
import com.example.cinephileproject.domain.QuizMode
import kotlinx.coroutines.launch

class QuizPlayFragment : Fragment() {
    private var quiz: Quiz? = null
    private var index = 0
    private var score = 0
    private var correctAnswers = 0
    private var currentStreak = 0
    private var longestStreak = 0
    private val timeTakenPerQuestion = mutableListOf<Long>()

    private var timer: CountDownTimer? = null
    private var questionStartTime = 0L
    private var isAnswerSubmitted = false

    private lateinit var questionText: TextView
    private lateinit var timerText: TextView
    private lateinit var scoreText: TextView
    private lateinit var progressText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var optionsGroup: RadioGroup
    private lateinit var btnSubmit: Button
    private lateinit var posterImage: ImageView
    private lateinit var posterCard: CardView
    private lateinit var feedbackText: TextView

    private val vm: QuizPlayViewModel by viewModels {
        val apiKey = BuildConfig.TMDB_API_KEY
        val api = NetworkModule.tmdbClient(requireContext(), apiKey)
        val repo = Repository.build(requireContext(), api)
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                QuizPlayViewModel(repo) as T
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.fragment_quiz_play, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        questionText = view.findViewById(R.id.questionText)
        timerText = view.findViewById(R.id.timerText)
        scoreText = view.findViewById(R.id.scoreText)
        progressText = view.findViewById(R.id.progressText)
        progressBar = view.findViewById(R.id.progressBar)
        optionsGroup = view.findViewById(R.id.options)
        btnSubmit = view.findViewById(R.id.btnSubmit)
        posterImage = view.findViewById(R.id.posterImage)
        posterCard = view.findViewById(R.id.posterCard)
        feedbackText = view.findViewById(R.id.feedbackText)

        quiz = arguments?.getParcelable("quiz")

        quiz?.let {
            progressBar.max = it.questions.size
            render()
        }

        btnSubmit.setOnClickListener {
            if (!isAnswerSubmitted) {
                submitAnswer()
            }
        }
    }

    private fun currentQuestion(): Question? {
        return quiz?.questions?.getOrNull(index)
    }

    private fun render() {
        val question = currentQuestion()
        val currentQuiz = quiz

        if (question == null || currentQuiz == null) {
            showResults()
            return
        }

        isAnswerSubmitted = false
        btnSubmit.isEnabled = true
        btnSubmit.text = "Submit Answer"

        // Update progress
        progressText.text = "Question ${index + 1}/${currentQuiz.questions.size}"
        progressBar.progress = index

        // Update score
        scoreText.text = "Score: $score | Streak: $currentStreak"

        // Show question
        questionText.text = question.prompt

        // Show poster if available
        if (question.posterPath != null) {
            posterCard.visibility = View.VISIBLE
            posterImage.load("https://image.tmdb.org/t/p/w342${question.posterPath}")
        } else {
            posterCard.visibility = View.GONE
        }

        // Clear previous options
        optionsGroup.removeAllViews()
        feedbackText.visibility = View.GONE
        optionsGroup.clearCheck()

        // Add options as RadioButtons
        question.options.forEach { option ->
            val radioButton = RadioButton(requireContext()).apply {
                text = option
                id = View.generateViewId()
                textSize = 16f
                setPadding(16, 16, 16, 16)
            }
            optionsGroup.addView(radioButton)
        }

        // Start timer
        questionStartTime = System.currentTimeMillis()
        startTimer(currentQuiz.difficulty.timePerQuestion)
    }

    private fun startTimer(seconds: Int) {
        timer?.cancel()

        timer = object : CountDownTimer(seconds * 1000L, 100) {
            override fun onTick(millisUntilFinished: Long) {
                val secondsLeft = (millisUntilFinished / 1000).toInt()
                timerText.text = "$secondsLeft s"

                // Change color based on time left
                timerText.setTextColor(when {
                    secondsLeft > seconds * 0.5 -> ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark)
                    secondsLeft > seconds * 0.25 -> ContextCompat.getColor(requireContext(), android.R.color.holo_orange_dark)
                    else -> ContextCompat.getColor(requireContext(), android.R.color.holo_red_dark)
                })
            }

            override fun onFinish() {
                timerText.text = "0 s"
                if (!isAnswerSubmitted) {
                    handleTimeout()
                }
            }
        }.start()
    }

    private fun handleTimeout() {
        timer?.cancel()
        isAnswerSubmitted = true
        btnSubmit.isEnabled = false

        val currentQuestion = currentQuestion() ?: return

        // Calculate time taken (full time elapsed)
        val timeTaken = System.currentTimeMillis() - questionStartTime
        timeTakenPerQuestion.add(timeTaken)

        // Mark as incorrect
        currentStreak = 0
        feedbackText.text = "⏰ Time's up! Correct answer: ${currentQuestion.options[currentQuestion.correctIndex]}"
        feedbackText.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.holo_red_dark))
        feedbackText.visibility = View.VISIBLE

        // Disable all options
        for (i in 0 until optionsGroup.childCount) {
            optionsGroup.getChildAt(i).isEnabled = false
        }

        // Check survival mode
        if (quiz?.mode == QuizMode.SURVIVAL) {
            feedbackText.text = feedbackText.text.toString() + "\n\nGame Over! (Survival Mode)"
            view?.postDelayed({ showResults() }, 2000)
            return
        }

        // Move to next question after delay
        view?.postDelayed({
            index = index + 1
            render()
        }, 2000)
    }

    private fun submitAnswer() {
        timer?.cancel()
        isAnswerSubmitted = true
        btnSubmit.isEnabled = false

        val currentQuestion = currentQuestion() ?: return
        val selectedRadioButtonId = optionsGroup.checkedRadioButtonId

        if (selectedRadioButtonId == -1) {
            Toast.makeText(requireContext(), "Please select an answer", Toast.LENGTH_SHORT).show()
            isAnswerSubmitted = false
            btnSubmit.isEnabled = true
            startTimer(quiz?.difficulty?.timePerQuestion ?: 20)
            return
        }

        val selectedRadioButton = view?.findViewById<RadioButton>(selectedRadioButtonId)
        val selectedOptionIndex = optionsGroup.indexOfChild(selectedRadioButton)

        // Disable all options
        for (i in 0 until optionsGroup.childCount) {
            optionsGroup.getChildAt(i).isEnabled = false
        }

        // Calculate time taken
        val timeTaken = System.currentTimeMillis() - questionStartTime
        timeTakenPerQuestion.add(timeTaken)

        // Check if answer is correct
        val isCorrect = selectedOptionIndex == currentQuestion.correctIndex

        if (isCorrect) {
            correctAnswers = correctAnswers + 1
            currentStreak = currentStreak + 1
            if (currentStreak > longestStreak) longestStreak = currentStreak

            // Calculate points for this question
            val basePoints = 100
            val timeLimit = quiz?.difficulty?.timePerQuestion ?: 20
            val timeLeftMs = (timeLimit * 1000) - timeTaken
            val timeBonus = if (timeLeftMs > 0) {
                val speedRatio = timeLeftMs.toDouble() / (timeLimit * 1000)
                (50 * speedRatio).toInt()
            } else 0
            val streakBonus = if (currentStreak > 1) 10 else 0

            val questionScore = basePoints + timeBonus + streakBonus
            score = score + questionScore

            feedbackText.text = "✓ Correct! +$questionScore points"
            feedbackText.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark))
        } else {
            currentStreak = 0
            feedbackText.text = "✗ Wrong! Correct answer: ${currentQuestion.options[currentQuestion.correctIndex]}"
            feedbackText.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.holo_red_dark))

            // Check survival mode
            if (quiz?.mode == QuizMode.SURVIVAL) {
                feedbackText.text = feedbackText.text.toString() + "\n\nGame Over! (Survival Mode)"
                view?.postDelayed({ showResults() }, 2000)
                return
            }
        }

        feedbackText.visibility = View.VISIBLE

        // Move to next question after delay
        view?.postDelayed({
            index = index + 1
            render()
        }, 1500)
    }

    private fun showResults() {
        timer?.cancel()

        val currentQuiz = quiz ?: return
        val totalQuestions = currentQuiz.questions.size
        val totalTime = timeTakenPerQuestion.sum()

        // Save to history
        viewLifecycleOwner.lifecycleScope.launch {
            vm.saveQuizHistory(
                QuizHistory(
                    quizId = currentQuiz.id,
                    score = score,
                    totalQuestions = totalQuestions,
                    timeTaken = totalTime
                )
            )
        }

        // Show results screen
        questionText.text = "Quiz Completed!"
        posterCard.visibility = View.GONE
        optionsGroup.visibility = View.GONE
        btnSubmit.visibility = View.GONE
        timerText.visibility = View.GONE

        val percentage = if (totalQuestions > 0) (correctAnswers * 100) / totalQuestions else 0
        val timeInSeconds = totalTime / 1000

        feedbackText.visibility = View.VISIBLE
        feedbackText.text = buildString {
            append("Final Score: $score\n\n")
            append("Correct: $correctAnswers/$totalQuestions ($percentage%)\n")
            append("Longest Streak: $longestStreak\n")
            append("Total Time: ${timeInSeconds}s\n\n")
            append("Tap back to return")
        }
        feedbackText.setTextColor(ContextCompat.getColor(requireContext(), R.color.white))

        // Auto-navigate back after 5 seconds
        view?.postDelayed({
            findNavController().navigateUp()
        }, 5000)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        timer?.cancel()
    }
}

class QuizPlayViewModel(private val repo: Repository) : ViewModel() {
    suspend fun saveQuizHistory(history: QuizHistory) {
        repo.insertQuizHistory(history)
    }
}