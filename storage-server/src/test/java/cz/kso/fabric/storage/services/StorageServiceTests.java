package cz.kso.fabric.storage.services;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.UUID;

public class StorageServiceTests extends StorageServiceTestBase {

    @Test
    void getStorageInfo_NestedFiles_CountsOnlyPhysicalFileSizes() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        file("x", b, 7);
        file("y", null, 3);
        var r = storage.getStorageInfo();
        Assertions.assertEquals(10L, r.getManagedBytes().longValue());
        Assertions.assertTrue(r.getTotalBytes() > 0);
        Assertions.assertTrue(r.getUsableBytes() <= r.getUnallocatedBytes());
    }

    @Test
    void getStorageIntegrity_HealthyStorage_ReportsNoErrors() throws Exception {
        var a = dir("a", null);
        file("x", a, 7);
        var r = storage.getStorageIntegrity();
        Assertions.assertEquals(1L, r.getDatabaseFiles().longValue());
        Assertions.assertEquals(1L, r.getDiskFiles().longValue());
        Assertions.assertEquals(7L, r.getDatabaseBytes().longValue());
        Assertions.assertEquals(7L, r.getDiskBytes().longValue());
        Assertions.assertEquals(0L, r.getMissingFiles().longValue());
        Assertions.assertEquals(0L, r.getOrphanedFiles().longValue());
        Assertions.assertEquals(0L, r.getSizeMismatches().longValue());
    }

    @Test
    void getStorageIntegrity_MissingFile_ReportsMissing() throws Exception {
        var x = file("x", null, 3);
        Files.delete(disk.resolve(x.toString()));
        Assertions.assertEquals(1L, storage.getStorageIntegrity().getMissingFiles().longValue());
    }

    @Test
    void getStorageIntegrity_OrphanAndInvalidName_ReportsBoth() throws Exception {
        Files.write(disk.resolve(UUID.randomUUID().toString()), new byte[2]);
        Files.write(disk.resolve("invalid"), new byte[3]);
        var r = storage.getStorageIntegrity();
        Assertions.assertEquals(2L, r.getOrphanedFiles().longValue());
        Assertions.assertEquals(5L, r.getDiskBytes().longValue());
    }

    @Test
    void getStorageIntegrity_SizeMismatch_ReportsMismatch() throws Exception {
        var x = file("x", null, 3);
        Files.write(disk.resolve(x.toString()), new byte[5]);
        Assertions.assertEquals(1L, storage.getStorageIntegrity().getSizeMismatches().longValue());
    }

    @Test
    void hasEnoughSpace_NegativeSize_Rejects() throws Exception {
        Assertions.assertThrows(IllegalArgumentException.class, () -> storage.hasEnoughSpace(-1));
    }

    @Test
    void hasEnoughSpace_ZeroAndImpossibleSize_ReturnsExpected() throws Exception {
        Assertions.assertTrue(storage.hasEnoughSpace(0));
        Assertions.assertFalse(storage.hasEnoughSpace(Long.MAX_VALUE));
    }
}
