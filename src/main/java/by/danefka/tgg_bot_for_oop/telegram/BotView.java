package by.danefka.tgg_bot_for_oop.telegram;

import by.danefka.tgg_bot_for_oop.model.*;
import by.danefka.tgg_bot_for_oop.service.TrainingService.TopicProgress;

import java.util.*;

public record BotView(String text, List<List<Button>> keyboard) {
    public record Button(String text, String callback_data) {}

    static Button button(String text, String action) {
        return new Button(text, action);
    }

    static BotView message(String text) {
        return new BotView(text, List.of());
    }

    static BotView menu() {
        return new BotView(
                "ОГЭ по информатике\n\nЧто будем решать?",
                List.of(
                        List.of(button("Задачи 1–12", "short"), button("Практика 13–16", "files")),
                        List.of(
                                button("Мои ошибки", "mistakes"),
                                button("Мой прогресс", "stats"))));
    }

    static BotView slots(boolean files) {
        var rows = new ArrayList<List<Button>>();
        if (files) {
            for (String item :
                    List.of(
                            "13.1 Презентация",
                            "13.2 Документ",
                            "14 Таблица",
                            "15 Робот",
                            "16 Python")) {
                String slot = item.split(" ")[0];
                rows.add(List.of(button(item, "slot:" + slot)));
            }
        } else {
            String[] topics = {
                "Объём текста",
                "Декодирование",
                "Логика",
                "Кратчайший путь",
                "Исполнитель",
                "Анализ кода",
                "Адреса файлов",
                "Запросы",
                "Пути в графе",
                "Системы счисления",
                "Поиск в текстах",
                "Поиск файлов"
            };
            for (int i = 0; i < topics.length; i += 2)
                rows.add(
                        List.of(
                                button((i + 1) + ". " + topics[i], "slot:" + (i + 1)),
                                button((i + 2) + ". " + topics[i + 1], "slot:" + (i + 2))));
        }
        rows.add(List.of(button("← В меню", "menu")));
        return new BotView("Выбери номер задания", rows);
    }

    static BotView card(TrainingSession session, boolean materials, String prefix) {
        Task t = session.getTask();
        String input =
                t.getType().acceptsText()
                        ? "Пришли ответ сообщением."
                        : "Прикрепи готовый файл через 📎.";
        var rows = new ArrayList<List<Button>>();
        if (materials) rows.add(List.of(button("Скачать материалы", "assets:" + session.getId())));
        rows.add(
                List.of(
                        button("Подсказка", "hint:" + session.getId()),
                        button("Показать решение", "show:" + session.getId())));
        rows.add(List.of(button("← В меню", "menu")));
        return new BotView(prefix + t.title() + "\n\n" + t.getPrompt() + "\n\n" + input, rows);
    }

    static BotView completed(Task t, String title) {
        return new BotView(
                title + "\n\nРазбор\n" + t.getSolution(),
                List.of(
                        List.of(
                                button("Ещё по этой теме", "slot:" + t.getSlot()),
                                button("В меню", "menu"))));
    }

    static BotView mistakes(List<Task> tasks) {
        var rows = new ArrayList<List<Button>>();
        for (Task t : tasks)
            rows.add(List.of(button(t.title() + " · вариант " + t.getId(), "retry:" + t.getId())));
        rows.add(List.of(button("В меню", "menu")));
        return new BotView(
                tasks.isEmpty()
                        ? "Задач для повторения пока нет."
                        : "Выбери задачу для повторения.",
                rows);
    }

    static BotView progress(List<TopicProgress> topics) {
        StringBuilder text = new StringBuilder("Мой прогресс\n");
        if (topics.isEmpty()) text.append("\nНачни тренировку, чтобы увидеть результаты.");
        for (var p : topics)
            text.append("\n")
                    .append(p.topic())
                    .append(" — открыто ")
                    .append(p.total())
                    .append(", самостоятельно ")
                    .append(p.independent())
                    .append(", с помощью ")
                    .append(p.assisted());
        return new BotView(text.toString(), List.of(List.of(button("В меню", "menu"))));
    }
}
