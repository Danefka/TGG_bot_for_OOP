package by.danefka.tgg_bot_for_oop.model;

import jakarta.persistence.*;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "students")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Student {
    @Id private Long id; // Telegram user ID in a private chat

    public Student(long id) {
        this.id = id;
    }
}
