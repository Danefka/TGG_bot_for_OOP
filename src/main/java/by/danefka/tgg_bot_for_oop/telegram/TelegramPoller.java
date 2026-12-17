package by.danefka.tgg_bot_for_oop.telegram;

import jakarta.annotation.PreDestroy;

import lombok.RequiredArgsConstructor;

import org.slf4j.*;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class TelegramPoller implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(TelegramPoller.class);
    private final TelegramApi api;
    private final TrainingController controller;
    private final JdbcTemplate jdbc;
    private Thread worker;

    @Override
    public void run(ApplicationArguments ignored) {
        if (api.configured())
            worker = Thread.ofPlatform().name("telegram-updates").start(this::poll);
        else log.info("Telegram polling disabled until TELEGRAM_BOT_TOKEN is configured");
    }

    private void poll() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                long offset =
                        jdbc.queryForObject(
                                "select next_update from bot_cursor where id=1", Long.class);
                for (var update : api.updates(offset)) {
                    try {
                        controller.handle(update);
                    } catch (TelegramApi.ApiError e) {
                        if (e.code != 403 && e.code != 400) throw e;
                        log.warn("Telegram rejected a reply (HTTP {})", e.code);
                    }
                    jdbc.update(
                            "update bot_cursor set next_update=? where id=1",
                            update.path("update_id").asLong() + 1);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                // HTTP exceptions may include the bot token in their URL.
                log.warn(
                        "Update processing failed ({}), retrying in 3 s",
                        e.getClass().getSimpleName());
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException end) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    @PreDestroy
    void stop() {
        if (worker != null) worker.interrupt();
    }
}
