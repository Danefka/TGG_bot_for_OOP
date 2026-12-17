package by.danefka.tgg_bot_for_oop.telegram;

import by.danefka.tgg_bot_for_oop.model.*;
import by.danefka.tgg_bot_for_oop.service.SubmissionFileService;
import by.danefka.tgg_bot_for_oop.service.TrainingService;
import by.danefka.tgg_bot_for_oop.validation.*;
import by.danefka.tgg_bot_for_oop.validation.program.ProgramChecker;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.*;

@Component
@RequiredArgsConstructor
class TrainingController {
    private final TelegramApi api;
    private final TrainingService training;
    private final List<AnswerChecker> checkers;
    private final ProgramChecker programs;
    private final SubmissionFileService submissions;

    void handle(JsonNode update) throws IOException, InterruptedException {
        var callback = update.path("callback_query");
        boolean clicked = !callback.isMissingNode();
        var message = clicked ? callback.path("message") : update.path("message");
        if (!"private".equals(message.path("chat").path("type").asString(""))) return;
        long chat = message.path("chat").path("id").asLong();
        Long edit = clicked ? message.path("message_id").asLong() : null;
        String action =
                clicked ? callback.path("data").asString("") : message.path("text").asString("");
        if (clicked) {
            try {
                api.acknowledge(callback.path("id").asString());
            } catch (TelegramApi.ApiError e) {
                if (e.code != 400) throw e;
            } // An old callback may already be acknowledged.
        }
        try {
            BotView response =
                    clicked
                            ? click(chat, action)
                            : message(chat, update.path("update_id").asLong(), action, message);
            if (response != null) api.display(chat, edit, response);
        } catch (IllegalArgumentException e) {
            api.display(chat, null, BotView.message(e.getMessage()));
        }
    }

    private BotView message(long user, long update, String text, JsonNode message)
            throws IOException, InterruptedException {
        return switch (text) {
            case "/start", "/menu", "/help" -> BotView.menu();
            case "/practice" ->
                    training.active(user).map(s -> card(s, "")).orElseGet(BotView::menu);
            case "/stats" -> BotView.progress(training.progress(user));
            case "/mistakes" -> BotView.mistakes(training.mistakes(user));
            default -> submit(user, update, text, message.path("document"));
        };
    }

    private BotView click(long user, String action) throws IOException, InterruptedException {
        String[] parts = action.split(":", 2);
        return switch (parts[0]) {
            case "menu" -> BotView.menu();
            case "short", "files" -> BotView.slots(action.equals("files"));
            case "stats" -> BotView.progress(training.progress(user));
            case "mistakes" -> BotView.mistakes(training.mistakes(user));
            case "slot" -> {
                if (parts.length != 2 || !parts[1].matches("[0-9]{1,2}(\\.[12])?"))
                    throw new IllegalArgumentException("Выбери номер через /menu.");
                if (parts[1].equals("16") && !programs.available())
                    yield BotView.message(
                            "Проверка Python сейчас выключена. Выбери другой номер через /menu.");
                yield card(training.next(user, parts[1]), "");
            }
            case "retry" -> card(training.repeat(user, id(parts)), "");
            case "hint" -> {
                var s = training.hintOrSolution(user, id(parts), false);
                yield card(s, "Подсказка: " + s.getTask().getHint() + "\n\n");
            }
            case "show" ->
                    BotView.completed(
                            training.hintOrSolution(user, id(parts), true).getTask(),
                            "Решение открыто. Задача доступна в разделе «Мои ошибки».");
            case "assets" -> {
                var session = training.requireActive(user, id(parts));
                for (String material : training.materials(session.getTask().getId()))
                    api.sendMaterial(user, material);
                yield null;
            }
            default -> BotView.menu();
        };
    }

    private long id(String[] parts) {
        if (parts.length != 2 || !parts[1].matches("[0-9]{1,18}"))
            throw new IllegalArgumentException("Открой новую карточку через /menu.");
        return Long.parseLong(parts[1]);
    }

    private BotView submit(long user, long update, String text, JsonNode doc)
            throws IOException, InterruptedException {
        var previous = training.previous(update);
        if (previous.isPresent()) return result(previous.get());
        var active = training.active(user);
        if (active.isEmpty()) return BotView.menu();
        var session = active.get();
        Task t = session.getTask();
        Submission answer;
        if (t.getType().acceptsText()) {
            if (text.isBlank()) return BotView.message("Для этой задачи пришли текстовый ответ.");
            answer = Submission.text(text);
        } else {
            if (doc.isMissingNode()) return BotView.message("Прикрепи работу как файл через 📎.");
            String name = doc.path("file_name").asString("").toLowerCase(Locale.ROOT);
            var extensions =
                    switch (t.getType()) {
                        case ROBOT -> List.of(".kum", ".txt");
                        case PYTHON -> List.of(".py");
                        default -> List.of("." + t.getType().name().toLowerCase(Locale.ROOT));
                    };
            if (extensions.stream().noneMatch(name::endsWith))
                return BotView.message("Ожидается файл " + String.join(" или ", extensions) + ".");
            if (doc.path("file_size").asLong(0) > TelegramApi.FILE_LIMIT)
                return BotView.message("Файл больше 6 МиБ.");
            answer = Submission.file(name, api.download(doc.path("file_id").asString()));
        }
        var checker =
                checkers.stream().filter(c -> c.supports(t.getType())).findFirst().orElseThrow();
        var report = checker.check(t, answer);
        String key = answer.bytes() == null ? null : submissions.save(update, answer.bytes());
        return result(training.finish(user, session.getId(), update, answer.text(), key, report));
    }

    private BotView result(Attempt attempt) {
        var s = attempt.getSession();
        if (attempt.isCorrect()) return BotView.completed(s.getTask(), attempt.getFeedback());
        return card(s, attempt.getFeedback() + "\n\n");
    }

    private BotView card(TrainingSession s, String prefix) {
        return BotView.card(s, !training.materials(s.getTask().getId()).isEmpty(), prefix);
    }
}
