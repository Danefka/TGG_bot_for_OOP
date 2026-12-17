package by.danefka.tgg_bot_for_oop.validation;

import by.danefka.tgg_bot_for_oop.model.Task;
import by.danefka.tgg_bot_for_oop.model.TaskType;

public interface AnswerChecker {
    boolean supports(TaskType type);

    CheckResult check(Task task, Submission answer);
}
