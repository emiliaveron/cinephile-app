package com.example.cinephileproject.domain

import android.os.Parcel
import android.os.Parcelable
import com.example.cinephileproject.data.local.MovieLite
import kotlin.random.Random


data class Quiz(
    val id: Long,
    val name: String,
    val watchlistId: Long,
    val questions: List<Question>
) : Parcelable {
    constructor(parcel: Parcel) : this(
        parcel.readLong(),
        parcel.readString() ?: "",
        parcel.readLong(),
        parcel.createTypedArrayList(Question.CREATOR) ?: emptyList()
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeLong(id)
        parcel.writeString(name)
        parcel.writeLong(watchlistId)
        parcel.writeTypedList(questions)
    }

    override fun describeContents(): Int {
        return 0
    }

    companion object {
        @JvmField
        val CREATOR = object : Parcelable.Creator<Quiz> {
            override fun createFromParcel(parcel: Parcel): Quiz {
                return Quiz(parcel)
            }

            override fun newArray(size: Int): Array<Quiz?> {
                return arrayOfNulls(size)
            }
        }
    }
}

data class Question(
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int
) : Parcelable {
    constructor(parcel: Parcel) : this(
        parcel.readString() ?: "",
        parcel.createStringArrayList() ?: emptyList(),
        parcel.readInt()
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(prompt)
        parcel.writeStringList(options)
        parcel.writeInt(correctIndex)
    }

    override fun describeContents(): Int {
        return 0
    }

    companion object {
        @JvmField
        val CREATOR = object : Parcelable.Creator<Question> {
            override fun createFromParcel(parcel: Parcel): Question {
                return Question(parcel)
            }

            override fun newArray(size: Int): Array<Question?> {
                return arrayOfNulls(size)
            }
        }
    }
}

object QuizEngine {
    fun generate(name: String, watchlistId: Long, movies: List<MovieLite>, optionCount: Int = 4): Quiz {
        val qs = mutableListOf<Question>()
        val pool = movies.shuffled()
        for (m in pool) {
            if (m.releaseDate != null) {
                qs += mcq(
                    prompt = "What is the release date of \"${m.title}\"?",
                    correct = m.releaseDate ?: "Unknown",
                    wrongPool = movies.mapNotNull { it.releaseDate }.distinct().filter { it != m.releaseDate },
                    optionCount = optionCount
                )
            }
            if (!m.director.isNullOrBlank()) {
                qs += mcq(
                    prompt = "Who directed \"${m.title}\"?",
                    correct = m.director!!,
                    wrongPool = movies.mapNotNull { it.director }.distinct().filter { it != m.director },
                    optionCount = optionCount
                )
            }
            val cast = (m.castCsv ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val anyActor = cast.firstOrNull()
            if (anyActor != null) {
                qs += mcq(
                    prompt = "Which actor appears in \"${m.title}\"?",
                    correct = anyActor,
                    wrongPool = movies.flatMap { (it.castCsv ?: "").split(",") }.map { it.trim() }.distinct().filter { it != anyActor },
                    optionCount = optionCount
                )
            }
        }
        return Quiz(
            id = Random.nextLong(),
            name = name,
            watchlistId = watchlistId,
            questions = qs.shuffled()
        )
    }

    private fun mcq(prompt: String, correct: String, wrongPool: List<String>, optionCount: Int): Question {
        val wrongs = wrongPool.shuffled().take(optionCount - 1)
        val options = (wrongs + correct).shuffled()
        val correctIdx = options.indexOf(correct)
        return Question(prompt, options, correctIdx)
    }
}
