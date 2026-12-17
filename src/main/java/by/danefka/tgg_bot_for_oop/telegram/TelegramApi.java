package by.danefka.tgg_bot_for_oop.telegram;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

@Component
class TelegramApi {
    static final int FILE_LIMIT = 6 * 1024 * 1024;
    private final String token;
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    TelegramApi(@Value("${telegram.token:}") String token) {
        this.token = token;
    }

    boolean configured() {
        return !token.isBlank();
    }

    JsonNode updates(long offset) throws IOException, InterruptedException {
        return call(
                "getUpdates",
                Map.of(
                        "offset",
                        offset,
                        "timeout",
                        25,
                        "allowed_updates",
                        List.of("message", "callback_query")));
    }

    void acknowledge(String id) throws IOException, InterruptedException {
        call("answerCallbackQuery", Map.of("callback_query_id", id));
    }

    void display(long chat, Long editId, BotView view) throws IOException, InterruptedException {
        var fields = new HashMap<String, Object>();
        fields.put("chat_id", chat);
        fields.put("text", view.text());
        fields.put("reply_markup", Map.of("inline_keyboard", view.keyboard()));
        if (editId == null) call("sendMessage", fields);
        else {
            fields.put("message_id", editId);
            try {
                call("editMessageText", fields);
            } catch (ApiError e) {
                if (e.getMessage().contains("message is not modified")) return;
                if (e.code != 400) throw e;
                fields.remove("message_id");
                call("sendMessage", fields);
            }
        }
    }

    byte[] download(String id) throws IOException, InterruptedException {
        var file = call("getFile", Map.of("file_id", id));
        if (file.path("file_size").asLong(0) > FILE_LIMIT)
            throw new IllegalArgumentException("Файл больше 6 МиБ.");
        URI url =
                URI.create(
                        "https://api.telegram.org/file/bot"
                                + token
                                + "/"
                                + file.path("file_path").asString());
        var response =
                http.send(
                        HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(25)).build(),
                        HttpResponse.BodyHandlers.ofInputStream());
        try (var in = response.body()) {
            if (response.statusCode() != 200)
                throw new IOException("Не удалось скачать файл Telegram.");
            byte[] bytes = in.readNBytes(FILE_LIMIT + 1);
            if (bytes.length > FILE_LIMIT) throw new IllegalArgumentException("Файл больше 6 МиБ.");
            return bytes;
        }
    }

    void sendMaterial(long chat, String name) throws IOException, InterruptedException {
        try (var input = TelegramApi.class.getResourceAsStream("/materials/" + name)) {
            if (input == null) throw new IOException("Отсутствует материал задания: " + name);
            String sep = "oge-" + UUID.randomUUID();
            var body = new ByteArrayOutputStream();
            body.write(
                    ("--"
                                    + sep
                                    + "\r\nContent-Disposition: form-data; name=\"chat_id\"\r\n\r\n"
                                    + chat
                                    + "\r\n--"
                                    + sep
                                    + "\r\n"
                                    + "Content-Disposition: form-data; name=\"document\";"
                                    + " filename=\""
                                    + name
                                    + "\"\r\nContent-Type: application/octet-stream\r\n\r\n")
                            .getBytes(StandardCharsets.UTF_8));
            input.transferTo(body);
            body.write(("\r\n--" + sep + "--\r\n").getBytes(StandardCharsets.US_ASCII));
            post("sendDocument", "multipart/form-data; boundary=" + sep, body.toByteArray());
        }
    }

    private JsonNode call(String method, Map<String, ?> fields)
            throws IOException, InterruptedException {
        return post(method, "application/json", json.writeValueAsBytes(fields));
    }

    private JsonNode post(String method, String type, byte[] bytes)
            throws IOException, InterruptedException {
        var req =
                HttpRequest.newBuilder(
                                URI.create("https://api.telegram.org/bot" + token + "/" + method))
                        .timeout(Duration.ofSeconds(40))
                        .header("Content-Type", type)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(bytes))
                        .build();
        var response = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
        var body = json.readTree(response.body());
        if (!body.path("ok").asBoolean(false))
            throw new ApiError(
                    response.statusCode(), body.path("description").asString("Ошибка API"));
        return body.path("result");
    }

    static class ApiError extends IOException {
        final int code;

        ApiError(int code, String message) {
            super(message);
            this.code = code;
        }
    }
}
