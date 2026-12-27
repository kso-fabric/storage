package cz.kso.fabric.storage.tasks;

import cz.kso.fabric.storage.config.StorageProperties;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;

class TemporaryFileCleanupTaskTests {

    @TempDir
    Path temp;

    private StorageProperties properties;
    private TemporaryFileCleanupTask task;

    @BeforeEach
    void configure() {
        properties = new StorageProperties();
        properties.setTempDiscRoot(temp.toString());
        task = new TemporaryFileCleanupTask(properties);
    }

    @Test
    void cleanup_DefaultRetention_RemovesOnlyExpiredFiles() throws Exception {
        var expired = Files.createFile(temp.resolve("expired.tmp"));
        var fresh = Files.createFile(temp.resolve("fresh.tmp"));
        var directory = Files.createDirectory(temp.resolve("directory"));
        Files.setLastModifiedTime(expired, FileTime.from(Instant.now().minus(Duration.ofHours(25))));
        Files.setLastModifiedTime(fresh, FileTime.from(Instant.now().minus(Duration.ofHours(23))));
        Files.setLastModifiedTime(directory, FileTime.from(Instant.now().minus(Duration.ofDays(2))));

        task.cleanup();

        Assertions.assertFalse(Files.exists(expired));
        Assertions.assertTrue(Files.exists(fresh));
        Assertions.assertTrue(Files.isDirectory(directory));
    }

    @Test
    void cleanup_CustomRetention_UsesConfiguredDuration() throws Exception {
        properties.setTempRetention(Duration.ofHours(2));
        var expired = Files.createFile(temp.resolve("expired.tmp"));
        var fresh = Files.createFile(temp.resolve("fresh.tmp"));
        Files.setLastModifiedTime(expired, FileTime.from(Instant.now().minus(Duration.ofHours(3))));
        Files.setLastModifiedTime(fresh, FileTime.from(Instant.now().minus(Duration.ofHours(1))));

        task.cleanup();

        Assertions.assertFalse(Files.exists(expired));
        Assertions.assertTrue(Files.exists(fresh));
    }

    @Test
    void cleanup_EmptyDirectory_DoesNotThrow() {
        Assertions.assertDoesNotThrow(task::cleanup);
    }
}
