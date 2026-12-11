package com.quizarena.quizbattle.service;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * Streak scoring strategy awarding speed bonuses and consecutive-answer multipliers.
 */
@Service
@Profile("streak")
public class StreakScoringStrategy implements ScoringStrategy {

    private static final int BASE_POINTS = 1000;
    private static final int MAX_SPEED_BONUS = 500;
    private static final int MAX_STREAK_BONUS_STEPS = 5;
    private static final double STREAK_STEP_MULTIPLIER = 0.25;

    @Override
    public int calculatePoints(boolean correct, int newStreak, long responseTimeMs, int timeLimitSeconds) {
        if (!correct) {
            return 0;
        }

        long limitMs = Math.max(1L, timeLimitSeconds * 1000L);
        long clampedResponseMs = Math.max(0L, Math.min(responseTimeMs, limitMs));
        double speedRatio = (double) (limitMs - clampedResponseMs) / limitMs;
        double speedBonus = speedRatio * MAX_SPEED_BONUS;

        int streakSteps = Math.min(Math.max(0, newStreak - 1), MAX_STREAK_BONUS_STEPS);
        double streakMultiplier = 1.0 + (streakSteps * STREAK_STEP_MULTIPLIER);

        return (int) Math.round((BASE_POINTS + speedBonus) * streakMultiplier);
    }

    @Override
    public String getStrategyName() {
        return "Streak & Speed Multiplier";
    }
}
