package com.quizarena.quizbattle.controller;

import com.quizarena.quizbattle.config.GameSettingsBean;
import com.quizarena.quizbattle.service.ScoringStrategy;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Exposes API health/metadata and a self-contained OpenAPI 3.0.3 specification at {@code /v3/api-docs}.
 */
@RestController
public class OpenApiController {

    private final JdbcTemplate jdbcTemplate;
    private final ScoringStrategy scoringStrategy;
    private final GameSettingsBean gameSettingsBean;

    public OpenApiController(JdbcTemplate jdbcTemplate,
                             ScoringStrategy scoringStrategy,
                             GameSettingsBean gameSettingsBean) {
        this.jdbcTemplate = jdbcTemplate;
        this.scoringStrategy = scoringStrategy;
        this.gameSettingsBean = gameSettingsBean;
    }

    @GetMapping("/api/v1/health")
    public ResponseEntity<Map<String, Object>> getHealth() {
        String dbStatus = "UP";
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
        } catch (Exception ex) {
            dbStatus = "DOWN";
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("service", "QuizArena REST API");
        payload.put("version", "v1");
        payload.put("status", "UP".equals(dbStatus) ? "UP" : "DEGRADED");
        payload.put("database", dbStatus);
        payload.put("scoringProfile", scoringStrategy.getStrategyName());
        payload.put("defaultRoomSize", gameSettingsBean.getDefaultRoomSize());
        payload.put("questionTimerSeconds", gameSettingsBean.getQuestionTimerSeconds());
        payload.put("timestamp", LocalDateTime.now());
        payload.put("docsUrl", "/api-docs.html");
        payload.put("openApiUrl", "/v3/api-docs");
        return ResponseEntity.ok(payload);
    }

    @GetMapping(value = "/v3/api-docs", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> getOpenApiSpec() {
        Map<String, Object> spec = new LinkedHashMap<>();
        spec.put("openapi", "3.0.3");
        spec.put("info", Map.of(
                "title", "QuizArena REST API",
                "version", "1.0.0",
                "description", "RESTful Java/Spring Boot API for multiplayer trivia question banks, live quiz rooms, scoring, leaderboards, and match history."
        ));
        spec.put("servers", List.of(Map.of("url", "/", "description", "Current Server")));

        Map<String, Object> paths = new LinkedHashMap<>();
        paths.put("/api/v1/health", Map.of(
                "get", op("System", "Health & configuration status", "Check API health, MySQL connectivity, and active scoring profile.",
                        List.of(), null, "200", "Service health payload")
        ));
        paths.put("/api/v1/questions", Map.of(
                "get", op("Questions", "List questions (paginated)", "Retrieve questions with optional category, keyword search, pagination, and sort direction.",
                        List.of(
                                qParam("category", "string", "Filter by category (e.g. Science)"),
                                qParam("search", "string", "Search keyword inside prompt"),
                                qParam("page", "integer", "Zero-based page index (default 0)"),
                                qParam("size", "integer", "Page size 1..100 (default 10)"),
                                qParam("sortDir", "string", "Sort direction by id: asc or desc")
                        ), null, "200", "Paginated questions"),
                "post", op("Questions", "Create question", "Create and validate a single trivia question.",
                        List.of(), jsonBody("QuestionRequest", Map.of(
                                "prompt", "Which language runs on the JVM?",
                                "optionA", "Python",
                                "optionB", "Java",
                                "optionC", "Ruby",
                                "optionD", "PHP",
                                "correctOption", "B",
                                "category", "Technology"
                        )), "201", "Created question")
        ));
        paths.put("/api/v1/questions/bulk", Map.of(
                "post", op("Questions", "Bulk import questions", "Import questions from JSON array, structured JSON, or pipe/TSV/Q&A text.",
                        List.of(), jsonBody("BulkImport", Map.of(
                                "defaultCategory", "Science",
                                "rawText", "What planet is known as the Red Planet?|Venus|Mars|Jupiter|Saturn|B|Science"
                        )), "201", "Bulk import summary")
        ));
        paths.put("/api/v1/questions/stats", Map.of(
                "get", op("Questions", "Category statistics", "Get total question count and SQL GROUP BY counts per category.",
                        List.of(), null, "200", "Category stats")
        ));
        paths.put("/api/v1/questions/{id}", Map.of(
                "get", op("Questions", "Get question by ID", "Fetch a single question by ID.",
                        List.of(pathParam("id", "integer", "Question ID")), null, "200", "Question details"),
                "put", op("Questions", "Update question", "Replace an existing question's prompt, options, answer, and category.",
                        List.of(pathParam("id", "integer", "Question ID")),
                        jsonBody("QuestionRequest", Map.of(
                                "prompt", "Updated question prompt?",
                                "optionA", "Option 1",
                                "optionB", "Option 2",
                                "optionC", "Option 3",
                                "optionD", "Option 4",
                                "correctOption", "A",
                                "category", "General"
                        )), "200", "Updated question"),
                "delete", op("Questions", "Delete question", "Delete a question if not referenced by match history.",
                        List.of(pathParam("id", "integer", "Question ID")), null, "204", "Question deleted")
        ));
        paths.put("/api/v1/rooms", Map.of(
                "get", op("Rooms", "List quiz rooms", "List rooms newest-first, optionally filtered by status (WAITING, ACTIVE, FINISHED).",
                        List.of(qParam("status", "string", "Optional room status filter")), null, "200", "List of rooms"),
                "post", op("Rooms", "Create quiz room", "Create a quiz room with a 4-char code and optional capacity/timer overrides.",
                        List.of(), jsonBody("CreateRoomRequest", Map.of(
                                "category", "ALL",
                                "maxPlayers", 20,
                                "questionTimerSeconds", 20
                        )), "201", "Room created")
        ));
        paths.put("/api/v1/rooms/{code}", Map.of(
                "get", op("Rooms", "Get room details", "Fetch room metadata and participant count.",
                        List.of(pathParam("code", "string", "4-character room code")), null, "200", "Room details"),
                "delete", op("Rooms", "Delete room", "Delete a room and its associated participants and match history.",
                        List.of(pathParam("code", "string", "4-character room code")), null, "204", "Room deleted")
        ));
        paths.put("/api/v1/rooms/{code}/close", Map.of(
                "post", op("Rooms", "Close room", "Mark a room as FINISHED and clear its active question queue.",
                        List.of(pathParam("code", "string", "4-character room code")), null, "200", "Room closed")
        ));
        paths.put("/api/v1/rooms/{code}/participants", Map.of(
                "get", op("Gameplay", "List room participants", "List all players currently in the room.",
                        List.of(pathParam("code", "string", "4-character room code")), null, "200", "Participants list"),
                "post", op("Gameplay", "Join room", "Register a participant in the room.",
                        List.of(pathParam("code", "string", "4-character room code")),
                        jsonBody("JoinRoomRequest", Map.of("nickname", "Alice")), "201", "Participant joined")
        ));
        paths.put("/api/v1/rooms/{code}/questions/next", Map.of(
                "get", op("Gameplay", "Fetch next question", "Pop and return the next question without exposing correctOption.",
                        List.of(pathParam("code", "string", "4-character room code")), null, "200", "Next question or review summary")
        ));
        paths.put("/api/v1/rooms/{code}/answers", Map.of(
                "post", op("Gameplay", "Submit answer", "Evaluate a participant's answer, update score/streak, and record match history.",
                        List.of(pathParam("code", "string", "4-character room code")),
                        jsonBody("AnswerRequest", Map.of(
                                "participantId", 1,
                                "questionId", 1,
                                "selectedOption", "B",
                                "responseTimeMs", 1500
                        )), "200", "Answer feedback")
        ));
        paths.put("/api/v1/rooms/{code}/leaderboard", Map.of(
                "get", op("Gameplay", "Get leaderboard", "Retrieve ranked TreeSet standings, plain-text scorecard, and review summary.",
                        List.of(pathParam("code", "string", "4-character room code")), null, "200", "Leaderboard payload")
        ));
        paths.put("/api/v1/rooms/{code}/history", Map.of(
                "get", op("History", "Get room match history", "Retrieve chronological answer audit logs for a room.",
                        List.of(
                                pathParam("code", "string", "4-character room code"),
                                qParam("participantId", "integer", "Optional participant ID filter")
                        ), null, "200", "Match history list")
        ));

        spec.put("paths", paths);
        return ResponseEntity.ok(spec);
    }

    private Map<String, Object> op(String tag, String summary, String description,
                                   List<Map<String, Object>> parameters,
                                   Map<String, Object> requestBody,
                                   String successCode, String successDesc) {
        Map<String, Object> op = new LinkedHashMap<>();
        op.put("tags", List.of(tag));
        op.put("summary", summary);
        op.put("description", description);
        if (parameters != null && !parameters.isEmpty()) {
            op.put("parameters", parameters);
        }
        if (requestBody != null) {
            op.put("requestBody", requestBody);
        }
        op.put("responses", Map.of(
                successCode, Map.of("description", successDesc),
                "400", Map.of("description", "Validation or bad request error"),
                "404", Map.of("description", "Resource not found")
        ));
        return op;
    }

    private Map<String, Object> pathParam(String name, String type, String desc) {
        return Map.of(
                "name", name,
                "in", "path",
                "required", true,
                "description", desc,
                "schema", Map.of("type", type)
        );
    }

    private Map<String, Object> qParam(String name, String type, String desc) {
        return Map.of(
                "name", name,
                "in", "query",
                "required", false,
                "description", desc,
                "schema", Map.of("type", type)
        );
    }

    private Map<String, Object> jsonBody(String schemaName, Map<String, Object> example) {
        return Map.of(
                "required", false,
                "content", Map.of(
                        "application/json", Map.of(
                                "schema", Map.of("type", "object", "title", schemaName),
                                "example", example
                        )
                )
        );
    }
}
