package com.quizarena.quizbattle.service;

import com.quizarena.quizbattle.dto.PageResponse;
import com.quizarena.quizbattle.dto.QuestionRequest;
import com.quizarena.quizbattle.dto.QuestionResponse;
import com.quizarena.quizbattle.exception.ValidationException;
import com.quizarena.quizbattle.model.Question;
import com.quizarena.quizbattle.repository.MatchHistoryRepository;
import com.quizarena.quizbattle.repository.QuestionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Service handling CRUD, search, and pagination operations for the trivia question bank.
 */
@Service
public class QuestionService {

    private final QuestionRepository questionRepository;
    private final MatchHistoryRepository matchHistoryRepository;
    private final QuestionParserService questionParserService;

    public QuestionService(QuestionRepository questionRepository,
                           MatchHistoryRepository matchHistoryRepository,
                           QuestionParserService questionParserService) {
        this.questionRepository = questionRepository;
        this.matchHistoryRepository = matchHistoryRepository;
        this.questionParserService = questionParserService;
    }

    /**
     * Returns a paginated, optionally category-filtered and keyword-searched list of questions.
     */
    @Transactional(readOnly = true)
    public PageResponse<QuestionResponse> getQuestions(
            String category, String search, int page, int size, String sortDir) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        Sort.Direction direction = "desc".equalsIgnoreCase(sortDir) ? Sort.Direction.DESC : Sort.Direction.ASC;
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(direction, "id"));

        boolean hasCategory = category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category.trim());
        boolean hasSearch = search != null && !search.isBlank();

        Page<Question> result;
        if (hasCategory && hasSearch) {
            result = questionRepository.findByCategoryIgnoreCaseAndPromptContainingIgnoreCase(
                    category.trim(), search.trim(), pageable);
        } else if (hasCategory) {
            result = questionRepository.findByCategoryIgnoreCase(category.trim(), pageable);
        } else if (hasSearch) {
            result = questionRepository.findByPromptContainingIgnoreCase(search.trim(), pageable);
        } else {
            result = questionRepository.findAll(pageable);
        }

        List<QuestionResponse> content = result.getContent().stream()
                .map(QuestionResponse::from)
                .toList();

        return new PageResponse<>(
                content,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isFirst(),
                result.isLast()
        );
    }

    /**
     * Fetches a single question by ID or throws 404 Not Found.
     */
    @Transactional(readOnly = true)
    public QuestionResponse getQuestionById(Long id) {
        Question question = findQuestionOrThrow(id);
        return QuestionResponse.from(question);
    }

    /**
     * Validates and creates a single question.
     */
    @Transactional
    public QuestionResponse createQuestion(QuestionRequest request) {
        Question validated = validateAndBuild(request);
        Question saved = questionRepository.save(validated);
        return QuestionResponse.from(saved);
    }

    /**
     * Validates and updates an existing question by ID.
     */
    @Transactional
    public QuestionResponse updateQuestion(Long id, QuestionRequest request) {
        Question existing = findQuestionOrThrow(id);
        Question validated = validateAndBuild(request);

        existing.setPrompt(validated.getPrompt());
        existing.setOptionA(validated.getOptionA());
        existing.setOptionB(validated.getOptionB());
        existing.setOptionC(validated.getOptionC());
        existing.setOptionD(validated.getOptionD());
        existing.setCorrectOption(validated.getCorrectOption());
        existing.setCategory(validated.getCategory());

        return QuestionResponse.from(questionRepository.save(existing));
    }

    /**
     * Deletes a question by ID unless it is already referenced by historical match logs.
     */
    @Transactional
    public void deleteQuestion(Long id) {
        Question existing = findQuestionOrThrow(id);
        if (matchHistoryRepository.existsByQuestionId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot delete question " + id + " because it is referenced by existing match history.");
        }
        questionRepository.delete(existing);
    }

    private Question findQuestionOrThrow(Long id) {
        return questionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Question not found with id: " + id));
    }

    private Question validateAndBuild(QuestionRequest request) {
        if (request == null) {
            throw new ValidationException("Request body must not be null.",
                    Map.of("body", "JSON payload is required."));
        }

        Map<String, String> errors = new LinkedHashMap<>();
        String prompt = cleanText(request.prompt());
        String optionA = cleanText(request.optionA());
        String optionB = cleanText(request.optionB());
        String optionC = cleanText(request.optionC());
        String optionD = cleanText(request.optionD());
        String correctOption = questionParserService.sanitizeAnswer(request.correctOption());
        String category = questionParserService.normalizeCategory(request.category());

        if (prompt.isEmpty()) {
            errors.put("prompt", "Prompt is required.");
        } else if (prompt.length() > 1000) {
            errors.put("prompt", "Prompt must not exceed 1000 characters.");
        }

        validateOption("optionA", optionA, errors);
        validateOption("optionB", optionB, errors);
        validateOption("optionC", optionC, errors);
        validateOption("optionD", optionD, errors);

        if (correctOption.isEmpty()) {
            errors.put("correctOption", "correctOption must be one of A, B, C, or D.");
        }

        if (category.isEmpty()) {
            category = "General";
        } else if (category.length() > 100) {
            errors.put("category", "Category must not exceed 100 characters.");
        }

        if (!errors.isEmpty()) {
            throw new ValidationException("Question validation failed.", errors);
        }

        return new Question(prompt, optionA, optionB, optionC, optionD, correctOption, category);
    }

    private void validateOption(String fieldName, String value, Map<String, String> errors) {
        if (value.isEmpty()) {
            errors.put(fieldName, fieldName + " is required.");
        } else if (value.length() > 500) {
            errors.put(fieldName, fieldName + " must not exceed 500 characters.");
        }
    }

    private String cleanText(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().replaceAll("\\s+", " ");
    }
}
