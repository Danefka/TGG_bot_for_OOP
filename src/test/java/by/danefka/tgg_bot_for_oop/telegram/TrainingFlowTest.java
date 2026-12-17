package by.danefka.tgg_bot_for_oop.telegram;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import by.danefka.tgg_bot_for_oop.repository.*;
import by.danefka.tgg_bot_for_oop.service.TrainingService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

import java.nio.file.*;
import java.util.*;

@SpringBootTest
@Transactional
class TrainingFlowTest {
    @TempDir static Path uploads;

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry props) {
        props.add("training.files", () -> uploads.toString());
    }

    @Autowired TrainingController controller;
    @Autowired TrainingService training;
    @Autowired AttemptRepository attempts;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean TelegramApi api;
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void nextPrefersUnseenThenLeastRecentlyOpenedTasksPerStudent() {
        jdbc.update(
                """
                insert into tasks(id,slot,topic,type,prompt,hint,solution,rubric) values
                (997,'97','Тема','SHORT','2+2?','Сложи','4',JSON '{"answers":["4"]}'),
                (996,'97','Тема','SHORT','1+1?','Сложи','2',JSON '{"answers":["2"]}')
                """);

        var first = training.next(301, "97");
        assertThat(first.getTask().getId()).isEqualTo(996L);
        assertThat(training.next(301, "97").getId()).isEqualTo(first.getId());
        training.hintOrSolution(301, first.getId(), true);

        assertThat(training.next(302, "97").getTask().getId()).isEqualTo(996L);
        for (long expectedTaskId : List.of(997L, 996L, 997L)) {
            var session = training.next(301, "97");
            assertThat(session.getTask().getId()).isEqualTo(expectedTaskId);
            training.hintOrSolution(301, session.getId(), true);
        }
    }

    @Test
    void practicePersistsRetriesAndIndependentRepetition() throws Exception {
        jdbc.update(
                """
                insert into tasks(id,slot,topic,type,prompt,hint,solution,rubric)
                values(999,'99','Тема','SHORT','2+2?','Сложи','4',JSON '{"answers":["4"]}')
                """);
        send(1, 100, "/start");
        verify(api).display(eq(100L), isNull(), argThat(v -> !v.keyboard().isEmpty()));
        click(2, 100, "slot:99");
        long session = training.active(100).orElseThrow().getId();
        send(3, 100, "3");
        send(3, 100, "3");
        assertThat(training.active(100).orElseThrow().getSubmissions()).isEqualTo(1);
        click(4, 100, "hint:" + session);
        send(5, 100, "4");
        assertThat(training.active(100)).isEmpty();
        assertThat(training.mistakes(100)).hasSize(1);
        assertThat(training.progress(100).getFirst().assisted()).isEqualTo(1);
        click(6, 100, "retry:999");
        click(7, 100, "show:" + session);
        assertThat(training.active(100)).isPresent(); // a stale button cannot reveal the new answer
        send(8, 100, "4");
        assertThat(training.mistakes(100)).isEmpty();
        assertThat(training.progress(100).getFirst().independent()).isEqualTo(1);
        assertThat(training.progress(101)).isEmpty();
        assertThat(attempts.findByUpdateId(8)).isPresent();
    }

    @Test
    void attachmentIsBoundToCurrentTaskAndSavedOnce() throws Exception {
        jdbc.update(
                """
                insert into tasks(id,slot,topic,type,prompt,hint,solution,rubric)
                values(998,'98','Робот','ROBOT','Закрась коридор','Проверь границы','Цикл',JSON '{"widths":[1,4]}')
                """);
        click(21, 202, "slot:98");
        byte[] source =
                "закрасить\nнц пока справа свободно\nвправо\nзакрасить\nкц"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(api.download("telegram-file")).thenReturn(source);
        var document =
                Map.of(
                        "file_name",
                        "решение.kum",
                        "file_id",
                        "telegram-file",
                        "file_size",
                        source.length);
        var update =
                json.valueToTree(
                        Map.of(
                                "update_id",
                                22,
                                "message",
                                Map.of(
                                        "chat",
                                        Map.of("id", 202, "type", "private"),
                                        "document",
                                        document)));
        controller.handle(update);
        controller.handle(update);
        verify(api, times(1)).download("telegram-file");
        var attempt = attempts.findByUpdateId(22).orElseThrow();
        assertThat(attempt.isCorrect()).isTrue();
        assertThat(Files.readAllBytes(uploads.resolve(attempt.getFileKey()))).isEqualTo(source);
        assertThat(training.active(202)).isEmpty();
    }

    private void send(int id, long user, String text) throws Exception {
        controller.handle(
                json.valueToTree(
                        Map.of(
                                "update_id",
                                id,
                                "message",
                                Map.of(
                                        "chat",
                                        Map.of("type", "private", "id", user),
                                        "text",
                                        text))));
    }

    private void click(int id, long user, String data) throws Exception {
        var message = Map.of("chat", Map.of("type", "private", "id", user), "message_id", 4);
        controller.handle(
                json.valueToTree(
                        Map.of(
                                "update_id",
                                id,
                                "callback_query",
                                Map.of("id", "tap", "data", data, "message", message))));
    }
}
