package com.quizarena.quizbattle.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Represents a live multiplayer quiz room identified by a 4-character room code.
 */
@Entity
@Table(name = "quiz_rooms")
public class QuizRoom {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "room_code", nullable = false, unique = true, length = 4)
    private String roomCode;

    @Column(name = "category", nullable = false, length = 100)
    private String category;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "WAITING";

    @Column(name = "max_players", nullable = false)
    private int maxPlayers;

    @Column(name = "question_timer_seconds", nullable = false)
    private int questionTimerSeconds;

    @Column(name = "total_questions", nullable = false)
    private int totalQuestions;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @OneToMany(mappedBy = "quizRoom", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JsonIgnore
    private List<Participant> participants = new ArrayList<>();

    @OneToMany(mappedBy = "quizRoom", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JsonIgnore
    private List<MatchHistory> matchHistories = new ArrayList<>();

    public QuizRoom() {
    }

    public QuizRoom(String roomCode, String category, int maxPlayers, int questionTimerSeconds, int totalQuestions) {
        this.roomCode = roomCode;
        this.category = category;
        this.maxPlayers = maxPlayers;
        this.questionTimerSeconds = questionTimerSeconds;
        this.totalQuestions = totalQuestions;
        this.status = "WAITING";
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getRoomCode() {
        return roomCode;
    }

    public void setRoomCode(String roomCode) {
        this.roomCode = roomCode;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getMaxPlayers() {
        return maxPlayers;
    }

    public void setMaxPlayers(int maxPlayers) {
        this.maxPlayers = maxPlayers;
    }

    public int getQuestionTimerSeconds() {
        return questionTimerSeconds;
    }

    public void setQuestionTimerSeconds(int questionTimerSeconds) {
        this.questionTimerSeconds = questionTimerSeconds;
    }

    public int getTotalQuestions() {
        return totalQuestions;
    }

    public void setTotalQuestions(int totalQuestions) {
        this.totalQuestions = totalQuestions;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<Participant> getParticipants() {
        return participants;
    }

    public void setParticipants(List<Participant> participants) {
        this.participants = participants;
    }

    public List<MatchHistory> getMatchHistories() {
        return matchHistories;
    }

    public void setMatchHistories(List<MatchHistory> matchHistories) {
        this.matchHistories = matchHistories;
    }
}
