package com.quizarena.quizbattle.dto;

/**
 * Request body for creating or updating a single trivia question.
 */
public record QuestionRequest(
        String prompt,
        String optionA,
        String optionB,
        String optionC,
        String optionD,
        String correctOption,
        String category
) {
}
