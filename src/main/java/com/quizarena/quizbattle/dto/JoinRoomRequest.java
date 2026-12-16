package com.quizarena.quizbattle.dto;

/**
 * Request body for joining a quiz room as a participant.
 */
public record JoinRoomRequest(
        String nickname
) {
}
