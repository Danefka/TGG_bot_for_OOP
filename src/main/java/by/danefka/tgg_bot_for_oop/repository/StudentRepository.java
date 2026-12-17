package by.danefka.tgg_bot_for_oop.repository;

import by.danefka.tgg_bot_for_oop.model.Student;

import org.springframework.data.jpa.repository.*;

import java.util.*;

public interface StudentRepository extends JpaRepository<Student, Long> {
    @Modifying
    @Query(
            value = "insert into students (id) values (:id) on conflict do nothing",
            nativeQuery = true)
    void register(long id);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.id = :id")
    Student lock(long id);
}
