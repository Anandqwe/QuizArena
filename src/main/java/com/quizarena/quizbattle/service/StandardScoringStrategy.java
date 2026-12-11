package com.quizarena.quizbattle.service;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * Standard scoring strategy awarding flat points for every correct answer.
 */
@Service
@Profile("standard")
public class StandardScoringStrategy implements ScoringStrategy {

    private static final int FLAT_POINTS = 1000;

    @Override
    public int calculatePoints(boolean correct, int newStreak, long responseTimeMs, int timeLimitSeconds) {
        return correct ? FLAT_POINTS : 0;
    }

    @Override
    public String getStrategyName() {
        return "Standard (Flat 1000 pts)";
    }
}
