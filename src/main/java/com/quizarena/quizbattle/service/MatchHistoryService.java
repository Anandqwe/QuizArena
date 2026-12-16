package com.quizarena.quizbattle.service;

import com.quizarena.quizbattle.dto.MatchHistoryResponse;
import com.quizarena.quizbattle.model.MatchHistory;
import com.quizarena.quizbattle.model.QuizRoom;
import com.quizarena.quizbattle.repository.MatchHistoryRepository;
import com.quizarena.quizbattle.repository.QuizRoomRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

/**
 * Read service for retrieving answer audit history for a quiz room.
 */
@Service
public class MatchHistoryService {

    private final QuizRoomRepository quizRoomRepository;
    private final MatchHistoryRepository matchHistoryRepository;

    public MatchHistoryService(QuizRoomRepository quizRoomRepository,
                               MatchHistoryRepository matchHistoryRepository) {
        this.quizRoomRepository = quizRoomRepository;
        this.matchHistoryRepository = matchHistoryRepository;
    }

    /**
     * Returns chronological answer history for a room, optionally filtered by participant ID.
     */
    @Transactional(readOnly = true)
    public List<MatchHistoryResponse> getRoomHistory(String roomCode, Long participantId) {
        if (roomCode == null || roomCode.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Room code is required.");
        }
        String normalizedCode = roomCode.trim().toUpperCase(Locale.ROOT);
        QuizRoom room = quizRoomRepository.findByRoomCodeIgnoreCase(normalizedCode)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Quiz room not found for code: " + normalizedCode));

        List<MatchHistory> entries = participantId != null
                ? matchHistoryRepository.findByQuizRoomIdAndParticipantIdOrderByAnsweredAtAsc(
                        room.getId(), participantId)
                : matchHistoryRepository.findByQuizRoomIdOrderByAnsweredAtAsc(room.getId());

        return entries.stream()
                .map(MatchHistoryResponse::from)
                .toList();
    }
}
