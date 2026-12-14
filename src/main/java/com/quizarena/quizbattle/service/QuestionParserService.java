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

    private static final Pattern PIPE_SEVEN_PATTERN = Pattern.compile(
            "^\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*$"
    );
    private static final Pattern PIPE_SIX_PATTERN = Pattern.compile(
            "^\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*$"
    );
    private static final Pattern OPTION_LINE_PATTERN = Pattern.compile("^\\s*([ABCDabcd])\\s*[).:\\-]\\s*(.+)$");
    private static final Pattern ANSWER_LINE_PATTERN = Pattern.compile("^\\s*(?:Answer|Ans|Correct(?:\\s+Answer)?)\\s*[:=\\-]\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern CATEGORY_LINE_PATTERN = Pattern.compile("^\\s*Category\\s*[:=\\-]\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern QUESTION_PREFIX_PATTERN = Pattern.compile("^\\s*(?:Q\\d*\\s*[:.)]|\\d+\\s*[.)])\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern OPTION_ANSWER_PREFIX_PATTERN = Pattern.compile("^(?:Option\\s+)?([ABCD])(?:\\s*[).:\\-].*)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern MULTI_WHITESPACE_PATTERN = Pattern.compile("\\s+");
    private static final Pattern VALID_OPTION_PATTERN = Pattern.compile("^[ABCD]$");

    /**
     * Parses bulk trivia questions from Q&amp;A text blocks, tab-separated rows,
     * or pipe-delimited lines. Defaults omitted categories to "General".
     */
    public List<Question> parseBulkQuestions(String rawText) {
        return parseBulkQuestions(rawText, "General");
    }

    /**
     * Parses bulk trivia questions from Q&amp;A text blocks, tab-separated rows,
     * or pipe-delimited lines, falling back to {@code defaultCategory} when omitted.
     */
    public List<Question> parseBulkQuestions(String rawText, String defaultCategory) {
        List<Question> parsed = new ArrayList<>();
        if (rawText == null || rawText.isBlank()) {
            return parsed;
        }

        String fallbackCategory = normalizeCategory(defaultCategory);
        if (fallbackCategory.isEmpty()) {
            fallbackCategory = "General";
        }

        QaBlockBuilder block = new QaBlockBuilder();
        try (BufferedReader reader = new BufferedReader(new StringReader(rawText))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    addIfValid(parsed, block.build(fallbackCategory));
                    block.reset();
                    continue;
                }
                if (trimmed.startsWith("#")) {
                    continue;
                }

                // Pipe-delimited or tab-separated single-line formats
                if (trimmed.contains("|")) {
                    addIfValid(parsed, block.build(fallbackCategory));
                    block.reset();
                    addIfValid(parsed, parsePipeLine(trimmed, fallbackCategory));
                    continue;
                }
                if (trimmed.contains("\t")) {
                    addIfValid(parsed, block.build(fallbackCategory));
                    block.reset();
                    addIfValid(parsed, parseDelimitedParts(trimmed.split("\\t", -1), fallbackCategory));
                    continue;
                }

                // Multi-line Q&A block format
                if (block.tryConsumeLine(trimmed)) {
                    continue;
                }
                // Current line starts a new question while an old block already has an answer
                if (block.isComplete()) {
                    addIfValid(parsed, block.build(fallbackCategory));
                    block.reset();
                    block.setPrompt(trimmed);
                } else {
                    block.appendOrSetPrompt(trimmed);
                }
            }
            addIfValid(parsed, block.build(fallbackCategory));
        } catch (IOException ignored) {
            // StringReader does not perform I/O that throws under normal conditions.
        }

        return parsed;
    }

    /**
     * Normalizes and validates a question's fields, returning null if required data is invalid.
     */
    public Question normalizeAndValidateQuestion(String rawPrompt,
                                                 String rawOptionA,
                                                 String rawOptionB,
                                                 String rawOptionC,
                                                 String rawOptionD,
                                                 String rawAnswer,
                                                 String rawCategory,
                                                 String fallbackCategory) {
        String prompt = normalizeWhitespace(rawPrompt);
        String optionA = normalizeWhitespace(rawOptionA);
        String optionB = normalizeWhitespace(rawOptionB);
        String optionC = normalizeWhitespace(rawOptionC);
        String optionD = normalizeWhitespace(rawOptionD);
        String correctOption = resolveAnswerOption(rawAnswer, optionA, optionB, optionC, optionD);

        String category = normalizeCategory(rawCategory);
        if (category.isEmpty()) {
            category = normalizeCategory(fallbackCategory);
        }
        if (category.isEmpty()) {
            category = "General";
        }

        if (prompt.isEmpty() || optionA.isEmpty() || optionB.isEmpty()
                || optionC.isEmpty() || optionD.isEmpty() || correctOption.isEmpty()) {
            return null;
        }
        return new Question(prompt, optionA, optionB, optionC, optionD, correctOption, category);
    }

    private Question parsePipeLine(String trimmed, String fallbackCategory) {
        Matcher seven = PIPE_SEVEN_PATTERN.matcher(trimmed);
        if (seven.matches()) {
            return normalizeAndValidateQuestion(
                    seven.group(1), seven.group(2), seven.group(3),
                    seven.group(4), seven.group(5), seven.group(6),
                    seven.group(7), fallbackCategory);
        }
        Matcher six = PIPE_SIX_PATTERN.matcher(trimmed);
        if (six.matches()) {
            return normalizeAndValidateQuestion(
                    six.group(1), six.group(2), six.group(3),
                    six.group(4), six.group(5), six.group(6),
                    null, fallbackCategory);
        }
        return null;
    }

    private Question parseDelimitedParts(String[] parts, String fallbackCategory) {
        if (parts.length < 6 || parts.length > 7) {
            return null;
        }
        String category = parts.length == 7 ? parts[6] : null;
        return normalizeAndValidateQuestion(
                parts[0], parts[1], parts[2], parts[3], parts[4], parts[5],
                category, fallbackCategory);
    }

    private String resolveAnswerOption(String rawAnswer,
                                       String optionA,
                                       String optionB,
                                       String optionC,
                                       String optionD) {
        String direct = sanitizeAnswer(rawAnswer);
        if (!direct.isEmpty()) {
            return direct;
        }
        if (rawAnswer == null) {
            return "";
        }
        String cleaned = normalizeWhitespace(rawAnswer);
        Matcher prefix = OPTION_ANSWER_PREFIX_PATTERN.matcher(cleaned);
        if (prefix.matches()) {
            return prefix.group(1).toUpperCase(Locale.ROOT);
        }
        if (cleaned.equalsIgnoreCase(optionA)) return "A";
        if (cleaned.equalsIgnoreCase(optionB)) return "B";
        if (cleaned.equalsIgnoreCase(optionC)) return "C";
        if (cleaned.equalsIgnoreCase(optionD)) return "D";
        return "";
    }

    private static void addIfValid(List<Question> list, Question q) {
        if (q != null) {
            list.add(q);
        }
    }

    private class QaBlockBuilder {
        private String prompt;
        private String optionA;
        private String optionB;
        private String optionC;
        private String optionD;
        private String answer;
        private String category;

        void reset() {
            prompt = null;
            optionA = null;
            optionB = null;
            optionC = null;
            optionD = null;
            answer = null;
            category = null;
        }

        boolean isComplete() {
            return prompt != null && optionA != null && optionB != null
                    && optionC != null && optionD != null && answer != null;
        }

        void setPrompt(String line) {
            Matcher prefix = QUESTION_PREFIX_PATTERN.matcher(line);
            prompt = prefix.matches() ? prefix.group(1) : line;
        }

        void appendOrSetPrompt(String line) {
            if (prompt == null) {
                setPrompt(line);
            } else if (optionA == null) {
                prompt = prompt + " " + line;
            }
        }

        boolean tryConsumeLine(String line) {
            Matcher optMatcher = OPTION_LINE_PATTERN.matcher(line);
            if (optMatcher.matches()) {
                String letter = optMatcher.group(1).toUpperCase(Locale.ROOT);
                String text = optMatcher.group(2);
                switch (letter) {
                    case "A" -> optionA = text;
                    case "B" -> optionB = text;
                    case "C" -> optionC = text;
                    case "D" -> optionD = text;
                }
                return true;
            }
            Matcher ansMatcher = ANSWER_LINE_PATTERN.matcher(line);
            if (ansMatcher.matches()) {
                answer = ansMatcher.group(1);
                return true;
            }
            Matcher catMatcher = CATEGORY_LINE_PATTERN.matcher(line);
            if (catMatcher.matches()) {
                category = catMatcher.group(1);
                return true;
            }
            return false;
        }

        Question build(String fallbackCategory) {
            if (prompt == null && optionA == null && answer == null) {
                return null;
            }
            return normalizeAndValidateQuestion(
                    prompt, optionA, optionB, optionC, optionD,
                    answer, category, fallbackCategory);
        }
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
