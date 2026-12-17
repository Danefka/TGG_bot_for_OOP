package by.danefka.tgg_bot_for_oop.model;

import jakarta.persistence.*;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "attempts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Attempt {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private TrainingSession session;

    @Column(unique = true)
    private long updateId;

    private String answerText;
    private String fileKey;
    private String feedback;
    private boolean correct;
    private java.time.Instant submittedAt;

    public Attempt(
            TrainingSession session,
            long updateId,
            String answerText,
            String fileKey,
            boolean correct,
            String feedback) {
        this.session = session;
        this.updateId = updateId;
        this.answerText = answerText;
        this.fileKey = fileKey;
        this.correct = correct;
        this.feedback = feedback;
        this.submittedAt = java.time.Instant.now();
    }
}
