package by.danefka.tgg_bot_for_oop.validation;

import java.util.List;

public record CheckResult(boolean correct, String feedback) {
    public static CheckResult criteria(List<String> problems) {
        if (problems.isEmpty())
            return new CheckResult(true, "Все автоматические проверки пройдены.");
        return new CheckResult(false, String.join("\n", problems));
    }
}
