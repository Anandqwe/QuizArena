package com.quizarena.quizbattle.model;

/**
 * Request payload for submitting an answer to a quiz room.
 */
public class AnswerRequest {

    private Long participantId;
    private String selectedOption;
    private Long responseTimeMs;
    private Long questionId;

    public AnswerRequest() {
    }

    public AnswerRequest(Long participantId, String selectedOption, Long responseTimeMs) {
        this.participantId = participantId;
        this.selectedOption = selectedOption;
        this.responseTimeMs = responseTimeMs;
    }

    public Long getParticipantId() {
        return participantId;
    }

    public void setParticipantId(Long participantId) {
        this.participantId = participantId;
    }

    public String getSelectedOption() {
        return selectedOption;
    }

    public void setSelectedOption(String selectedOption) {
        this.selectedOption = selectedOption;
    }

    public Long getResponseTimeMs() {
        return responseTimeMs;
    }

    public void setResponseTimeMs(Long responseTimeMs) {
        this.responseTimeMs = responseTimeMs;
    }

    public Long getQuestionId() {
        return questionId;
    }

    public void setQuestionId(Long questionId) {
        this.questionId = questionId;
    }
}
