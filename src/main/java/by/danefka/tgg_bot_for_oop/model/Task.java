package by.danefka.tgg_bot_for_oop.model;

import jakarta.persistence.*;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "tasks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Task {
    @Id private Long id;
    private String slot;
    private String topic;
    private String prompt;
    private String hint;
    private String solution;

    @Enumerated(EnumType.STRING)
    private TaskType type;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    private java.util.Map<String, Object> rubric;

    public String title() {
        return "№ " + slot + " · " + topic;
    }
}
