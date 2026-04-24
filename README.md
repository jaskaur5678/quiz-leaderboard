# Quiz Leaderboard System — Internship Assignment

A pure-Java solution (no external libraries) that polls a quiz validator API 10 times, correctly deduplicates duplicate event data, aggregates per-participant scores, and submits a final ranked leaderboard.

---

## Problem Summary

The validator API simulates a quiz show where:
- Multiple participants earn scores across rounds.
- The **same event data may appear in multiple polls** (duplicates).
- You must compute the **true total score** by ignoring duplicates.

---

## Solution Architecture

```
Poll 0..9 → Collect raw events
              ↓
         Deduplicate using composite key: roundId + participant
              ↓
         Aggregate scores per participant
              ↓
         Sort leaderboard DESC by totalScore
              ↓
         POST /quiz/submit  (exactly once)
```

---

## Key Design Decisions

### 1. Deduplication Strategy
Each event is uniquely identified by the pair `(roundId, participant)`.  
A `HashSet<String>` tracks all seen keys using the pattern `"roundId|participant"`.  
If the key already exists → **skip** the event. If not → **add** and accumulate the score.

```
Poll 1 → R1|Alice (NEW)  → Alice += 10  ✓
Poll 3 → R1|Alice (SEEN) → skipped      ✓  ← Correct!
```

### 2. No External Libraries
Uses only `java.net.http.HttpClient` (Java 11+) and standard collections.  
Manual JSON parsing avoids any Maven/Gradle dependency — compile and run anywhere.

### 3. 5-Second Mandatory Delay
`Thread.sleep(5000)` is called between each poll (but not after the 10th).

### 4. Submit Only Once
The POST to `/quiz/submit` is called exactly once, after all 10 polls complete.

---

## How to Run

### Requirements
- Java 11 or higher (uses `java.net.http.HttpClient`)

### Step 1 — Update your registration number
Open `src/QuizLeaderboard.java` and change:
```java
private static final String REG_NO = "2024CS101";  // ← your reg number here
```

### Step 2 — Compile
```bash
cd src
javac QuizLeaderboard.java
```

### Step 3 — Run
```bash
java QuizLeaderboard
```

The program will:
1. Poll `/quiz/messages?regNo=...&poll=0` through `poll=9`
2. Wait 5 seconds between each poll
3. Print each event as `[ADD]` (new) or `[SKIP]` (duplicate)
4. Print the final leaderboard
5. POST to `/quiz/submit` and print the result

---

## Sample Output

```
=== Quiz Leaderboard System ===
Registration Number: 2024CS101
Starting 10 polls with 5-second delay between each...

[Poll 1/10] Fetching data...
  Response: {"regNo":"2024CS101","setId":"SET_1","pollIndex":0,"events":[...]}
  [ADD]   roundId=R1     participant=Alice           score=10
  [ADD]   roundId=R1     participant=Bob             score=20
  Waiting 5 seconds before next poll...

[Poll 2/10] Fetching data...
  [SKIP]  Duplicate event: roundId=R1, participant=Alice
  [ADD]   roundId=R2     participant=Alice           score=30
  ...

=== Final Leaderboard (sorted by totalScore DESC) ===
  #1  Alice                 90 pts
  #2  Bob                   70 pts

  Combined Total Score: 160

=== Submitting Leaderboard ===
  HTTP Status : 200
  Response    : {"isCorrect":true,"isIdempotent":true,"submittedTotal":160,...}
```

---

## File Structure

```
quiz-leaderboard/
├── src/
│   └── QuizLeaderboard.java   ← entire solution (single file, no dependencies)
└── README.md
```

---

## API Reference

| Method | Endpoint | Description |
|--------|----------|-------------|
| GET    | `/quiz/messages?regNo=&poll=` | Fetch events for a given poll index (0–9) |
| POST   | `/quiz/submit` | Submit final leaderboard (call exactly once) |

**Base URL:** `https://devapigw.vidalhealthtpa.com/srm-quiz-task`

---

## Checklist

- [x] 10 polls executed (poll=0 to poll=9)
- [x] 5-second mandatory delay between polls
- [x] Duplicate events ignored using `(roundId + participant)` composite key
- [x] Scores correctly aggregated per participant
- [x] Leaderboard sorted by `totalScore` descending
- [x] Combined total score computed
- [x] Submitted exactly once via POST

---

## Author

Registration: `2024CS101`  
Assignment: Bajaj Finserv Health | JAVA Qualifier | SRM | Apr 2024
