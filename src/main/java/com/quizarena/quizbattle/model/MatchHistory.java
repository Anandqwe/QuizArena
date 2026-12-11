package com.quizarena.quizbattle.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Audit record capturing each answer submission within a quiz room match.
 */
@Entity
@Table(name = "match_history")
public class MatchHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id", nullable = false)
    @JsonIgnore
    private QuizRoom quizRoom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "participant_id", nullable = false)
    @JsonIgnore
    private Participant participant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id", nullable = false)
    @JsonIgnore
    private Question question;

    @Column(name = "selected_option", nullable = false, length = 10)
    private String selectedOption;

    @Column(name = "correct", nullable = false)
    private boolean correct;

    @Column(name = "points_earned", nullable = false)
    private int pointsEarned;

    @Column(name = "streak_at_answer", nullable = false)
    private int streakAtAnswer;

    @Column(name = "response_time_ms", nullable = false)
    private long responseTimeMs;

    @Column(name = "answered_at", nullable = false)
    private LocalDateTime answeredAt = LocalDateTime.now();

    public MatchHistory() {
    }

    public MatchHistory(QuizRoom quizRoom, Participant participant, Question question,
                        String selectedOption, boolean correct, int pointsEarned,
                        int streakAtAnswer, long responseTimeMs) {
        this.quizRoom = quizRoom;
        this.participant = participant;
        this.question = question;
        this.selectedOption = selectedOption;
        this.correct = correct;
        this.pointsEarned = pointsEarned;
        this.streakAtAnswer = streakAtAnswer;
        this.responseTimeMs = responseTimeMs;
        this.answeredAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public QuizRoom getQuizRoom() {
        return quizRoom;
    }

    public void setQuizRoom(QuizRoom quizRoom) {
        this.quizRoom = quizRoom;
    }

    public Participant getParticipant() {
        return participant;
    }

    public void setParticipant(Participant participant) {
        this.participant = participant;
    }

    public Question getQuestion() {
        return question;
    }

    public void setQuestion(Question question) {
        this.question = question;
    }

    public String getSelectedOption() {
        return selectedOption;
    }

    public void setSelectedOption(String selectedOption) {
        this.selectedOption = selectedOption;
    }

    public boolean isCorrect() {
        return correct;
    }

    public void setCorrect(boolean correct) {
        this.correct = correct;
    }

    public int getPointsEarned() {
        return pointsEarned;
    }

    public void setPointsEarned(int pointsEarned) {
        this.pointsEarned = pointsEarned;
    }

    public int getStreakAtAnswer() {
        return streakAtAnswer;
    }

    public void setStreakAtAnswer(int streakAtAnswer) {
        this.streakAtAnswer = streakAtAnswer;
    }

    public long getResponseTimeMs() {
        return responseTimeMs;
    }

    public void setResponseTimeMs(long responseTimeMs) {
        this.responseTimeMs = responseTimeMs;
    }

    public LocalDateTime getAnsweredAt() {
        return answeredAt;
    }

    public void setAnsweredAt(LocalDateTime answeredAt) {
        this.answeredAt = answeredAt;
    }
}
