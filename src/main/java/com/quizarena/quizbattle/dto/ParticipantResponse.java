package com.quizarena.quizbattle.dto;

import com.quizarena.quizbattle.model.Participant;

import java.time.LocalDateTime;

/**
 * Response DTO representing a player participating in a quiz room.
 */
public record ParticipantResponse(
        Long participantId,
        String nickname,
        String roomCode,
        String category,
        int score,
        int streak,
        int bestStreak,
        int correctAnswers,
        int totalAnswered,
        long totalResponseTimeMs,
        int questionTimerSeconds,
        int totalQuestions,
        LocalDateTime joinedAt
) {
    public static ParticipantResponse from(Participant p) {
        return new ParticipantResponse(
                p.getId(),
                p.getNickname(),
                p.getQuizRoom().getRoomCode(),
                p.getQuizRoom().getCategory(),
                p.getScore(),
                p.getStreak(),
                p.getBestStreak(),
                p.getCorrectAnswers(),
                p.getTotalAnswered(),
                p.getTotalResponseTimeMs(),
                p.getQuizRoom().getQuestionTimerSeconds(),
                p.getQuizRoom().getTotalQuestions(),
                p.getJoinedAt()
        );
    }
}
