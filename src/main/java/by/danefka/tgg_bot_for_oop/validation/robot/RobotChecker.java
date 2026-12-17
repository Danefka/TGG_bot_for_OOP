package by.danefka.tgg_bot_for_oop.validation.robot;

import by.danefka.tgg_bot_for_oop.model.*;
import by.danefka.tgg_bot_for_oop.validation.*;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.*;

@Component
public class RobotChecker implements AnswerChecker {
    @Override
    public boolean supports(TaskType type) {
        return type == TaskType.ROBOT;
    }

    @Override
    public CheckResult check(Task task, Submission answer) {
        String source = new String(answer.bytes(), StandardCharsets.UTF_8).replace("\uFEFF", "");
        try {
            var program = new Parser(source).program();
            for (Object width : (List<?>) task.getRubric().get("widths")) {
                var field = new Corridor(((Number) width).intValue());
                try {
                    for (var command : program) command.run(field);
                } catch (IllegalArgumentException e) {
                    return new CheckResult(
                            false, "Коридор длиной " + width + ": " + e.getMessage());
                }
                if (field.painted.cardinality() != field.width)
                    return new CheckResult(
                            false,
                            "Коридор длиной "
                                    + width
                                    + ": остались незакрашенные клетки. Поле: "
                                    + field.picture());
            }
            return new CheckResult(true, "Все тестовые коридоры закрашены, Робот завершил работу.");
        } catch (IllegalArgumentException e) {
            return new CheckResult(false, e.getMessage());
        }
    }

    private static class Corridor {
        final int width;
        final BitSet painted = new BitSet();
        int x, steps;

        Corridor(int width) {
            this.width = width;
        }

        void tick() {
            if (++steps > 10_000) throw new IllegalArgumentException("превышен лимит шагов.");
        }

        boolean free(String direction) {
            return switch (direction) {
                case "справа" -> x + 1 < width;
                case "слева" -> x > 0;
                case "сверху", "снизу" -> false;
                default -> throw new IllegalArgumentException("Неизвестное направление.");
            };
        }

        String picture() {
            var text = new StringBuilder();
            for (int i = 0; i < width; i++) text.append(painted.get(i) ? "■" : "□");
            return text.toString();
        }

        void move(String command, int line) {
            tick();
            if (command.equals("закрасить")) {
                painted.set(x);
                return;
            }
            int next =
                    switch (command) {
                        case "влево" -> x - 1;
                        case "вправо" -> x + 1;
                        default -> -1;
                    };
            if (next < 0 || next >= width)
                throw new IllegalArgumentException(
                        "столкновение со стеной, команда " + line + " («" + command + "»).");
            x = next;
        }
    }

    private interface Command {
        void run(Corridor f);
    }

    private interface Condition {
        boolean test(Corridor f);
    }

    private static class Parser {
        private final List<String> lines;
        private int pos;

        Parser(String source) {
            lines =
                    source.lines()
                            .map(s -> s.split("\\|", -1)[0])
                            .flatMap(s -> Arrays.stream(s.split(";")))
                            .map(s -> s.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " "))
                            .filter(s -> !s.isEmpty())
                            .toList();
            if (lines.size() > 1000) throw new IllegalArgumentException("Слишком много команд.");
        }

        List<Command> program() {
            if (pos < lines.size() && lines.get(pos).equals("использовать робот")) pos++;
            if (pos < lines.size() && lines.get(pos).matches("алг( .*)?")) pos++;
            boolean wrapped = take("нач");
            var commands = block(0);
            if (wrapped) expect("кон");
            if (pos != lines.size()) throw error("неожиданное завершение блока");
            return commands;
        }

        private List<Command> block(int depth) {
            if (depth > 24) throw error("слишком много вложенных блоков");
            var result = new ArrayList<Command>();
            while (pos < lines.size()
                    && !Set.of("кц", "все", "иначе", "кон").contains(lines.get(pos))) {
                int number = pos + 1;
                String s = lines.get(pos++);
                if (Set.of("влево", "вправо", "вверх", "вниз", "закрасить").contains(s))
                    result.add(f -> f.move(s, number));
                else if (s.startsWith("нц пока ")) {
                    var cond = condition(s.substring(8));
                    var body = block(depth + 1);
                    expect("кц");
                    result.add(
                            f -> {
                                while (cond.test(f)) {
                                    f.tick();
                                    body.forEach(c -> c.run(f));
                                }
                            });
                } else if (s.startsWith("если ")) {
                    boolean inline = s.endsWith(" то");
                    var cond = condition(s.substring(5, inline ? s.length() - 3 : s.length()));
                    if (!inline) expect("то");
                    var yes = block(depth + 1);
                    List<Command> no = take("иначе") ? block(depth + 1) : List.of();
                    expect("все");
                    result.add(
                            f -> {
                                f.tick();
                                (cond.test(f) ? yes : no).forEach(c -> c.run(f));
                            });
                } else
                    throw error(
                            "неизвестная команда «"
                                    + s.substring(0, Math.min(s.length(), 80))
                                    + "»");
            }
            return result;
        }

        private Condition condition(String raw) {
            boolean inverse = raw.startsWith("не ");
            String[] parts = (inverse ? raw.substring(3) : raw).split(" ");
            if (parts.length != 2
                    || !Set.of("слева", "справа", "сверху", "снизу").contains(parts[0])
                    || !Set.of("свободно", "стена").contains(parts[1]))
                throw error("ожидается проверка стены или свободной клетки");
            boolean freeExpected = parts[1].equals("свободно") != inverse;
            return f -> f.free(parts[0]) == freeExpected;
        }

        private boolean take(String word) {
            if (pos >= lines.size() || !lines.get(pos).equals(word)) return false;
            pos++;
            return true;
        }

        private void expect(String word) {
            if (!take(word)) throw error("ожидается «" + word + "»");
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(
                    "Команда " + Math.max(1, pos) + ": " + message + ".");
        }
    }
}
