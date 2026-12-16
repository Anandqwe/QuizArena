package com.quizarena.quizbattle.repository;

import com.quizarena.quizbattle.model.QuizRoom;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface QuizRoomRepository extends JpaRepository<QuizRoom, Long> {

    Optional<QuizRoom> findByRoomCodeIgnoreCase(String roomCode);

    boolean existsByRoomCodeIgnoreCase(String roomCode);

    List<QuizRoom> findAllByOrderByCreatedAtDesc();

    List<QuizRoom> findByStatusIgnoreCaseOrderByCreatedAtDesc(String status);
}
