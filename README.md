# QuizArena — Live Multiplayer Trivia Battle Platform

**QuizArena** is a Kahoot-style live multiplayer quiz and trivia battle web application built with **Java 17+**, **Spring Boot 3.3.4**, **Spring Web**, **Spring Data JPA**, **Spring JDBC (`JdbcTemplate`)**, **MySQL / XAMPP**, and a **Tailwind CSS + Vanilla JavaScript** single-page UI.

---

## Key Features

- **Bulk Question Importer (`QuestionParserService`):**
  - Parses pipe-delimited trivia questions (`Prompt|OptionA|OptionB|OptionC|OptionD|CorrectOption|Category`) using `StringReader`, `Pattern`, and `Matcher`.
  - Safely skips null, blank, or malformed lines, normalizes whitespace/casing, and sanitizes player answer inputs.
  - Formats plain-text match scorecards using `StringBuilder` and `java.util.Formatter`.
- **Profile-Driven Scoring Engine (`ScoringConfig` + `beans.xml`):**
  - `ScoringStrategy` interface with two Spring profiles:
    - `streak` (`StreakScoringStrategy`, active by default): rewards consecutive correct answers with a streak multiplier and speed bonus.
    - `standard` (`StandardScoringStrategy`): awards a flat 1,000 points per correct answer.
  - Loads room defaults (`defaultRoomSize`, `questionTimerSeconds`) via XML configuration (`src/main/resources/beans.xml`) imported with `@ImportResource("classpath:beans.xml")`.
  - Uses constructor injection for `ScoringStrategy` and `@Autowired` setter injection for the scorecard formatter in `GameEngineService`.
- **In-Memory Live Game Engine (`GameEngineService`):**
  - Manages active room question queues in memory via `ConcurrentHashMap<String, Queue<Question>>` (`LinkedList`) for sequential delivery.
  - Maintains ranked room leaderboards with a `TreeSet<Participant>` sorted via Lambda comparator (highest score → fastest total response time → nickname).
  - Uses Java Streams to filter questions by category and `ListIterator` to generate post-game question review summaries.
- **Hybrid Persistence (JPA/Hibernate + Spring JDBC):**
  - JPA entities (`QuizRoom`, `Question`, `Participant`, `MatchHistory`) mapped to MySQL with `JpaRepository` interfaces.
  - High-speed `QuestionJdbcDao` using `JdbcTemplate` with `PreparedStatementCallback` for batch inserts and `RowMapper` for `GROUP BY` category analytics.
- **Interactive 3-Tab Web UI (`src/main/resources/static/index.html`):**
  1. **Host & Question Bank:** Pre-filled with 6 sample questions across multiple categories for one-click import, live category stats, and room creation with a shareable 4-character Room Code.
  2. **Live Player Arena:** Join by room code and nickname, answer A/B/C/D options against a live countdown timer, and receive instant score/streak feedback.
  3. **Live Podium & Scorecard:** Top-3 podium cards, ranked leaderboard table with optional auto-refresh, plain-text scorecard with one-click copy, and question review summary.

---

## Project Structure

```text
QuizArena/
├── pom.xml
├── run-quizarena.ps1
└── src/
    ├── main/
    │   ├── java/com/quizarena/quizbattle/
    │   │   ├── QuizArenaApplication.java
    │   │   ├── config/
    │   │   │   ├── GameSettingsBean.java
    │   │   │   └── ScoringConfig.java
    │   │   ├── controller/
    │   │   │   └── QuizController.java
    │   │   ├── model/
    │   │   │   ├── AnswerRequest.java
    │   │   │   ├── CategoryStat.java
    │   │   │   ├── MatchHistory.java
    │   │   │   ├── Participant.java
    │   │   │   ├── Question.java
    │   │   │   └── QuizRoom.java
    │   │   ├── repository/
    │   │   │   ├── MatchHistoryRepository.java
    │   │   │   ├── ParticipantRepository.java
    │   │   │   ├── QuestionJdbcDao.java
    │   │   │   ├── QuestionRepository.java
    │   │   │   └── QuizRoomRepository.java
    │   │   └── service/
    │   │       ├── GameEngineService.java
    │   │       ├── QuestionParserService.java
    │   │       ├── ScoringStrategy.java
    │   │       ├── StandardScoringStrategy.java
    │   │       └── StreakScoringStrategy.java
    │   └── resources/
    │       ├── application.properties
    │       ├── beans.xml
    │       └── static/
    │           └── index.html
    └── test/
        └── java/com/quizarena/quizbattle/
            └── QuizArenaApplicationTests.java
```

---

## Prerequisites

- **Java 17+** (Temurin / OpenJDK 17 or newer)
- **MySQL 8+** or **XAMPP** (MySQL/MariaDB running on `localhost:3306`)
- **Maven 3.8+** *(optional on Windows if using `run-quizarena.ps1` with a populated `.m2` cache)*

---

## Database Setup & Configuration

`src/main/resources/application.properties` is pre-configured for **XAMPP** defaults (`root` with an empty password) and automatic schema/database creation:

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/quiz_arena_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
spring.datasource.username=root
spring.datasource.password=
spring.jpa.hibernate.ddl-auto=update
spring.profiles.active=streak
```

- **Using XAMPP:** Start **MySQL** in the XAMPP Control Panel (`port 3306`). No manual schema creation is required.
- **Using standalone MySQL:** Update `spring.datasource.username` and `spring.datasource.password` in `src/main/resources/application.properties` to match your local MySQL credentials.
- **Switching Scoring Mode:** Change `spring.profiles.active=streak` to `spring.profiles.active=standard` for flat 1,000-point scoring.

---

## Running the Application

### Option 1: Using Maven
```bash
mvn spring-boot:run
```

### Option 2: Using the Windows PowerShell Launcher
If Maven is not installed on your `PATH`, run:
```powershell
powershell -ExecutionPolicy Bypass -File .\run-quizarena.ps1
```

If port `8080` is already in use on your machine, pass a custom port:
```powershell
powershell -ExecutionPolicy Bypass -File .\run-quizarena.ps1 --server.port=8081
```

Once started, open **`http://localhost:8080/`** (or your chosen port) in a browser.

---

## REST API Reference

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `POST` | `/api/questions/bulk` | Parses pipe-delimited question text and batch-inserts into MySQL via `JdbcTemplate` |
| `GET` | `/api/questions/stats` | Returns total and per-category question counts via SQL `GROUP BY` |
| `POST` | `/api/rooms/create?category=ALL` | Creates a `QuizRoom` with a 4-char room code and loads matching questions into a `Queue` |
| `POST` | `/api/rooms/{code}/join?nickname=...` | Registers a `Participant` in the room |
| `GET` | `/api/rooms/{code}/next` | Pops and returns the next question without exposing `correctOption` |
| `POST` | `/api/rooms/{code}/answer` | Evaluates `{ "participantId", "selectedOption", "responseTimeMs" }` and updates score/streak |
| `GET` | `/api/rooms/{code}/leaderboard` | Returns ranked `TreeSet` standings, formatted plain-text scorecard, and question review |

### Sample Bulk Question Format
```text
What planet is known as the Red Planet?|Venus|Mars|Jupiter|Saturn|B|Science
Which HTTP status code indicates a resource was successfully created?|200 OK|201 Created|204 No Content|400 Bad Request|B|Technology
```

---

## Running Tests

Run the integration and unit test suite (configured with H2 in MySQL compatibility mode):

```bash
mvn test
```
