package cz.kso.fabric.storage.tasks;

import cz.kso.fabric.storage.config.StorageProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class TemporaryFileCleanupTask {

    private final StorageProperties storageProperties;

    @Scheduled(cron = "${cz.kso.fabric.storage.temp-cleanup-cron:0 0 6 * * *}")
    public void cleanup() throws IOException {
        var root = Path.of(storageProperties.getTempDiscRoot());
        var threshold = Instant.now().minus(storageProperties.getTempRetention());

        try (var files = Files.list(root)) {
            for (var file : files.toList()) {
                if (!Files.isRegularFile(file)) {
                    continue;
                }

                try {
                    if (Files.getLastModifiedTime(file)
                            .toInstant()
                            .isBefore(threshold)) {
                        Files.deleteIfExists(file);
                        log.info("Deleted temporary file: {}", file);
                    }
                } catch (IOException e) {
                    log.error("Cannot delete temporary file: {}", file, e);
                }
            }
        }
    }
}
