package by.danefka.tgg_bot_for_oop.model;

import jakarta.persistence.*;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "training_sessions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TrainingSession {
    public enum State {
        OPEN,
        INDEPENDENT,
        ASSISTED,
        SHOWN,
        ABANDONED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private Student student;

    @ManyToOne(optional = false)
    private Task task;

    @Enumerated(EnumType.STRING)
    private State state;

    private boolean hintUsed;
    private int submissions;
    private java.time.Instant startedAt;

    public TrainingSession(Student student, Task task) {
        this.student = student;
        this.task = task;
        this.state = State.OPEN;
        this.startedAt = java.time.Instant.now();
    }

    public void useHint() {
        hintUsed = true;
    }

    public void abandon() {
        state = State.ABANDONED;
    }

    public void reveal() {
        state = State.SHOWN;
    }

    public void record(boolean correct) {
        submissions++;
        if (correct) state = submissions == 1 && !hintUsed ? State.INDEPENDENT : State.ASSISTED;
    }
}
