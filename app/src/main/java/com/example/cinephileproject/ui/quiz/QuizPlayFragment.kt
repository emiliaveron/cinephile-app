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

class QuizPlayFragment: Fragment(){
    private var quiz: Quiz? = null
    private var index = 0
    private var score = 0

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? =
        inflater.inflate(R.layout.fragment_quiz_play, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        // TODO: load quiz via arguments/VM
        view.findViewById<Button>(R.id.btnSubmit).setOnClickListener {
            val q = currentQuestion() ?: return@setOnClickListener
            val rg = view.findViewById<RadioGroup>(R.id.options)
            val selected = rg.checkedRadioButtonId
            if (selected != -1) {
                val idx = rg.indexOfChild(view.findViewById(selected))
                if (idx == q.correctIndex) score++
                index++
                render()
            }
        }
        render()
    }

    private fun currentQuestion(): Question? = quiz?.questions?.getOrNull(index)

    private fun render(){
        val v = view ?: return
        val q = currentQuestion()
        v.findViewById<TextView>(R.id.scoreText).text = "Score: $score/${quiz?.questions?.size ?: 0}"
        if (q == null) {
            v.findViewById<TextView>(R.id.questionText).text = "Finished!"
            v.findViewById<RadioGroup>(R.id.options).removeAllViews()
            return
        }
        v.findViewById<TextView>(R.id.questionText).text = q.prompt
        val rg = v.findViewById<RadioGroup>(R.id.options)
        rg.removeAllViews()
        q.options.forEach { opt ->
            val rb = RadioButton(requireContext()); rb.text = opt; rb.id = View.generateViewId()
            rg.addView(rb)
        }
    }
}