package com.quizarena.quizbattle.dto;

import com.quizarena.quizbattle.model.QuizRoom;

import java.time.LocalDateTime;

/**
 * Response DTO representing a quiz room summary.
 */
public record RoomResponse(
        Long roomId,
        String roomCode,
        String category,
        String status,
        int questionCount,
        int maxPlayers,
        int questionTimerSeconds,
        String scoringMode,
        long participantCount,
        LocalDateTime createdAt
) {
    public static RoomResponse from(QuizRoom room, String scoringMode, long participantCount) {
        return new RoomResponse(
                room.getId(),
                room.getRoomCode(),
                room.getCategory(),
                room.getStatus(),
                room.getTotalQuestions(),
                room.getMaxPlayers(),
                room.getQuestionTimerSeconds(),
                scoringMode,
                participantCount,
                room.getCreatedAt()
        );
    }
}
