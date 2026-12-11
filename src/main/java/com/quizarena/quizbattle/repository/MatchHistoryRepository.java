package com.quizarena.quizbattle.repository;

import com.quizarena.quizbattle.model.MatchHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MatchHistoryRepository extends JpaRepository<MatchHistory, Long> {

    boolean existsByQuizRoomIdAndParticipantIdAndQuestionId(Long roomId, Long participantId, Long questionId);

    List<MatchHistory> findByQuizRoomIdOrderByAnsweredAtAsc(Long roomId);
}
