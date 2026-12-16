package com.quizarena.quizbattle.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizarena.quizbattle.model.AnswerRequest;
import com.quizarena.quizbattle.service.GameEngineService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Legacy-compatible REST API controller under {@code /api} used by the built-in web UI.
 * New API consumers should prefer the versioned REST endpoints under {@code /api/v1}.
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
        return ResponseEntity.ok(
                QuestionApiController.parseAndImportBulk(body, gameEngineService, objectMapper));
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
}
