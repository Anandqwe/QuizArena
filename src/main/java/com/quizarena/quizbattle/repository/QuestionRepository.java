package com.quizarena.quizbattle.repository;

import com.quizarena.quizbattle.model.Question;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface QuestionRepository extends JpaRepository<Question, Long> {

    Page<Question> findByCategoryIgnoreCase(String category, Pageable pageable);

    Page<Question> findByPromptContainingIgnoreCase(String keyword, Pageable pageable);

    Page<Question> findByCategoryIgnoreCaseAndPromptContainingIgnoreCase(
            String category, String keyword, Pageable pageable);
}
