package by.danefka.tgg_bot_for_oop.validation.program;

import by.danefka.tgg_bot_for_oop.model.*;
import by.danefka.tgg_bot_for_oop.validation.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

@Component
public class ProgramChecker implements AnswerChecker {
    private final boolean enabled;
    private final String image;

    public ProgramChecker(
            @Value("${training.runner.enabled:false}") boolean enabled,
            @Value("${training.runner.image:python:3.13-alpine}") String image) {
        this.enabled = enabled;
        this.image = image;
    }

    public boolean available() {
        return enabled;
    }

    @Override
    public boolean supports(TaskType type) {
        return type == TaskType.PYTHON;
    }

    @Override
    public CheckResult check(Task task, Submission submission) {
        if (!enabled) throw unavailable();
        if (submission.bytes().length > 32_768)
            throw new IllegalArgumentException("Максимальный размер программы — 32 КиБ.");
        String source = new String(submission.bytes(), StandardCharsets.UTF_8);
        if (source.indexOf('\0') >= 0)
            return new CheckResult(false, "В исходном коде обнаружен нулевой символ.");
        int i = 0;
        for (Object test : (List<?>) task.getRubric().get("tests")) {
            var data = (Map<?, ?>) test;
            String input = data.get("input").toString();
            var result = run(source, input);
            i++;
            if (!result.correct())
                return new CheckResult(false, "Тест " + i + ". " + result.feedback());
            String wanted = data.get("output").toString();
            if (!result.feedback().strip().equals(wanted))
                return new CheckResult(
                        false,
                        "Тест "
                                + i
                                + ". Ввод:\n"
                                + input.strip()
                                + "\nОжидалось: "
                                + wanted
                                + "\nПолучено: "
                                + preview(result.feedback()));
        }
        return new CheckResult(true, "Пройдены все тесты.");
    }

    private static String preview(String s) {
        return s.isBlank() ? "(пусто)" : s.strip().substring(0, Math.min(200, s.strip().length()));
    }

    private static IllegalArgumentException unavailable() {
        return new IllegalArgumentException(
                "Среда Python сейчас недоступна. Попытка не засчитана.");
    }

    private record Output(byte[] bytes, boolean truncated) {}

    private static Output drain(InputStream stream) throws IOException {
        byte[] prefix = stream.readNBytes(8193);
        if (prefix.length > 8192) stream.transferTo(OutputStream.nullOutputStream());
        return new Output(prefix, prefix.length > 8192);
    }

    private CheckResult run(String source, String input) {
        String name = "oge-" + UUID.randomUUID();
        Process process = null;
        try (var io = Executors.newVirtualThreadPerTaskExecutor()) {
            var cmd =
                    new ProcessBuilder(
                            "docker",
                            "run",
                            "--pull=never",
                            "--rm",
                            "--name",
                            name,
                            "--network=none",
                            "--read-only",
                            "--cap-drop=ALL",
                            "--security-opt=no-new-privileges",
                            "--user=65534:65534",
                            "--pids-limit=24",
                            "--memory=64m",
                            "--memory-swap=64m",
                            "--cpus=0.5",
                            "--ulimit",
                            "nofile=64:64",
                            "--log-driver=none",
                            "-i",
                            image,
                            "python3",
                            "-IB",
                            "-c",
                            source);
            process = cmd.start();
            Process child = process;
            var stdout = io.submit(() -> drain(child.getInputStream()));
            var stderr = io.submit(() -> drain(child.getErrorStream()));
            try {
                try (var stdin = child.getOutputStream()) {
                    stdin.write(input.getBytes(StandardCharsets.UTF_8));
                }
                if (!child.waitFor(5, TimeUnit.SECONDS))
                    return new CheckResult(false, "Превышено время выполнения.");
                if (child.exitValue() >= 125 && child.exitValue() <= 127) throw unavailable();
                var output = stdout.get();
                if (output.truncated())
                    return new CheckResult(false, "Превышен допустимый объём вывода.");
                if (child.exitValue() != 0) {
                    String error = new String(stderr.get().bytes(), StandardCharsets.UTF_8).strip();
                    return new CheckResult(
                            false,
                            "Ошибка выполнения: "
                                    + preview(
                                            error.lines()
                                                    .reduce((a, b) -> b)
                                                    .orElse("процесс завершён")));
                }
                return new CheckResult(true, new String(output.bytes(), StandardCharsets.UTF_8));
            } finally {
                if (child.isAlive()) {
                    child.destroyForcibly();
                    var cleanup =
                            new ProcessBuilder("docker", "rm", "-f", name)
                                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                                    .start();
                    if (!cleanup.waitFor(3, TimeUnit.SECONDS)) cleanup.destroyForcibly();
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException | ExecutionException e) {
            throw unavailable();
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
        }
    }
}
