package by.danefka.tgg_bot_for_oop.validation;

import by.danefka.tgg_bot_for_oop.model.*;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ShortAnswerChecker implements AnswerChecker {
    @Override
    public boolean supports(TaskType type) {
        return type.acceptsText();
    }

    @Override
    public CheckResult check(Task task, Submission submission) {
        String answer = submission.text().strip();
        boolean correct;
        if (task.getType() == TaskType.COMMANDS) {
            var rules = task.getRubric();
            int value = ((Number) rules.get("start")).intValue();
            int limit = ((Number) rules.get("limit")).intValue();
            correct = answer.matches("[12]{1," + limit + "}");
            if (correct) {
                for (char command : answer.toCharArray())
                    value = command == '1' ? value + 1 : value * 2;
                correct = value == ((Number) rules.get("target")).intValue();
            }
        } else {
            var options = (List<?>) task.getRubric().get("answers");
            correct =
                    options.stream()
                            .anyMatch(expected -> expected.toString().equalsIgnoreCase(answer));
        }
        return new CheckResult(
                correct,
                correct ? "Верно!" : "Пока неверно. Попробуй ещё раз или возьми подсказку.");
    }
}
