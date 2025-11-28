# Mobile app development UFAZ 25

# Project Cinephile : Movie Exploration, Quiz and Recommendation

## 1. Functional Summary
Cinephile Project is a movie app for Android devices geared towards movie buffs and allows users to browse TMDB's extensive database of films, maintain a personal library of films that they have viewed or want to see, and interact with an assortment of gamified trivia quizzes and recommendations based on what users have rated or marked as favorites.

**Key Features:**

- **Search Feature:** Navigate through a simple search experience to find films by title and filter them out by Genre, Year, Director, and Actor. The results are shown in a mobile-friendly, scrolling grid format. From the search, the user can:
  - Add the movie to their watchlist
  - Rate the movie
  - Add the movie to favorites. 

![Search Example](https://git.unistra.fr/yavarova/mobile-app-development-ufaz-25/-/blob/main/WhatsApp_Image_2025-11-28_at_9.43.07_PM_(1).jpeg)


![Search Example 2](https://git.unistra.fr/yavarova/mobile-app-development-ufaz-25/-/blob/main/WhatsApp_Image_2025-11-28_at_9.43.08_PM_(1).jpeg)


![Search Example 3](https://git.unistra.fr/yavarova/mobile-app-development-ufaz-25/-/blob/main/WhatsApp_Image_2025-11-28_at_9.43.07_PM.jpeg)


- **Watchlist Management:** Users can add movies to one watch list, see the movies added to said watch list, and make quizzes according to it.

![Watchlist Example](https://git.unistra.fr/yavarova/mobile-app-development-ufaz-25/-/blob/main/WhatsApp_Image_2025-11-28_at_9.43.06_PM_(1).jpeg)




- **Favorites and Movie Rating:** Users can add movies to their Favorite page in the app, and rate all movies from 0 to 5 stars in steps of 0.5.

![Favorites Example](https://git.unistra.fr/yavarova/mobile-app-development-ufaz-25/-/blob/main/WhatsApp_Image_2025-11-28_at_9.43.08_PM.jpeg)



- **Gamification of Quizzes:** Quizzes are generated on-device based on the content of the user's watch list. The questions mostly consist of guessing the actors starred in the movie, the movie title by its poster, the date on which the movie was released, and the director of the movie.
  The Quiz has the Classic, Survival and Time Attack modes with Easy, Medium and Hard levels of difficulty. 
  
- **Smart Recommendations:** The app's recommendation engine uses its own algorithm locally consisting of TF-IDF and Cosine Similarity to calculate how relevant a movie is to a user's history. User's history is defined by the movies marked as favorite, and movies with rating higher than 3.5.

---

## 2. Technical Architecture & Implementation Choices

### Architecture Diagram
![Architecture Diagram](https://git.unistra.fr/yavarova/mobile-app-development-ufaz-25/-/blob/main/WhatsApp_Image_2025-11-28_at_9.25.04_PM.jpeg)



This is the rough diagram of our project. There are multiple fragments per each functionality, as well as models.

### Architectural Pattern: MVVM
To ensure that development is robustly testable, we applied the principles of MVVM Architecture. The model repository (Repository.kt) serves as the single source of truth, mediating between Remote Data Sources (Retrofit/TMDB) and Local Data Sources (Room Database).

The network layer uses Retrofit and an OkHttp Interceptor (located in the NetworkModule.kt file). This allows us to automatically inject API Keys into the API calls without adding extra code to the interface itself.

- Remote Data Layer – TMDB API via Retrofit
- Local Data Layer – Room database
- Repository Layer – Bridges remote and local sources
- ViewModel Layer – Exposes flows to UI components
- UI Layer – Fragments and Activities

### Key Implementation Choices

### I. Local Data (Room) - Many-to-Many Relationships
The relational schema we created has both MovieEntity and WatchlistEntity connected with a many-to-many cardinality through a CrossRef table (WatchlistMovieCrossRef).
* This is helpful because it allows us to associate a single Movie with multiple Watchlists without duplicating data. Room makes this easier for us with the `@Relation` and `@Junction` annotations.
  
The database stores user watchlists, movies, favorites, ratings, quizzes, and quiz history. It supports many-to-many relationships between movies and watchlists using WatchlistMovieCrossRef.

Entities:

- MovieLite – compact representation of a movie
- Watchlist – user-created watchlist
- WatchlistMovieCrossRef – joins movies to watchlists
- Rating – user rating per movie
- Favorite – user favorite flag
- QuizEntity – quiz metadata and question JSON
- QuizHistory – quiz play records

DAOs:

- WatchlistDao / WatchlistMovieDao – CRUD and relational queries for watchlists
- MovieLiteDao – upsert and fetch movies locally
- RatingDao / FavoriteDao – manage ratings and favorites
- QuizDao / QuizHistoryDao – manage quizzes and their history

Key Features:

- Transactions and flow-based observables for UI updates
- Query abstractions for current watchlist, movies, ratings, and favorites
- CrossRef handling to allow movies to belong to multiple watchlists

### II. Network Layer (TMDB API)

The app interacts with TMDB using Retrofit. The network module automatically injects API keys via an OkHttp interceptor, simplifying API requests. Logging is enabled conditionally for debugging.

Key Classes:

- TmdbApi: Retrofit interface for search, movie details, credits, and discovery endpoints
- NetworkModule: Provides the configured TmdbApi instance

Features:
- Searching movies with query, year, and adult content filters
- Fetching movie details and credits
- Discovering popular movies optionally filtered by genres
- Error handling with Kotlin coroutines

### III. Repository Layer

The Repository is the single source of truth mediating between the network and the local database.

Responsibilities:

- Search and fetch movie details (local + remote)
- Manage watchlists, favorites, and ratings
- Provide quizzes and quiz history
- Expose data as Kotlin Flow for lifecycle-aware UI updates
- Ensure atomic updates with Room.withTransaction
- Transform TMDB responses into MovieLite entities

Remote Candidate Fetching:
The repository fetches popular movies and enriches them with credits and details concurrently using coroutines. Mapping to MovieLite supports later recommendations.

Local Operations:
- Add/remove movies from watchlist
- Set and clear current watchlists
- Toggle favorites and update ratings

### IV. Recommendation Algorithm (TF-IDF + Hybrid Similarity Model)

![Recommendation Diagram](https://git.unistra.fr/yavarova/mobile-app-development-ufaz-25/-/blob/main/WhatsApp_Image_2025-11-28_at_9.43.05_PM.jpeg)




The RecommendationEngine.kt uses a hybrid content-based model combining TF-IDF vectors, set similarity, and temporal similarity. The algorithm evaluates candidate movies by comparing them individually to each liked movie and assigning a weighted similarity score.

**1. Feature Extraction**

Each movie is converted into a set of features:
- Genres (TF-IDF Vector)
  - Genres are transformed into a TF-IDF weighted vector.
  - Rare genres across the dataset receive higher weights, helping niche user preferences matter more.

- Directors (Set)
  - Directors are treated as a set.
  - Similarity is computed using Jaccard similarity, with an extra boost if two movies share at least one director.

- Actors (Set)
  - Up to the top 10 cast members are extracted.
  - Actor similarity is also computed using Jaccard similarity.

- Release Decade
  - Movies are assigned a release decade.
  - Closer decades receive partial credit (same decade = strongest match).

**2. Similarity Score Calculation**

For each pair of movies (candidate vs. liked), the engine computes:
```
FinalSimilarity =
    0.40 × GenreCosineSimilarity +
    0.30 × (DirectorJaccard + DirectorBoost) +
    0.20 × ActorJaccard +
    0.10 × DecadeSimilarity
```
Components:
- GenreCosineSimilarity: Cosine similarity between TF-IDF genre vectors.
- DirectorJaccard: Jaccard similarity of director sets.
- DirectorBoost: +0.3 bonus if they share at least one director.
- ActorJaccard: Jaccard similarity of actor sets.
- DecadeSimilarity:
  - Same decade → 1.0
  - Within ±10 years → 0.6
  - Within ±20 years → 0.3
  - Otherwise → 0.0

Weighted results are combined into a final score between 0 and 1.

**3. Combining Multiple Liked Movies**

Each candidate movie is compared to all liked movies:

- Scores are adjusted based on the user's rating (higher-rated liked movies influence more).
- The most similar liked movie determines the explanation string.
- Only candidates with a raw similarity ≥ 0.30 are kept.

**4. Diversity Filtering**

After ranking, a diversity step ensures the final list is not dominated by one genre/director/decade.

The final top-N list:
- Prefers movies introducing new genres, decades, or directors
- Fills remaining slots with highest-scoring items.

### V. Quiz Logic and Coroutines

![Quiz Example](https://git.unistra.fr/yavarova/mobile-app-development-ufaz-25/-/blob/main/WhatsApp_Image_2025-11-28_at_9.43.06_PM.jpeg)


![Quiz Example 2](https://git.unistra.fr/yavarova/mobile-app-development-ufaz-25/-/blob/main/WhatsApp_Image_2025-11-28_at_9.43.05_PM_(1).jpeg)



1. **Distractor Generation**: To create challenging Multiple Choice Questions, `QuizEngine` pulls "wrong" options (distractors) from other movies so the user does not see random strings.
   
2. **Timer Logic**: The Quiz Timer was transitioned to Kotlin Coroutines, which allows for lifecycle-aware Scopes to maintain Timer counts through configuration changes without memory leaks.
   
3. **Play modes and levels of difficulty**:
  - Classic mode:
     - Depending on the number of questions in a quiz that the user chooses to have, Classic mode will generate from 5 to 20 questions per one quiz. 
    - The user can choose 3 levels of difficulty: Easy, Medium, and Hard - based on time limits for answering (15-20-30 seconds) and the number of possible answers (2-3-4).
    - The Quiz uses a scoring mechanic that gives points for the ability to answer correctly, bonus points for speed in answering, and bonus points for the streak of consecutive correct answers.
  - In Survival mode, the quiz will end on the first wrong answer.
  - In Time Attack mode, the quiz will last two minutes. The goal is to answer as many questions as you can correctly in the span of those two minutes.

*Note: Only the Classic quiz mode is correctly implemented for now due to lack of time.*

---

## 3. Unsolved Technical Problems

**Different Quiz Modes:** Due to lack of time, we couldn't implement the Survival and Time Attack quiz modes correctly. In theory, Survival mode works - as in it stops the game when you give the wrong answer - but Time Attack still needs improvements.

---

## 4. Git Commits

Mostly, Emiliya was committing versions, as Lala had difficulties with connecting her Android Studio to Gitlab Unistra. However, Lala also committed, despite the commit history.

![Commit History](https://git.unistra.fr/yavarova/mobile-app-development-ufaz-25/-/blob/main/WhatsApp_Image_2025-11-28_at_9.45.56_PM.jpeg)


---

## 5. Individual Contributions

### **Yavarova Emiliya**
* **Contributions:** I built the Infrastructure Layer, including the Room Database schema (`Entities.kt`, `Dao.kt`) and the Network Module. I implemented the Search Screen, Watchlist Management, and the Movie Details UI. I was responsible for handling the logic to ensure the database normalized correctly.
* **Proud Feature:** The UI. I like that it looks similar to the Letterboxd app. And, of course, the database logic, both remote and local. It was difficult to build it.
* **Struggle:** I struggled with Asynchronous Data Flows. Managing `Flow` data from Room to the UI using `repeatOnLifecycle` was difficult.
* **Contribution:** 60%

### **Zamanova Lala**

* **Contributions:**  I was responsible for the brain of the Quiz Engine (dynamic questions and scoring) and also for creating the Recommendation Engine using TF-IDF and vector mathematics. I was responsible for working with the complex algorithms behind our personalized features.

* **Proud Feature:** The Weighted Recommendation Algorithm - I created a mathematical model that calculates an answer's similarity to the user's preferences, instead of simply filtering.

* **Struggle:** I faced much difficulty on the **Advice Algorithm**. I found it quite difficult to debug the algorithm's mathematical methods i.e The mathematical function of the TF-IDF and Cosine similarity. Very difficult time correctly aligning the vectors with the database data.

* **Contribution Estimate:** 40%

## 5. Video demonstration
[Video Demo](https://git.unistra.fr/yavarova/mobile-app-development-ufaz-25/-/blob/main/WhatsApp_Video_2025-11-28_at_9.13.46_PM.mp4)


