package by.danefka.tgg_bot_for_oop.repository;

import by.danefka.tgg_bot_for_oop.model.TaskFile;

import org.springframework.data.jpa.repository.*;

import java.util.*;

public interface TaskFileRepository extends JpaRepository<TaskFile, Long> {
    List<TaskFile> findByTaskIdOrderById(long taskId);
}
