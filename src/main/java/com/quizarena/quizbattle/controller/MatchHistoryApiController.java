package com.quizarena.quizbattle.controller;

import com.quizarena.quizbattle.dto.MatchHistoryResponse;
import com.quizarena.quizbattle.service.MatchHistoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Versioned REST API controller exposing per-room answer audit history.
 */
@RestController
@RequestMapping("/api/v1/rooms/{code}/history")
public class MatchHistoryApiController {

    private final MatchHistoryService matchHistoryService;

    public MatchHistoryApiController(MatchHistoryService matchHistoryService) {
        this.matchHistoryService = matchHistoryService;
    }

    @GetMapping
    public ResponseEntity<List<MatchHistoryResponse>> getRoomHistory(
            @PathVariable("code") String code,
            @RequestParam(name = "participantId", required = false) Long participantId) {
        return ResponseEntity.ok(matchHistoryService.getRoomHistory(code, participantId));
    }
}
