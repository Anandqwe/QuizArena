package com.quizarena.quizbattle.service;

import com.quizarena.quizbattle.config.GameSettingsBean;
import com.quizarena.quizbattle.dto.ParticipantResponse;
import com.quizarena.quizbattle.dto.RoomResponse;
import com.quizarena.quizbattle.exception.ValidationException;
import com.quizarena.quizbattle.model.CategoryStat;
import com.quizarena.quizbattle.model.MatchHistory;
import com.quizarena.quizbattle.model.Participant;
import com.quizarena.quizbattle.model.Question;
import com.quizarena.quizbattle.model.QuizRoom;
import com.quizarena.quizbattle.repository.MatchHistoryRepository;
import com.quizarena.quizbattle.repository.ParticipantRepository;
import com.quizarena.quizbattle.repository.QuestionJdbcDao;
import com.quizarena.quizbattle.repository.QuestionRepository;
import com.quizarena.quizbattle.repository.QuizRoomRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.ListIterator;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Core multiplayer game engine managing in-memory room question queues,
 * TreeSet leaderboards, answer evaluation, and post-game review summaries.
 */
@Service
public class GameEngineService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int ROOM_CODE_LENGTH = 4;

    private final ScoringStrategy scoringStrategy;
    private final GameSettingsBean gameSettingsBean;
    private final QuizRoomRepository quizRoomRepository;
    private final QuestionRepository questionRepository;
    private final ParticipantRepository participantRepository;
    private final MatchHistoryRepository matchHistoryRepository;
    private final QuestionJdbcDao questionJdbcDao;

    private QuestionParserService scorecardFormatter;

    private final SecureRandom random = new SecureRandom();
    private final ConcurrentHashMap<String, Queue<Question>> roomQuestionQueues = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Question> currentRoomQuestions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, List<Question>> servedRoomQuestions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, TreeSet<Participant>> roomLeaderboards = new ConcurrentHashMap<>();

    public GameEngineService(ScoringStrategy scoringStrategy,
                             GameSettingsBean gameSettingsBean,
                             QuizRoomRepository quizRoomRepository,
                             QuestionRepository questionRepository,
                             ParticipantRepository participantRepository,
                             MatchHistoryRepository matchHistoryRepository,
                             QuestionJdbcDao questionJdbcDao) {
        this.scoringStrategy = scoringStrategy;
        this.gameSettingsBean = gameSettingsBean;
        this.quizRoomRepository = quizRoomRepository;
        this.questionRepository = questionRepository;
        this.participantRepository = participantRepository;
        this.matchHistoryRepository = matchHistoryRepository;
        this.questionJdbcDao = questionJdbcDao;
    }

    /**
     * Setter injection for the scorecard formatting helper (QuestionParserService).
     */
    @Autowired
    public void setScorecardFormatter(QuestionParserService scorecardFormatter) {
        this.scorecardFormatter = scorecardFormatter;
    }

    /**
     * Parses bulk question text (Q&amp;A blocks, TSV, or pipe-delimited) and batch-inserts via JDBC.
     */
    public Map<String, Object> importBulkQuestions(String rawText) {
        return importBulkQuestions(rawText, "General");
    }

    /**
     * Parses bulk question text with a fallback default category and batch-inserts via JDBC.
     */
    public Map<String, Object> importBulkQuestions(String rawText, String defaultCategory) {
        List<Question> parsed = scorecardFormatter.parseBulkQuestions(rawText, defaultCategory);
        return saveImportedQuestions(parsed,
                "No valid questions found. Add a question, 4 options (A-D), and a correct answer.");
    }

    /**
     * Validates structured question objects from the UI builder or JSON API and batch-inserts via JDBC.
     */
    public Map<String, Object> importStructuredQuestions(List<Question> questions, String defaultCategory) {
        List<Question> validQuestions = new ArrayList<>();
        if (questions != null) {
            for (Question q : questions) {
                if (q == null) {
                    continue;
                }
                Question normalized = scorecardFormatter.normalizeAndValidateQuestion(
                        q.getPrompt(),
                        q.getOptionA(),
                        q.getOptionB(),
                        q.getOptionC(),
                        q.getOptionD(),
                        q.getCorrectOption(),
                        q.getCategory(),
                        defaultCategory
                );
                if (normalized != null) {
                    validQuestions.add(normalized);
                }
            }
        }
        return saveImportedQuestions(validQuestions,
                "Please fill in the question, all 4 options (A-D), and select the correct answer.");
    }

    private Map<String, Object> saveImportedQuestions(List<Question> parsed, String emptyErrorMessage) {
        if (parsed == null || parsed.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, emptyErrorMessage);
        }
        int savedCount = questionJdbcDao.batchInsertQuestions(parsed);
        List<CategoryStat> stats = questionJdbcDao.getCategoryQuestionCounts();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("savedCount", savedCount);
        result.put("message", "Successfully imported " + savedCount + " question(s) into MySQL.");
        result.put("stats", stats);
        return result;
    }

    /**
     * Returns category-wise question counts from MySQL via JdbcTemplate RowMapper.
     */
    public Map<String, Object> getQuestionStats() {
        List<CategoryStat> stats = questionJdbcDao.getCategoryQuestionCounts();
        long totalQuestions = stats.stream().mapToLong(CategoryStat::count).sum();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalQuestions", totalQuestions);
        result.put("categories", stats);
        return result;
    }

    /**
     * Creates a new QuizRoom with a unique 4-character code and loads matching questions into an in-memory Queue.
     */
    @Transactional
    public Map<String, Object> createRoom(String requestedCategory) {
        return createRoom(requestedCategory, null, null);
    }

    /**
     * Creates a new QuizRoom with optional custom capacity and timer overrides.
     */
    @Transactional
    public Map<String, Object> createRoom(String requestedCategory, Integer maxPlayers, Integer questionTimerSeconds) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        if (maxPlayers != null && (maxPlayers < 1 || maxPlayers > 500)) {
            fieldErrors.put("maxPlayers", "maxPlayers must be between 1 and 500.");
        }
        if (questionTimerSeconds != null && (questionTimerSeconds < 5 || questionTimerSeconds > 300)) {
            fieldErrors.put("questionTimerSeconds", "questionTimerSeconds must be between 5 and 300.");
        }
        if (!fieldErrors.isEmpty()) {
            throw new ValidationException("Room configuration validation failed.", fieldErrors);
        }

        String normalizedCategory = (requestedCategory == null || requestedCategory.isBlank()
                || "ALL".equalsIgnoreCase(requestedCategory.trim()))
                ? "ALL"
                : scorecardFormatter.normalizeCategory(requestedCategory);

        List<Question> allQuestions = questionRepository.findAll();
        List<Question> matchingQuestions = allQuestions.stream()
                .filter(q -> "ALL".equalsIgnoreCase(normalizedCategory)
                        || q.getCategory().equalsIgnoreCase(normalizedCategory))
                .collect(Collectors.toCollection(ArrayList::new));

        if (matchingQuestions.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No questions available for category '" + normalizedCategory + "'. Import questions first.");
        }

        int resolvedMaxPlayers = maxPlayers != null ? maxPlayers : gameSettingsBean.getDefaultRoomSize();
        int resolvedTimerSeconds = questionTimerSeconds != null
                ? questionTimerSeconds
                : gameSettingsBean.getQuestionTimerSeconds();

        String roomCode = generateUniqueRoomCode();
        QuizRoom room = new QuizRoom(
                roomCode,
                normalizedCategory,
                resolvedMaxPlayers,
                resolvedTimerSeconds,
                matchingQuestions.size()
        );
        room = quizRoomRepository.save(room);

        Queue<Question> queue = new LinkedList<>(matchingQuestions);
        roomQuestionQueues.put(roomCode, queue);
        servedRoomQuestions.put(roomCode, Collections.synchronizedList(new ArrayList<>()));
        roomLeaderboards.put(roomCode, createLeaderboardSet());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("roomId", room.getId());
        response.put("roomCode", room.getRoomCode());
        response.put("category", room.getCategory());
        response.put("status", room.getStatus());
        response.put("questionCount", room.getTotalQuestions());
        response.put("maxPlayers", room.getMaxPlayers());
        response.put("questionTimerSeconds", room.getQuestionTimerSeconds());
        response.put("scoringMode", scoringStrategy.getStrategyName());
        return response;
    }

    /**
     * Lists quiz rooms ordered by newest first, optionally filtered by status.
     */
    @Transactional(readOnly = true)
    public List<RoomResponse> listRooms(String status) {
        List<QuizRoom> rooms = (status != null && !status.isBlank())
                ? quizRoomRepository.findByStatusIgnoreCaseOrderByCreatedAtDesc(status.trim())
                : quizRoomRepository.findAllByOrderByCreatedAtDesc();

        return rooms.stream()
                .map(room -> RoomResponse.from(
                        room,
                        scoringStrategy.getStrategyName(),
                        participantRepository.countByQuizRoomId(room.getId())))
                .toList();
    }

    /**
     * Fetches room metadata and participant count by room code.
     */
    @Transactional(readOnly = true)
    public RoomResponse getRoomDetails(String roomCode) {
        String code = normalizeRoomCode(roomCode);
        QuizRoom room = findRoomOrThrow(code);
        long count = participantRepository.countByQuizRoomId(room.getId());
        return RoomResponse.from(room, scoringStrategy.getStrategyName(), count);
    }

    /**
     * Lists all participants currently registered in the specified room.
     */
    @Transactional(readOnly = true)
    public List<ParticipantResponse> getRoomParticipants(String roomCode) {
        String code = normalizeRoomCode(roomCode);
        QuizRoom room = findRoomOrThrow(code);
        return participantRepository.findByQuizRoomId(room.getId()).stream()
                .map(ParticipantResponse::from)
                .toList();
    }

    /**
     * Marks a room as FINISHED and clears active in-memory question state.
     */
    @Transactional
    public RoomResponse closeRoom(String roomCode) {
        String code = normalizeRoomCode(roomCode);
        QuizRoom room = findRoomOrThrow(code);
        room.setStatus("FINISHED");
        room = quizRoomRepository.save(room);

        roomQuestionQueues.remove(code);
        currentRoomQuestions.remove(code);

        long count = participantRepository.countByQuizRoomId(room.getId());
        return RoomResponse.from(room, scoringStrategy.getStrategyName(), count);
    }

    /**
     * Deletes a room along with its participants and match history, and clears in-memory state.
     */
    @Transactional
    public void deleteRoom(String roomCode) {
        String code = normalizeRoomCode(roomCode);
        QuizRoom room = findRoomOrThrow(code);

        roomQuestionQueues.remove(code);
        currentRoomQuestions.remove(code);
        servedRoomQuestions.remove(code);
        roomLeaderboards.remove(code);

        quizRoomRepository.delete(room);
    }

    /**
     * Registers a new Participant in the target QuizRoom and adds them to the live TreeSet leaderboard.
     */
    @Transactional
    public Map<String, Object> joinRoom(String roomCode, String nickname) {
        String code = normalizeRoomCode(roomCode);
        if (nickname == null || nickname.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nickname must not be blank.");
        }
        String cleanNickname = nickname.trim().replaceAll("\\s+", " ");
        if (cleanNickname.length() > 60) {
            cleanNickname = cleanNickname.substring(0, 60);
        }

        QuizRoom room = findRoomOrThrow(code);
        if ("FINISHED".equalsIgnoreCase(room.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Room " + code + " has already finished.");
        }

        List<Participant> existingParticipants = participantRepository.findByQuizRoomId(room.getId());
        if (existingParticipants.size() >= room.getMaxPlayers()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Room " + code + " is full (max " + room.getMaxPlayers() + " players).");
        }

        String finalNickname = cleanNickname;
        Participant participant = participantRepository
                .findByQuizRoomIdAndNicknameIgnoreCase(room.getId(), finalNickname)
                .orElseGet(() -> participantRepository.save(new Participant(finalNickname, room)));

        refreshLeaderboard(code, room.getId());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("participantId", participant.getId());
        response.put("nickname", participant.getNickname());
        response.put("roomCode", room.getRoomCode());
        response.put("category", room.getCategory());
        response.put("score", participant.getScore());
        response.put("streak", participant.getStreak());
        response.put("questionTimerSeconds", room.getQuestionTimerSeconds());
        response.put("totalQuestions", room.getTotalQuestions());
        return response;
    }

    /**
     * Pops and returns the next question from the room's Queue without leaking the correct option.
     */
    @Transactional
    public Map<String, Object> getNextQuestion(String roomCode) {
        String code = normalizeRoomCode(roomCode);
        QuizRoom room = findRoomOrThrow(code);
        Queue<Question> queue = roomQuestionQueues.get(code);

        if (queue == null || queue.isEmpty()) {
            room.setStatus("FINISHED");
            quizRoomRepository.save(room);
            currentRoomQuestions.remove(code);

            Map<String, Object> finishedPayload = new LinkedHashMap<>();
            finishedPayload.put("roomCode", code);
            finishedPayload.put("finished", true);
            finishedPayload.put("message", "All questions in room " + code + " have been completed!");
            finishedPayload.put("totalQuestions", room.getTotalQuestions());
            finishedPayload.put("remainingQuestions", 0);
            finishedPayload.put("reviewSummary", buildQuestionReviewSummary(code));
            return finishedPayload;
        }

        Question nextQuestion;
        int questionNumber;
        int remaining;
        synchronized (queue) {
            nextQuestion = queue.poll();
            if (nextQuestion == null) {
                room.setStatus("FINISHED");
                quizRoomRepository.save(room);
                currentRoomQuestions.remove(code);

                Map<String, Object> finishedPayload = new LinkedHashMap<>();
                finishedPayload.put("roomCode", code);
                finishedPayload.put("finished", true);
                finishedPayload.put("message", "All questions in room " + code + " have been completed!");
                finishedPayload.put("totalQuestions", room.getTotalQuestions());
                finishedPayload.put("remainingQuestions", 0);
                finishedPayload.put("reviewSummary", buildQuestionReviewSummary(code));
                return finishedPayload;
            }
            List<Question> served = servedRoomQuestions.computeIfAbsent(code,
                    k -> Collections.synchronizedList(new ArrayList<>()));
            served.add(nextQuestion);
            questionNumber = served.size();
            remaining = queue.size();
            currentRoomQuestions.put(code, nextQuestion);
        }

        if ("WAITING".equalsIgnoreCase(room.getStatus())) {
            room.setStatus("ACTIVE");
            quizRoomRepository.save(room);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("roomCode", code);
        payload.put("finished", false);
        payload.put("questionId", nextQuestion.getId());
        payload.put("prompt", nextQuestion.getPrompt());
        payload.put("optionA", nextQuestion.getOptionA());
        payload.put("optionB", nextQuestion.getOptionB());
        payload.put("optionC", nextQuestion.getOptionC());
        payload.put("optionD", nextQuestion.getOptionD());
        payload.put("category", nextQuestion.getCategory());
        payload.put("questionNumber", questionNumber);
        payload.put("totalQuestions", room.getTotalQuestions());
        payload.put("remainingQuestions", remaining);
        payload.put("timeLimitSeconds", room.getQuestionTimerSeconds());
        return payload;
    }

    /**
     * Evaluates a participant's answer, updates score/streak in MySQL, logs MatchHistory,
     * and refreshes the in-memory TreeSet leaderboard.
     */
    @Transactional
    public Map<String, Object> submitAnswer(String roomCode, Long participantId, String selectedOption,
                                            Long responseTimeMs, Long optionalQuestionId) {
        String code = normalizeRoomCode(roomCode);
        if (participantId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "participantId is required.");
        }

        QuizRoom room = findRoomOrThrow(code);
        Participant participant = participantRepository.findById(participantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Participant not found: " + participantId));

        if (!participant.getQuizRoom().getId().equals(room.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Participant does not belong to room " + code + ".");
        }

        Question targetQuestion = resolveTargetQuestion(code, optionalQuestionId);
        if (targetQuestion == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No active question in room " + code + ". Fetch the next question first.");
        }

        if (matchHistoryRepository.existsByQuizRoomIdAndParticipantIdAndQuestionId(
                room.getId(), participant.getId(), targetQuestion.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Participant has already answered this question.");
        }

        String sanitizedOption = scorecardFormatter.sanitizeAnswer(selectedOption);
        boolean correct = !sanitizedOption.isEmpty()
                && sanitizedOption.equalsIgnoreCase(targetQuestion.getCorrectOption());

        long safeResponseMs = responseTimeMs != null
                ? Math.max(0L, Math.min(responseTimeMs, room.getQuestionTimerSeconds() * 1000L))
                : room.getQuestionTimerSeconds() * 1000L;

        int updatedStreak = correct ? participant.getStreak() + 1 : 0;
        int pointsEarned = scoringStrategy.calculatePoints(
                correct, updatedStreak, safeResponseMs, room.getQuestionTimerSeconds());

        participant.setScore(participant.getScore() + pointsEarned);
        participant.setStreak(updatedStreak);
        if (updatedStreak > participant.getBestStreak()) {
            participant.setBestStreak(updatedStreak);
        }
        if (correct) {
            participant.setCorrectAnswers(participant.getCorrectAnswers() + 1);
        }
        participant.setTotalAnswered(participant.getTotalAnswered() + 1);
        participant.setTotalResponseTimeMs(participant.getTotalResponseTimeMs() + safeResponseMs);
        participantRepository.save(participant);

        String recordedChoice = sanitizedOption.isEmpty() ? "NONE" : sanitizedOption;
        MatchHistory history = new MatchHistory(
                room, participant, targetQuestion, recordedChoice,
                correct, pointsEarned, updatedStreak, safeResponseMs);
        matchHistoryRepository.save(history);

        refreshLeaderboard(code, room.getId());

        Map<String, Object> feedback = new LinkedHashMap<>();
        feedback.put("roomCode", code);
        feedback.put("participantId", participant.getId());
        feedback.put("nickname", participant.getNickname());
        feedback.put("questionId", targetQuestion.getId());
        feedback.put("selectedOption", recordedChoice);
        feedback.put("correctOption", targetQuestion.getCorrectOption());
        feedback.put("correctAnswerText", targetQuestion.getOptionText(targetQuestion.getCorrectOption()));
        feedback.put("correct", correct);
        feedback.put("pointsEarned", pointsEarned);
        feedback.put("totalScore", participant.getScore());
        feedback.put("streak", participant.getStreak());
        feedback.put("bestStreak", participant.getBestStreak());
        feedback.put("responseTimeMs", safeResponseMs);
        feedback.put("scoringMode", scoringStrategy.getStrategyName());
        return feedback;
    }

    /**
     * Returns the TreeSet-ranked standings, formatted plain-text scorecard, and ListIterator question review.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getLeaderboard(String roomCode) {
        String code = normalizeRoomCode(roomCode);
        QuizRoom room = findRoomOrThrow(code);
        TreeSet<Participant> leaderboard = refreshLeaderboard(code, room.getId());

        List<Map<String, Object>> standingsList = new ArrayList<>();
        int rank = 1;
        for (Participant p : leaderboard) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("rank", rank++);
            row.put("participantId", p.getId());
            row.put("nickname", p.getNickname());
            row.put("score", p.getScore());
            row.put("streak", p.getStreak());
            row.put("bestStreak", p.getBestStreak());
            row.put("correctAnswers", p.getCorrectAnswers());
            row.put("totalAnswered", p.getTotalAnswered());
            row.put("totalResponseTimeMs", p.getTotalResponseTimeMs());
            standingsList.add(row);
        }

        String formattedScorecard = scorecardFormatter.formatScorecard(
                room, leaderboard, scoringStrategy.getStrategyName());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("roomCode", room.getRoomCode());
        response.put("category", room.getCategory());
        response.put("status", room.getStatus());
        response.put("totalQuestions", room.getTotalQuestions());
        response.put("scoringMode", scoringStrategy.getStrategyName());
        response.put("standings", standingsList);
        response.put("scorecard", formattedScorecard);
        response.put("reviewSummary", buildQuestionReviewSummary(code));
        return response;
    }

    /**
     * Uses ListIterator to generate post-game question review summaries in served order.
     */
    public List<Map<String, Object>> buildQuestionReviewSummary(String roomCode) {
        List<Question> served = servedRoomQuestions.get(roomCode.toUpperCase(Locale.ROOT));
        if (served == null || served.isEmpty()) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> summary = new ArrayList<>();
        synchronized (served) {
            ListIterator<Question> iterator = served.listIterator();
            while (iterator.hasNext()) {
                int number = iterator.nextIndex() + 1;
                Question q = iterator.next();
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("questionNumber", number);
                item.put("questionId", q.getId());
                item.put("category", q.getCategory());
                item.put("prompt", q.getPrompt());
                item.put("correctOption", q.getCorrectOption());
                item.put("correctAnswerText", q.getOptionText(q.getCorrectOption()));
                summary.add(item);
            }
        }
        return summary;
    }

    private Question resolveTargetQuestion(String roomCode, Long optionalQuestionId) {
        if (optionalQuestionId != null) {
            List<Question> served = servedRoomQuestions.get(roomCode);
            if (served != null) {
                synchronized (served) {
                    for (Question q : served) {
                        if (optionalQuestionId.equals(q.getId())) {
                            return q;
                        }
                    }
                }
            }
            return questionRepository.findById(optionalQuestionId).orElse(null);
        }
        return currentRoomQuestions.get(roomCode);
    }

    private TreeSet<Participant> refreshLeaderboard(String roomCode, Long roomId) {
        List<Participant> participants = participantRepository.findByQuizRoomId(roomId);
        TreeSet<Participant> sorted = createLeaderboardSet();
        sorted.addAll(participants);
        roomLeaderboards.put(roomCode, sorted);
        return sorted;
    }

    /**
     * Creates a TreeSet sorted via Lambda comparator:
     * 1) highest score first, 2) fastest total response time, 3) nickname, 4) id tie-breaker.
     */
    private TreeSet<Participant> createLeaderboardSet() {
        Comparator<Participant> comparator = (p1, p2) -> {
            int scoreCmp = Integer.compare(p2.getScore(), p1.getScore());
            if (scoreCmp != 0) {
                return scoreCmp;
            }
            int timeCmp = Long.compare(p1.getTotalResponseTimeMs(), p2.getTotalResponseTimeMs());
            if (timeCmp != 0) {
                return timeCmp;
            }
            int nameCmp = String.CASE_INSENSITIVE_ORDER.compare(p1.getNickname(), p2.getNickname());
            if (nameCmp != 0) {
                return nameCmp;
            }
            if (p1.getId() != null && p2.getId() != null) {
                return Long.compare(p1.getId(), p2.getId());
            }
            return 0;
        };
        return new TreeSet<>(comparator);
    }

    private QuizRoom findRoomOrThrow(String code) {
        return quizRoomRepository.findByRoomCodeIgnoreCase(code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Quiz room not found for code: " + code));
    }

    private String normalizeRoomCode(String roomCode) {
        if (roomCode == null || roomCode.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Room code is required.");
        }
        return roomCode.trim().toUpperCase(Locale.ROOT);
    }

    private String generateUniqueRoomCode() {
        for (int attempt = 0; attempt < 50; attempt++) {
            StringBuilder sb = new StringBuilder(ROOM_CODE_LENGTH);
            for (int i = 0; i < ROOM_CODE_LENGTH; i++) {
                sb.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
            }
            String candidate = sb.toString();
            if (!quizRoomRepository.existsByRoomCodeIgnoreCase(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate a unique 4-character room code.");
    }
}
