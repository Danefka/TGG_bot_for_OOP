package by.danefka.tgg_bot_for_oop.repository;

import by.danefka.tgg_bot_for_oop.model.TrainingSession;

import org.springframework.data.jpa.repository.*;

import java.util.*;

public interface TrainingSessionRepository extends JpaRepository<TrainingSession, Long> {
    Optional<TrainingSession> findByStudentIdAndState(long studentId, TrainingSession.State state);

    List<TrainingSession> findByStudentIdOrderById(long studentId);
}
