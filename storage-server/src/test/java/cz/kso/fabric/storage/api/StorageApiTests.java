package cz.kso.fabric.storage.api;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.List;

class StorageApiTests extends ApiTestBase {

    @Test
    void getStorageInfo_ManagedFiles_ReturnsLogicalBytes() throws Exception {
        var a = dir("a", null);
        file("x", a, new byte[]{1, 2, 3});
        var j = status(200, get("/storage")).jsonPath();
        Assertions.assertEquals(3L, j.getLong("managedBytes"));
        for (var key : List.of("usedBytes", "usableBytes", "unallocatedBytes", "totalBytes")) {
            Assertions.assertNotNull(j.get(key));
            Assertions.assertTrue(j.getLong(key) >= 0);
        }
    }

    @Test
    void getStorageIntegrity_Empty_ReturnsCorrectCounts() throws Exception {
        var j = status(200, get("/storage/integrity")).jsonPath();
        Assertions.assertEquals(0L, j.getLong("databaseFiles"));
        Assertions.assertEquals(0L, j.getLong("diskFiles"));
        Assertions.assertEquals(0L, j.getLong("missingFiles"));
        Assertions.assertEquals(0L, j.getLong("orphanedFiles"));
        Assertions.assertEquals(0L, j.getLong("sizeMismatches"));
        Assertions.assertEquals(0L, j.getLong("databaseBytes"));
        Assertions.assertEquals(0L, j.getLong("diskBytes"));
    }

    @Test
    void getStorageIntegrity_Healthy_ReturnsCorrectCounts() throws Exception {
        file("x", null, new byte[]{1, 2});
        var j = status(200, get("/storage/integrity")).jsonPath();
        Assertions.assertEquals(1L, j.getLong("databaseFiles"));
        Assertions.assertEquals(1L, j.getLong("diskFiles"));
        Assertions.assertEquals(0L, j.getLong("missingFiles"));
        Assertions.assertEquals(0L, j.getLong("orphanedFiles"));
        Assertions.assertEquals(0L, j.getLong("sizeMismatches"));
        Assertions.assertEquals(2L, j.getLong("databaseBytes"));
        Assertions.assertEquals(2L, j.getLong("diskBytes"));
    }

    @Test
    void getStorageIntegrity_Missing_ReturnsCorrectCounts() throws Exception {
        var id = file("x", null, new byte[]{1, 2});
        Files.delete(DISK.resolve(id));
        var j = status(200, get("/storage/integrity")).jsonPath();
        Assertions.assertEquals(1L, j.getLong("databaseFiles"));
        Assertions.assertEquals(0L, j.getLong("diskFiles"));
        Assertions.assertEquals(1L, j.getLong("missingFiles"));
        Assertions.assertEquals(0L, j.getLong("orphanedFiles"));
        Assertions.assertEquals(0L, j.getLong("sizeMismatches"));
        Assertions.assertEquals(2L, j.getLong("databaseBytes"));
        Assertions.assertEquals(0L, j.getLong("diskBytes"));
    }

    @Test
    void getStorageIntegrity_Orphan_ReturnsCorrectCounts() throws Exception {
        Files.write(DISK.resolve(unknown()), new byte[]{1, 2});
        var j = status(200, get("/storage/integrity")).jsonPath();
        Assertions.assertEquals(0L, j.getLong("databaseFiles"));
        Assertions.assertEquals(1L, j.getLong("diskFiles"));
        Assertions.assertEquals(0L, j.getLong("missingFiles"));
        Assertions.assertEquals(1L, j.getLong("orphanedFiles"));
        Assertions.assertEquals(0L, j.getLong("sizeMismatches"));
        Assertions.assertEquals(0L, j.getLong("databaseBytes"));
        Assertions.assertEquals(2L, j.getLong("diskBytes"));
    }

    @Test
    void getStorageIntegrity_SizeMismatch_ReturnsCorrectCounts() throws Exception {
        var id = file("x", null, new byte[]{1, 2});
        Files.write(DISK.resolve(id), new byte[]{1});
        var j = status(200, get("/storage/integrity")).jsonPath();
        Assertions.assertEquals(1L, j.getLong("databaseFiles"));
        Assertions.assertEquals(1L, j.getLong("diskFiles"));
        Assertions.assertEquals(0L, j.getLong("missingFiles"));
        Assertions.assertEquals(0L, j.getLong("orphanedFiles"));
        Assertions.assertEquals(1L, j.getLong("sizeMismatches"));
        Assertions.assertEquals(2L, j.getLong("databaseBytes"));
        Assertions.assertEquals(1L, j.getLong("diskBytes"));
    }
}
