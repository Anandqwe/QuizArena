package com.quizarena.quizbattle.dto;

import com.quizarena.quizbattle.model.Question;

/**
 * Response DTO representing a stored trivia question.
 */
public record QuestionResponse(
        Long id,
        String prompt,
        String optionA,
        String optionB,
        String optionC,
        String optionD,
        String correctOption,
        String category
) {
    public static QuestionResponse from(Question q) {
        return new QuestionResponse(
                q.getId(),
                q.getPrompt(),
                q.getOptionA(),
                q.getOptionB(),
                q.getOptionC(),
                q.getOptionD(),
                q.getCorrectOption(),
                q.getCategory()
        );
    }
}
