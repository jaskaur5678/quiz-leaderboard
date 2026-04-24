# Quiz Leaderboard System

A Java-based solution that consumes quiz API data, removes duplicate events, aggregates scores, and generates a leaderboard.

---

## Approach

* Polled API 10 times (poll=0 to 9)
* Used `(roundId + participant)` as a unique key
* Stored keys in a `HashSet` to remove duplicates
* Aggregated scores using a `HashMap`
* Sorted leaderboard by total score (descending)
* Submitted final result via POST API

---

## How to Run

```bash
javac QuizLeaderboard.java
java QuizLeaderboard
```

---

## Key Insight

Duplicate API responses were handled using a composite key to ensure each event is processed only once.

---

## Tech Used

* Java 11
* HttpClient API
