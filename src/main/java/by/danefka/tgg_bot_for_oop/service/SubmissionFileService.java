package by.danefka.tgg_bot_for_oop.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.*;

@Service
public class SubmissionFileService {
    private final Path directory;

    public SubmissionFileService(@Value("${training.files:data/submissions}") String directory) {
        this.directory = Path.of(directory);
    }

    public String save(long updateId, byte[] content) throws IOException {
        Files.createDirectories(directory);
        String key = Long.toString(updateId);
        Path temporary = Files.createTempFile(directory, "submission-", ".part");
        try {
            Files.write(temporary, content);
            Files.move(
                    temporary,
                    directory.resolve(key),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            return key;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
