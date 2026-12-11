package com.quizarena.quizbattle.service;

/**
 * Strategy interface for calculating points awarded for a player's answer.
 */
public interface ScoringStrategy {

    /**
     * Computes points earned for a single answer submission.
     *
     * @param correct          whether the submitted option matched the correct option
     * @param newStreak        player's updated consecutive correct answer streak
     * @param responseTimeMs   time taken by the player to respond in milliseconds
     * @param timeLimitSeconds configured question time limit in seconds
     * @return points earned for this answer
     */
    int calculatePoints(boolean correct, int newStreak, long responseTimeMs, int timeLimitSeconds);

    /**
     * Human-readable name of the active scoring mode.
     */
    String getStrategyName();
}
