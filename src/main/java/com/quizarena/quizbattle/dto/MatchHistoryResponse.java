package com.quizarena.quizbattle.dto;

import com.quizarena.quizbattle.model.MatchHistory;

import java.time.LocalDateTime;

/**
 * Response DTO representing an answer submission audit log entry.
 */
public record MatchHistoryResponse(
        Long id,
        String roomCode,
        Long participantId,
        String participantNickname,
        Long questionId,
        String questionPrompt,
        String selectedOption,
        String correctOption,
        boolean correct,
        int pointsEarned,
        int streakAtAnswer,
        long responseTimeMs,
        LocalDateTime answeredAt
) {
    public static MatchHistoryResponse from(MatchHistory history) {
        return new MatchHistoryResponse(
                history.getId(),
                history.getQuizRoom().getRoomCode(),
                history.getParticipant().getId(),
                history.getParticipant().getNickname(),
                history.getQuestion().getId(),
                history.getQuestion().getPrompt(),
                history.getSelectedOption(),
                history.getQuestion().getCorrectOption(),
                history.isCorrect(),
                history.getPointsEarned(),
                history.getStreakAtAnswer(),
                history.getResponseTimeMs(),
                history.getAnsweredAt()
        );
    }
}
