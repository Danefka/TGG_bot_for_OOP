package by.danefka.tgg_bot_for_oop.repository;

import by.danefka.tgg_bot_for_oop.model.Attempt;

import org.springframework.data.jpa.repository.*;

import java.util.*;

public interface AttemptRepository extends JpaRepository<Attempt, Long> {
    Optional<Attempt> findByUpdateId(long updateId);
}
