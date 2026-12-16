package com.quizarena.quizbattle.controller;

import com.quizarena.quizbattle.dto.CreateRoomRequest;
import com.quizarena.quizbattle.dto.JoinRoomRequest;
import com.quizarena.quizbattle.dto.ParticipantResponse;
import com.quizarena.quizbattle.dto.RoomResponse;
import com.quizarena.quizbattle.exception.ValidationException;
import com.quizarena.quizbattle.model.AnswerRequest;
import com.quizarena.quizbattle.service.GameEngineService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Versioned REST API controller for quiz room lifecycle, player registration,
 * sequential question delivery, answer evaluation, and leaderboards.
 */
@RestController
@RequestMapping("/api/v1/rooms")
public class RoomApiController {

    private final GameEngineService gameEngineService;

    public RoomApiController(GameEngineService gameEngineService) {
        this.gameEngineService = gameEngineService;
    }

    @GetMapping
    public ResponseEntity<List<RoomResponse>> listRooms(
            @RequestParam(name = "status", required = false) String status) {
        return ResponseEntity.ok(gameEngineService.listRooms(status));
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> createRoom(
            @RequestParam(name = "category", required = false) String categoryParam,
            @RequestParam(name = "maxPlayers", required = false) Integer maxPlayersParam,
            @RequestParam(name = "questionTimerSeconds", required = false) Integer timerParam,
            @RequestBody(required = false) CreateRoomRequest request) {
        String category = request != null && request.category() != null
                ? request.category()
                : (categoryParam != null ? categoryParam : "ALL");
        Integer maxPlayers = request != null && request.maxPlayers() != null
                ? request.maxPlayers()
                : maxPlayersParam;
        Integer timer = request != null && request.questionTimerSeconds() != null
                ? request.questionTimerSeconds()
                : timerParam;

        Map<String, Object> created = gameEngineService.createRoom(category, maxPlayers, timer);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{code}")
                .buildAndExpand(created.get("roomCode"))
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{code}")
    public ResponseEntity<RoomResponse> getRoom(@PathVariable("code") String code) {
        return ResponseEntity.ok(gameEngineService.getRoomDetails(code));
    }

    @PostMapping("/{code}/close")
    public ResponseEntity<RoomResponse> closeRoom(@PathVariable("code") String code) {
        return ResponseEntity.ok(gameEngineService.closeRoom(code));
    }

    @DeleteMapping("/{code}")
    public ResponseEntity<Void> deleteRoom(@PathVariable("code") String code) {
        gameEngineService.deleteRoom(code);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{code}/participants")
    public ResponseEntity<List<ParticipantResponse>> listParticipants(@PathVariable("code") String code) {
        return ResponseEntity.ok(gameEngineService.getRoomParticipants(code));
    }

    @PostMapping("/{code}/participants")
    public ResponseEntity<Map<String, Object>> joinRoom(
            @PathVariable("code") String code,
            @RequestParam(name = "nickname", required = false) String nicknameParam,
            @RequestBody(required = false) JoinRoomRequest request) {
        String nickname = request != null && request.nickname() != null
                ? request.nickname()
                : nicknameParam;
        if (nickname == null || nickname.isBlank()) {
            throw new ValidationException("Participant validation failed.",
                    Map.of("nickname", "nickname is required."));
        }
        Map<String, Object> joined = gameEngineService.joinRoom(code, nickname);
        return ResponseEntity.status(201).body(joined);
    }

    @GetMapping("/{code}/questions/next")
    public ResponseEntity<Map<String, Object>> getNextQuestion(@PathVariable("code") String code) {
        return ResponseEntity.ok(gameEngineService.getNextQuestion(code));
    }

    @PostMapping("/{code}/answers")
    public ResponseEntity<Map<String, Object>> submitAnswer(
            @PathVariable("code") String code,
            @RequestBody(required = false) AnswerRequest request) {
        if (request == null) {
            throw new ValidationException("Answer validation failed.",
                    Map.of("body", "JSON payload is required."));
        }
        Map<String, String> errors = new LinkedHashMap<>();
        if (request.getParticipantId() == null) {
            errors.put("participantId", "participantId is required.");
        }
        if (request.getSelectedOption() == null || request.getSelectedOption().isBlank()) {
            errors.put("selectedOption", "selectedOption is required.");
        }
        if (!errors.isEmpty()) {
            throw new ValidationException("Answer validation failed.", errors);
        }

        return ResponseEntity.ok(gameEngineService.submitAnswer(
                code,
                request.getParticipantId(),
                request.getSelectedOption(),
                request.getResponseTimeMs(),
                request.getQuestionId()
        ));
    }

    @GetMapping("/{code}/leaderboard")
    public ResponseEntity<Map<String, Object>> getLeaderboard(@PathVariable("code") String code) {
        return ResponseEntity.ok(gameEngineService.getLeaderboard(code));
    }
}
