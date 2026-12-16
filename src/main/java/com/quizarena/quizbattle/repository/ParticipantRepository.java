package com.quizarena.quizbattle.repository;

import com.quizarena.quizbattle.model.Participant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ParticipantRepository extends JpaRepository<Participant, Long> {

    List<Participant> findByQuizRoomId(Long roomId);

    long countByQuizRoomId(Long roomId);

    Optional<Participant> findByQuizRoomIdAndNicknameIgnoreCase(Long roomId, String nickname);
}
