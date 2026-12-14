package com.quizarena.quizbattle.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizarena.quizbattle.model.AnswerRequest;
import com.quizarena.quizbattle.model.Question;
import com.quizarena.quizbattle.service.GameEngineService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST API controller exposing question bank ingestion, room management,
 * live trivia gameplay, and leaderboard endpoints.
 */
@RestController
@RequestMapping("/api")
public class QuizController {

    private final GameEngineService gameEngineService;
    private final ObjectMapper objectMapper;

    public QuizController(GameEngineService gameEngineService, ObjectMapper objectMapper) {
        this.gameEngineService = gameEngineService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/questions/bulk")
    public ResponseEntity<Map<String, Object>> importBulkQuestions(@RequestBody(required = false) String body) {
        if (body != null) {
            String trimmed = body.trim();
            if (trimmed.startsWith("[")) {
                try {
                    List<Question> questions = objectMapper.readValue(trimmed, new TypeReference<>() {});
                    return ResponseEntity.ok(gameEngineService.importStructuredQuestions(questions, "General"));
                } catch (Exception ignored) {
                    // Fall through to text parsing.
                }
            } else if (trimmed.startsWith("{")) {
                try {
                    JsonNode node = objectMapper.readTree(trimmed);
                    String defaultCategory = node.has("defaultCategory")
                            ? node.get("defaultCategory").asText("General")
                            : "General";
                    if (node.has("questions") && node.get("questions").isArray()) {
                        List<Question> questions = objectMapper.convertValue(
                                node.get("questions"), new TypeReference<>() {});
                        return ResponseEntity.ok(
                                gameEngineService.importStructuredQuestions(questions, defaultCategory));
                    }
                    String rawText = extractRawTextFromJson(node);
                    if (rawText != null) {
                        return ResponseEntity.ok(
                                gameEngineService.importBulkQuestions(rawText, defaultCategory));
                    }
                } catch (Exception ignored) {
                    // Fall back to raw text when body is not valid JSON.
                }
            }
        }
        return ResponseEntity.ok(gameEngineService.importBulkQuestions(body, "General"));
    }

    @GetMapping("/questions/stats")
    public ResponseEntity<Map<String, Object>> getQuestionStats() {
        return ResponseEntity.ok(gameEngineService.getQuestionStats());
    }

    @PostMapping("/rooms/create")
    public ResponseEntity<Map<String, Object>> createRoom(
            @RequestParam(name = "category", required = false, defaultValue = "ALL") String category) {
        return ResponseEntity.ok(gameEngineService.createRoom(category));
    }

    @PostMapping("/rooms/{code}/join")
    public ResponseEntity<Map<String, Object>> joinRoom(
            @PathVariable("code") String code,
            @RequestParam(name = "nickname") String nickname) {
        return ResponseEntity.ok(gameEngineService.joinRoom(code, nickname));
    }

    @GetMapping("/rooms/{code}/next")
    public ResponseEntity<Map<String, Object>> getNextQuestion(@PathVariable("code") String code) {
        return ResponseEntity.ok(gameEngineService.getNextQuestion(code));
    }

    @PostMapping("/rooms/{code}/answer")
    public ResponseEntity<Map<String, Object>> submitAnswer(
            @PathVariable("code") String code,
            @RequestBody AnswerRequest request) {
        return ResponseEntity.ok(gameEngineService.submitAnswer(
                code,
                request.getParticipantId(),
                request.getSelectedOption(),
                request.getResponseTimeMs(),
                request.getQuestionId()
        ));
    }

    @GetMapping("/rooms/{code}/leaderboard")
    public ResponseEntity<Map<String, Object>> getLeaderboard(@PathVariable("code") String code) {
        return ResponseEntity.ok(gameEngineService.getLeaderboard(code));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleStatusException(ResponseStatusException ex) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("status", ex.getStatusCode().value());
        error.put("message", ex.getReason() != null ? ex.getReason() : "Request error");
        return ResponseEntity.status(ex.getStatusCode()).body(error);
    }

    private String extractRawTextFromJson(JsonNode node) {
        if (node.has("rawText")) {
            return node.get("rawText").asText("");
        }
        if (node.has("questions") && node.get("questions").isTextual()) {
            return node.get("questions").asText("");
        }
        if (node.has("text")) {
            return node.get("text").asText("");
        }
        return null;
    }
}
