package by.danefka.tgg_bot_for_oop.repository;

import by.danefka.tgg_bot_for_oop.model.Task;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface TaskRepository extends JpaRepository<Task, Long> {
    @Query("""
            select t from Task t
            where t.slot = :slot
            order by (
                select max(s.id) from TrainingSession s
                where s.student.id = :studentId and s.task = t
            ) asc nulls first, t.id
            limit 1
            """)
    Optional<Task> findNext(long studentId, String slot);
}
