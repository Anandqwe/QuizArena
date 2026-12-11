package com.quizarena.quizbattle.repository;

import com.quizarena.quizbattle.model.CategoryStat;
import com.quizarena.quizbattle.model.Question;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCallback;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;

/**
 * High-speed JDBC DAO using JdbcTemplate for batch inserts and GROUP BY category analytics.
 */
@Repository
public class QuestionJdbcDao {

    private static final String BATCH_INSERT_SQL =
            "INSERT INTO questions (prompt, option_a, option_b, option_c, option_d, correct_option, category) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)";

    private static final String CATEGORY_STATS_SQL =
            "SELECT category, COUNT(*) AS question_count FROM questions "
                    + "GROUP BY category ORDER BY question_count DESC, category ASC";

    private final JdbcTemplate jdbcTemplate;

    public QuestionJdbcDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Batch-inserts parsed questions into the database using PreparedStatementCallback.
     */
    public int batchInsertQuestions(List<Question> questions) {
        if (questions == null || questions.isEmpty()) {
            return 0;
        }

        Integer inserted = jdbcTemplate.execute(BATCH_INSERT_SQL, (PreparedStatementCallback<Integer>) ps -> {
            int total = 0;
            for (Question q : questions) {
                ps.setString(1, q.getPrompt());
                ps.setString(2, q.getOptionA());
                ps.setString(3, q.getOptionB());
                ps.setString(4, q.getOptionC());
                ps.setString(5, q.getOptionD());
                ps.setString(6, q.getCorrectOption());
                ps.setString(7, q.getCategory());
                ps.addBatch();
            }
            int[] results = ps.executeBatch();
            for (int result : results) {
                if (result >= 0) {
                    total += result;
                } else if (result == java.sql.Statement.SUCCESS_NO_INFO) {
                    total += 1;
                }
            }
            return total;
        });

        return inserted != null ? inserted : 0;
    }

    /**
     * Executes a SQL GROUP BY query with RowMapper to return question counts per category.
     */
    public List<CategoryStat> getCategoryQuestionCounts() {
        List<CategoryStat> stats = jdbcTemplate.query(CATEGORY_STATS_SQL, new RowMapper<CategoryStat>() {
            @Override
            public CategoryStat mapRow(ResultSet rs, int rowNum) throws SQLException {
                return new CategoryStat(
                        rs.getString("category"),
                        rs.getLong("question_count")
                );
            }
        });
        return stats != null ? stats : Collections.emptyList();
    }
}
