package com.quizarena.quizbattle.service;

import com.quizarena.quizbattle.model.Participant;
import com.quizarena.quizbattle.model.Question;
import com.quizarena.quizbattle.model.QuizRoom;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Formatter;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses bulk pipe-delimited trivia questions, sanitizes player inputs,
 * and formats plain-text end-of-game scorecards.
 */
@Service
public class QuestionParserService {

    private static final Pattern QUESTION_LINE_PATTERN = Pattern.compile(
            "^\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*$"
    );
    private static final Pattern MULTI_WHITESPACE_PATTERN = Pattern.compile("\\s+");
    private static final Pattern VALID_OPTION_PATTERN = Pattern.compile("^[ABCD]$");

    /**
     * Parses bulk pipe-delimited question lines:
     * Prompt|OptionA|OptionB|OptionC|OptionD|CorrectOption|Category
     */
    public List<Question> parseBulkQuestions(String rawText) {
        List<Question> parsed = new ArrayList<>();
        if (rawText == null || rawText.isBlank()) {
            return parsed;
        }

        try (BufferedReader reader = new BufferedReader(new StringReader(rawText))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }

                Matcher matcher = QUESTION_LINE_PATTERN.matcher(trimmed);
                if (!matcher.matches()) {
                    continue;
                }

                String prompt = normalizeWhitespace(matcher.group(1));
                String optionA = normalizeWhitespace(matcher.group(2));
                String optionB = normalizeWhitespace(matcher.group(3));
                String optionC = normalizeWhitespace(matcher.group(4));
                String optionD = normalizeWhitespace(matcher.group(5));
                String correctOption = sanitizeAnswer(matcher.group(6));
                String category = normalizeCategory(matcher.group(7));

                if (prompt.isEmpty() || optionA.isEmpty() || optionB.isEmpty()
                        || optionC.isEmpty() || optionD.isEmpty()
                        || correctOption.isEmpty() || category.isEmpty()) {
                    continue;
                }

                parsed.add(new Question(prompt, optionA, optionB, optionC, optionD, correctOption, category));
            }
        } catch (IOException ignored) {
            // StringReader does not perform I/O that throws under normal conditions.
        }

        return parsed;
    }

    /**
     * Normalizes and validates a player's selected answer to A, B, C, or D.
     * Returns an empty string if the input is null, blank, or invalid.
     */
    public String sanitizeAnswer(String rawAnswer) {
        if (rawAnswer == null) {
            return "";
        }
        String normalized = normalizeWhitespace(rawAnswer).toUpperCase(Locale.ROOT);
        if (VALID_OPTION_PATTERN.matcher(normalized).matches()) {
            return normalized;
        }
        return "";
    }

    /**
     * Normalizes category names to consistent Title Case.
     */
    public String normalizeCategory(String rawCategory) {
        if (rawCategory == null) {
            return "";
        }
        String cleaned = normalizeWhitespace(rawCategory);
        if (cleaned.isEmpty()) {
            return "";
        }
        String[] words = cleaned.split(" ");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            if (!word.isEmpty()) {
                if (i > 0) {
                    sb.append(' ');
                }
                sb.append(Character.toUpperCase(word.charAt(0)));
                if (word.length() > 1) {
                    sb.append(word.substring(1).toLowerCase(Locale.ROOT));
                }
            }
        }
        return sb.toString();
    }

    /**
     * Generates a formatted plain-text scorecard using StringBuilder and java.util.Formatter.
     */
    public String formatScorecard(QuizRoom room, Collection<Participant> rankedStandings, String scoringMode) {
        StringBuilder sb = new StringBuilder();
        try (Formatter fmt = new Formatter(sb, Locale.US)) {
            fmt.format("====================================================================%n");
            fmt.format("                    QUIZARENA MATCH SCORECARD                       %n");
            fmt.format("====================================================================%n");
            fmt.format("Room Code : %-8s   Category : %-20s%n",
                    room.getRoomCode(), room.getCategory());
            fmt.format("Status    : %-8s   Scoring  : %-25s%n",
                    room.getStatus(), scoringMode);
            fmt.format("Questions : %-8d   Players  : %-8d%n",
                    room.getTotalQuestions(), rankedStandings != null ? rankedStandings.size() : 0);
            fmt.format("--------------------------------------------------------------------%n");
            fmt.format("%-4s %-18s %8s %7s %9s %11s%n",
                    "Rank", "Player", "Score", "Streak", "Accuracy", "Total Time");
            fmt.format("--------------------------------------------------------------------%n");

            if (rankedStandings == null || rankedStandings.isEmpty()) {
                fmt.format("  No participants have joined this room yet.%n");
            } else {
                int rank = 1;
                for (Participant p : rankedStandings) {
                    String accuracy = p.getTotalAnswered() > 0
                            ? String.format(Locale.US, "%d/%d", p.getCorrectAnswers(), p.getTotalAnswered())
                            : "0/0";
                    double seconds = p.getTotalResponseTimeMs() / 1000.0;
                    String displayName = p.getNickname().length() > 18
                            ? p.getNickname().substring(0, 15) + "..."
                            : p.getNickname();
                    fmt.format("%-4d %-18s %8d %7d %9s %9.2fs%n",
                            rank++, displayName, p.getScore(), p.getBestStreak(), accuracy, seconds);
                }
            }
            fmt.format("====================================================================%n");
        }
        return sb.toString();
    }

    private String normalizeWhitespace(String input) {
        if (input == null) {
            return "";
        }
        return MULTI_WHITESPACE_PATTERN.matcher(input.trim()).replaceAll(" ");
    }
}
