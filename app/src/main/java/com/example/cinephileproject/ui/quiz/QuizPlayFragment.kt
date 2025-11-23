package com.example.cinephileproject.ui.quiz

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.example.cinephileproject.R
import com.example.cinephileproject.domain.Question
import com.example.cinephileproject.domain.Quiz

class QuizPlayFragment : Fragment() {
    private var quiz: Quiz? = null
    private var index = 0
    private var score = 0

    // Inflate the fragment's layout
    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.fragment_quiz_play, container, false)

    // Once the view is created, retrieve the quiz and set up UI
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Retrieve the Parcelable quiz object passed from QuizListFragment
        quiz = arguments?.getParcelable("quiz")  // Retrieve the Quiz object from arguments
        render(view)

        // Handle the Submit button click
        view.findViewById<Button>(R.id.btnSubmit).setOnClickListener {
            val currentQuestion = currentQuestion() ?: return@setOnClickListener
            val rg = view.findViewById<RadioGroup>(R.id.options)
            val selectedRadioButtonId = rg.checkedRadioButtonId

            if (selectedRadioButtonId != -1) {
                val selectedRadioButton = view.findViewById<RadioButton>(selectedRadioButtonId)
                val selectedOptionIndex = rg.indexOfChild(selectedRadioButton)

                // Check if the selected answer is correct
                if (selectedOptionIndex == currentQuestion.correctIndex) {
                    score++
                }
                index++  // Move to the next question
                render(view)  // Re-render the UI with the next question
            }
        }
    }

    // Get the current question based on the index
    private fun currentQuestion(): Question? {
        return quiz?.questions?.getOrNull(index)  // Get the current question from the quiz
    }

    // Render the question and options dynamically
    private fun render(view: View) {
        val question = currentQuestion()
        val scoreText = view.findViewById<TextView>(R.id.scoreText)
        val questionText = view.findViewById<TextView>(R.id.questionText)
        val radioGroup = view.findViewById<RadioGroup>(R.id.options)

        scoreText.text = "Score: $score/${quiz?.questions?.size ?: 0}"

        // If no more questions, show the "Finished" message
        if (question == null) {
            questionText.text = "Quiz Finished!"
            radioGroup.removeAllViews()
            return
        }

        questionText.text = question.prompt
        radioGroup.removeAllViews()  // Clear previous options

        // Add the answer options as RadioButtons dynamically
        question.options.forEach { option ->
            val radioButton = RadioButton(requireContext()).apply {
                text = option
                id = View.generateViewId()
            }
            radioGroup.addView(radioButton)
        }
    }
}
