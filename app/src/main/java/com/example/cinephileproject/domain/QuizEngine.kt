package com.example.cinephileproject.domain

import android.os.Parcel
import android.os.Parcelable
import com.example.cinephileproject.data.local.MovieLite
import kotlin.random.Random

enum class QuizDifficulty(val timePerQuestion: Int, val optionCount: Int) {
    EASY(30, 4),
    MEDIUM(20, 3),
    HARD(15, 2)
}

enum class QuizMode {
    CLASSIC,      // Standard quiz
    SURVIVAL,     // End on first wrong answer
    TIME_ATTACK   // Answer as many as possible in 2 minutes
}

data class Quiz(
    val id: Long,
    val name: String,
    val watchlistId: Long,
    val questions: List<Question>,
    val difficulty: QuizDifficulty = QuizDifficulty.MEDIUM,
    val mode: QuizMode = QuizMode.CLASSIC
) : Parcelable {
    constructor(parcel: Parcel) : this(
        parcel.readLong(),
        parcel.readString() ?: "",
        parcel.readLong(),
        parcel.createTypedArrayList(Question.CREATOR) ?: emptyList(),
        QuizDifficulty.valueOf(parcel.readString() ?: "MEDIUM"),
        QuizMode.valueOf(parcel.readString() ?: "CLASSIC")
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeLong(id)
        parcel.writeString(name)
        parcel.writeLong(watchlistId)
        parcel.writeTypedList(questions)
        parcel.writeString(difficulty.name)
        parcel.writeString(mode.name)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR = object : Parcelable.Creator<Quiz> {
            override fun createFromParcel(parcel: Parcel) = Quiz(parcel)
            override fun newArray(size: Int): Array<Quiz?> = arrayOfNulls(size)
        }
    }
}

data class Question(
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val movieTitle: String = "",
    val posterPath: String? = null
) : Parcelable {
    constructor(parcel: Parcel) : this(
        parcel.readString() ?: "",
        parcel.createStringArrayList() ?: emptyList(),
        parcel.readInt(),
        parcel.readString() ?: "",
        parcel.readString()
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(prompt)
        parcel.writeStringList(options)
        parcel.writeInt(correctIndex)
        parcel.writeString(movieTitle)
        parcel.writeString(posterPath)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR = object : Parcelable.Creator<Question> {
            override fun createFromParcel(parcel: Parcel) = Question(parcel)
            override fun newArray(size: Int): Array<Question?> = arrayOfNulls(size)
        }
    }
}

object QuizEngine {

    fun generate(
        name: String,
        watchlistId: Long,
        movies: List<MovieLite>,
        difficulty: QuizDifficulty = QuizDifficulty.MEDIUM,
        mode: QuizMode = QuizMode.CLASSIC,
        questionCount: Int = 10
    ): Quiz {
        if (movies.isEmpty()) {
            return Quiz(Random.nextLong(), name, watchlistId, emptyList(), difficulty, mode)
        }

        val questions = mutableListOf<Question>()
        val pool = movies.shuffled()
        val optionCount = difficulty.optionCount

        for (movie in pool) {
            // Question Type 1: Release Date
            if (movie.releaseDate != null && questions.size < questionCount) {
                questions.add(createReleaseDateQuestion(movie, movies, optionCount))
            }

            // Question Type 2: Director
            if (!movie.director.isNullOrBlank() && questions.size < questionCount) {
                questions.add(createDirectorQuestion(movie, movies, optionCount))
            }

            // Question Type 3: Cast Member
            val cast = movie.castCsv?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
            if (cast.isNotEmpty() && questions.size < questionCount) {
                questions.add(createActorQuestion(movie, cast, movies, optionCount))
            }

            // Question Type 4: Movie Identification (poster-based)
            if (movie.posterPath != null && questions.size < questionCount) {
                questions.add(createMovieIdentificationQuestion(movie, movies, optionCount))
            }

            if (questions.size >= questionCount) break
        }

        return Quiz(
            id = Random.nextLong(),
            name = name,
            watchlistId = watchlistId,
            questions = questions.shuffled().take(questionCount),
            difficulty = difficulty,
            mode = mode
        )
    }

    private fun createReleaseDateQuestion(
        movie: MovieLite,
        allMovies: List<MovieLite>,
        optionCount: Int
    ): Question {
        val correctAnswer = movie.releaseDate ?: "Unknown"
        val wrongAnswers = allMovies
            .mapNotNull { it.releaseDate }
            .distinct()
            .filter { it != correctAnswer }
            .shuffled()
            .take(optionCount - 1)

        val options = (wrongAnswers + correctAnswer).shuffled()
        val correctIndex = options.indexOf(correctAnswer)

        return Question(
            prompt = "When was \"${movie.title}\" released?",
            options = options,
            correctIndex = correctIndex,
            movieTitle = movie.title,
            posterPath = movie.posterPath
        )
    }

    private fun createDirectorQuestion(
        movie: MovieLite,
        allMovies: List<MovieLite>,
        optionCount: Int
    ): Question {
        val correctAnswer = movie.director!!
        val wrongAnswers = allMovies
            .mapNotNull { it.director }
            .distinct()
            .filter { it != correctAnswer }
            .shuffled()
            .take(optionCount - 1)

        val options = (wrongAnswers + correctAnswer).shuffled()
        val correctIndex = options.indexOf(correctAnswer)

        return Question(
            prompt = "Who directed \"${movie.title}\"?",
            options = options,
            correctIndex = correctIndex,
            movieTitle = movie.title,
            posterPath = movie.posterPath
        )
    }

    private fun createActorQuestion(
        movie: MovieLite,
        cast: List<String>,
        allMovies: List<MovieLite>,
        optionCount: Int
    ): Question {
        val correctAnswer = cast.random()
        val allActors = allMovies
            .flatMap { (it.castCsv ?: "").split(",").map { name -> name.trim() } }
            .distinct()
            .filter { it.isNotEmpty() && it != correctAnswer }

        val wrongAnswers = allActors.shuffled().take(optionCount - 1)
        val options = (wrongAnswers + correctAnswer).shuffled()
        val correctIndex = options.indexOf(correctAnswer)

        return Question(
            prompt = "Which actor appears in \"${movie.title}\"?",
            options = options,
            correctIndex = correctIndex,
            movieTitle = movie.title,
            posterPath = movie.posterPath
        )
    }

    private fun createMovieIdentificationQuestion(
        movie: MovieLite,
        allMovies: List<MovieLite>,
        optionCount: Int
    ): Question {
        val correctAnswer = movie.title
        val wrongAnswers = allMovies
            .map { it.title }
            .distinct()
            .filter { it != correctAnswer }
            .shuffled()
            .take(optionCount - 1)

        val options = (wrongAnswers + correctAnswer).shuffled()
        val correctIndex = options.indexOf(correctAnswer)

        return Question(
            prompt = "What movie is this?",
            options = options,
            correctIndex = correctIndex,
            movieTitle = movie.title,
            posterPath = movie.posterPath
        )
    }

    // Scoring system
    fun calculateScore(
        correctAnswers: Int,
        totalQuestions: Int,
        timeTakenPerQuestion: List<Long>, // in milliseconds
        timeLimit: Int, // seconds per question
        streaks: Int = 0
    ): Int {
        val basePoints = correctAnswers * 100

        var timeBonus = 0
        timeTakenPerQuestion.forEachIndexed { index, timeTaken ->
            val timeLeftMs = (timeLimit * 1000) - timeTaken
            if (timeLeftMs > 0) {
                // Award up to 50 bonus points based on speed
                val speedRatio = timeLeftMs.toDouble() / (timeLimit * 1000)
                timeBonus += (50 * speedRatio).toInt()
            }
        }

        val streakBonus = streaks * 10

        return basePoints + timeBonus + streakBonus
    }
}