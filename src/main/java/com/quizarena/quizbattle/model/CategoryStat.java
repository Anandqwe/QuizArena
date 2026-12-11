package com.quizarena.quizbattle.model;

/**
 * Projection record for category-wise question counts returned by JDBC GROUP BY queries.
 */
public record CategoryStat(String category, long count) {
}
