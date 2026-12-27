package cz.kso.fabric.storage.api;

import io.restassured.response.Response;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.ContentDisposition;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipFile;

class DirectoryDownloadApiTests extends ApiTestBase {

    private static final Path TEMP_DISK = createTempDisk();
    private static final String CLEANUP_CRON = "0 15 6 * * *";
    @TempDir
    Path downloads;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private ApplicationContext context;

    private static Path createTempDisk() {
        try {
            var path = Files.createTempDirectory("storage-directory-download-tests-");
            path.toFile().deleteOnExit();
            return path;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void tempProperties(DynamicPropertyRegistry registry) {
        registry.add("cz.kso.fabric.storage.temp-disc-root", TEMP_DISK::toString);
        registry.add("cz.kso.fabric.storage.temp-cleanup-cron", () -> CLEANUP_CRON);
    }

    @BeforeEach
    void cleanTempDisk() throws IOException {
        try (var paths = Files.walk(TEMP_DISK)) {
            for (var path : paths.sorted(Comparator.reverseOrder()).toList()) {
                if (!path.equals(TEMP_DISK)) {
                    Files.delete(path);
                }
            }
        }
    }

    @Test
    void downloadDirectory_DefaultNaming_PreservesNamesAndHierarchy() throws Exception {
        verifyDirectoryTree(null);
    }

    @Test
    void downloadDirectory_UseIdsFalse_PreservesNamesAndHierarchy() throws Exception {
        verifyDirectoryTree(false);
    }

    @Test
    void downloadDirectory_UseIdsTrue_PreservesUuidPathsAndHierarchy() throws Exception {
        verifyDirectoryTree(true);
    }

    @Test
    void downloadDirectory_EmptyDirectory_ReturnsValidEmptyZip() throws Exception {
        var id = dir("empty", null);

        assertZip(download(id, null), "empty.zip", Map.of(), Set.of());
        assertTempDiskEmpty();
    }

    @Test
    void downloadDirectory_UnknownId_ReturnsNotFound() throws Exception {
        error(404, download(unknown(), null));
        assertTempDiskEmpty();
    }

    @Test
    void downloadDirectory_FileId_ReturnsNotFound() throws Exception {
        var id = file("wrong.bin", null, new byte[]{1});

        error(404, download(id, null));
        assertTempDiskEmpty();
    }

    @Test
    void downloadDirectory_InvalidUseIds_ReturnsBadRequest() {
        var id = dir("collection", null);
        status(400, api().queryParam("useIds", "invalid")
                .get("/directories/" + id + "/content"));
    }

    @Test
    void downloadDirectory_MissingBinary_ReturnsErrorAndRemovesTempArchive() throws Exception {
        var root = dir("collection", null);
        var present = file("present.bin", root, new byte[]{1});
        var missing = file("missing.bin", root, new byte[]{2});
        Files.delete(DISK.resolve(missing));

        status(500, download(root, null));

        assertTempDiskEmpty();
        Assertions.assertArrayEquals(new byte[]{1}, Files.readAllBytes(DISK.resolve(present)));
    }

    @Test
    void downloadDirectory_UnsafeLogicalName_ReturnsConflict() throws Exception {
        var root = dir("collection", null);
        var child = file("safe.bin", root, new byte[]{1});

        // Simulate an existing unsafe stored name, even if future API validation rejects it.
        jdbcTemplate.update("UPDATE item SET name = ? WHERE id = ?", "../escape.bin", UUID.fromString(child));

        status(409, download(root, false));
        assertTempDiskEmpty();
    }

    @Test
    void downloadDirectory_UnsafeLogicalNameWithUseIdsTrue_UsesOnlyUuid() throws Exception {
        var root = dir("collection", null);
        var child = file("safe.bin", root, new byte[]{1});

        jdbcTemplate.update("UPDATE item SET name = ? WHERE id = ?", "../escape.bin", UUID.fromString(child));

        assertZip(download(root, true), "collection.zip",
                  Map.of(child, new byte[]{1}), Set.of());
        assertTempDiskEmpty();
    }

    @Test
    void temporaryFileCleanupTask_ApplicationContext_UsesConfiguredCron() {
        var registered = context.getBeansOfType(ScheduledTaskHolder.class)
                .values().stream()
                .flatMap(holder -> holder.getScheduledTasks().stream())
                .map(ScheduledTask::getTask)
                .anyMatch(task -> task instanceof CronTask cronTask
                        && CLEANUP_CRON.equals(cronTask.getExpression()));

        Assertions.assertTrue(
                registered,
                "Temporary file cleanup must be scheduled using the configured cron"
        );
    }

    private Response download(String id, Boolean useIds) {
        var request = api();
        if (useIds != null) {
            request.queryParam("useIds", useIds);
        }
        return request.get("/directories/" + id + "/content");
    }

    private void verifyDirectoryTree(Boolean useIds) throws Exception {
        var root = dir("collection", null);
        var subName = "Pražské mince";
        var sub = status(201, api().contentType("application/json; charset=UTF-8")
                .body("{\"name\":\"" + subName + "\",\"parentId\":\"" + root + "\"}")
                .post("/directories")).jsonPath().getString("id");
        var nested = dir("nested", sub);
        var empty = dir("empty", sub);
        byte[] rootBytes = {0, 1, -1, 42};
        byte[] nestedBytes = {3, 0, -5, 6};
        // The same filename in two directories must not cause a collision.
        var rootFile = file("photo.bin", root, rootBytes);
        var nestedFile = file("photo.bin", nested, nestedBytes);
        file("unrelated.bin", null, new byte[]{99});

        boolean byId = Boolean.TRUE.equals(useIds);
        var subPath = (byId ? sub : subName) + "/";
        var nestedPath = subPath + (byId ? nested : "nested") + "/";
        var emptyPath = subPath + (byId ? empty : "empty") + "/";
        var rootEntry = byId ? rootFile : "photo.bin";
        var nestedEntry = nestedPath + (byId ? nestedFile : "photo.bin");

        assertZip(download(root, useIds), "collection.zip",
                  Map.of(rootEntry, rootBytes, nestedEntry, nestedBytes),
                  Set.of(subPath, nestedPath, emptyPath));

        assertTempDiskEmpty();
        Assertions.assertArrayEquals(rootBytes, Files.readAllBytes(DISK.resolve(rootFile)));
        Assertions.assertArrayEquals(nestedBytes, Files.readAllBytes(DISK.resolve(nestedFile)));
    }

    private void assertZip(Response response,
                           String filename,
                           Map<String, byte[]> expectedFiles,
                           Set<String> expectedDirectories) throws Exception {

        var archive = status(200, response).asByteArray();
        Assertions.assertEquals("application/zip", response.header("Content-Type"));
        Assertions.assertEquals(String.valueOf(archive.length), response.header("Content-Length"));
        Assertions.assertEquals("sha-256=:" + Base64.getEncoder().encodeToString(digest(archive)) + ":",
                                response.header("Content-Digest"));

        var disposition = ContentDisposition.parse(response.header("Content-Disposition"));
        Assertions.assertEquals("attachment", disposition.getType());
        Assertions.assertEquals(filename, disposition.getFilename());

        var downloaded = Files.createTempFile(downloads, "archive-", ".zip");
        Files.write(downloaded, archive);

        var actualFiles = new HashSet<String>();
        var actualDirectories = new HashSet<String>();

        // ZipFile requires a complete ZIP central directory, unlike ZipInputStream.
        // This detects archives whose Content-Length was captured before ZIP finalization.
        try (var zip = new ZipFile(downloaded.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                var name = entry.getName();

                if (entry.isDirectory()) {
                    Assertions.assertTrue(actualDirectories.add(name), "Duplicate directory: " + name);
                } else {
                    Assertions.assertTrue(actualFiles.add(name), "Duplicate file: " + name);
                    Assertions.assertTrue(expectedFiles.containsKey(name), "Unexpected file: " + name);
                    try (var input = zip.getInputStream(entry)) {
                        Assertions.assertArrayEquals(expectedFiles.get(name), input.readAllBytes(), name);
                    }
                }
            }
        }

        Assertions.assertEquals(expectedFiles.keySet(), actualFiles);
        Assertions.assertEquals(expectedDirectories, actualDirectories);
    }

    private void assertTempDiskEmpty() throws IOException, InterruptedException {
        // HTTP reading can finish just before the server enters afterCompletion().
        var deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (true) {
            try (var paths = Files.list(TEMP_DISK)) {
                if (paths.findAny().isEmpty()) {
                    return;
                }
            }

            if (System.nanoTime() >= deadline) {
                try (var paths = Files.list(TEMP_DISK)) {
                    Assertions.fail("Temporary files remaining: " + paths.toList());
                }
            }

            Thread.sleep(25);
        }
    }
}
