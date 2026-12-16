package com.quizarena.quizbattle.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizarena.quizbattle.dto.PageResponse;
import com.quizarena.quizbattle.dto.QuestionRequest;
import com.quizarena.quizbattle.dto.QuestionResponse;
import com.quizarena.quizbattle.model.Question;
import com.quizarena.quizbattle.service.GameEngineService;
import com.quizarena.quizbattle.service.QuestionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * Versioned REST API controller for full CRUD, search, pagination,
 * bulk import, and category analytics on the trivia question bank.
 */
@RestController
@RequestMapping("/api/v1/questions")
public class QuestionApiController {

    private final QuestionService questionService;
    private final GameEngineService gameEngineService;
    private final ObjectMapper objectMapper;

    public QuestionApiController(QuestionService questionService,
                                 GameEngineService gameEngineService,
                                 ObjectMapper objectMapper) {
        this.questionService = questionService;
        this.gameEngineService = gameEngineService;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    public ResponseEntity<PageResponse<QuestionResponse>> listQuestions(
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            @RequestParam(name = "sortDir", defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(questionService.getQuestions(category, search, page, size, sortDir));
    }

    @GetMapping("/{id}")
    public ResponseEntity<QuestionResponse> getQuestion(@PathVariable("id") Long id) {
        return ResponseEntity.ok(questionService.getQuestionById(id));
    }

    @PostMapping
    public ResponseEntity<QuestionResponse> createQuestion(@RequestBody(required = false) QuestionRequest request) {
        QuestionResponse created = questionService.createQuestion(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping("/bulk")
    public ResponseEntity<Map<String, Object>> importBulkQuestions(@RequestBody(required = false) String body) {
        Map<String, Object> result = parseAndImportBulk(body, gameEngineService, objectMapper);
        return ResponseEntity.status(201).body(result);
    }

    @PutMapping("/{id}")
    public ResponseEntity<QuestionResponse> updateQuestion(
            @PathVariable("id") Long id,
            @RequestBody(required = false) QuestionRequest request) {
        return ResponseEntity.ok(questionService.updateQuestion(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteQuestion(@PathVariable("id") Long id) {
        questionService.deleteQuestion(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getQuestionStats() {
        return ResponseEntity.ok(gameEngineService.getQuestionStats());
    }

    static Map<String, Object> parseAndImportBulk(
            String body, GameEngineService gameEngineService, ObjectMapper objectMapper) {
        if (body != null) {
            String trimmed = body.trim();
            if (trimmed.startsWith("[")) {
                try {
                    List<Question> questions = objectMapper.readValue(trimmed, new TypeReference<>() {});
                    return gameEngineService.importStructuredQuestions(questions, "General");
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
                        return gameEngineService.importStructuredQuestions(questions, defaultCategory);
                    }
                    String rawText = extractRawTextFromJson(node);
                    if (rawText != null) {
                        return gameEngineService.importBulkQuestions(rawText, defaultCategory);
                    }
                } catch (Exception ignored) {
                    // Fall back to raw text when body is not valid JSON.
                }
            }
        }
        return gameEngineService.importBulkQuestions(body, "General");
    }

    private static String extractRawTextFromJson(JsonNode node) {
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
