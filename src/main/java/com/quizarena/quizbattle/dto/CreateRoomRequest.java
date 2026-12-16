package com.quizarena.quizbattle.dto;

/**
 * Request body for creating a new quiz room.
 */
public record CreateRoomRequest(
        String category,
        Integer maxPlayers,
        Integer questionTimerSeconds
) {
}
