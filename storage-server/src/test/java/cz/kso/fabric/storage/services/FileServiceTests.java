package cz.kso.fabric.storage.services;

import cz.kso.fabric.storage.api.model.ItemType;
import cz.kso.fabric.storage.api.model.UpdateFileRequest;
import cz.kso.fabric.storage.exceptions.ChecksumMismatchException;
import cz.kso.fabric.storage.exceptions.ConflictException;
import cz.kso.fabric.storage.exceptions.InsufficientStorageException;
import cz.kso.fabric.storage.exceptions.NotFoundException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.openapitools.jackson.nullable.JsonNullable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.UUID;

public class FileServiceTests extends StorageServiceTestBase {

    @Test
    void uploadFile_RootFile_PersistsContentAndMetadata() throws Exception {
        var bytes = "hello".getBytes(StandardCharsets.UTF_8);
        var dto = upload("a.txt", null, bytes, hash(bytes), "text/plain");
        Assertions.assertEquals(ItemType.FILE, dto.getType());
        Assertions.assertNull(dto.getParentId());
        Assertions.assertEquals("a.txt", dto.getName());
        Assertions.assertEquals(5L, dto.getSize().longValue());
        Assertions.assertEquals(hash(bytes), dto.getChecksum());
        Assertions.assertEquals("text/plain", dto.getContentType());
        Assertions.assertNotNull(dto.getCreatedAt());
        Assertions.assertNotNull(dto.getUpdatedAt());
        Assertions.assertArrayEquals(bytes, Files.readAllBytes(disk.resolve(dto.getId().toString())));
        Assertions.assertEquals(dto.getChecksum(), files.getFile(dto.getId()).getChecksum());
    }

    @Test
    void uploadFile_EmptyContent_PersistsZeroBytes() throws Exception {
        var id = file("empty", null, 0);
        Assertions.assertEquals(0L, files.getFile(id).getSize().longValue());
        Assertions.assertEquals(hash(new byte[0]), files.getFile(id).getChecksum());
    }

    @Test
    void uploadFile_WrongChecksum_LeavesNoFile() throws Exception {
        Assertions.assertThrows(ChecksumMismatchException.class, () -> upload("bad", null, new byte[3], "0".repeat(64), null));
        Assertions.assertEquals(0L, repository.count());
        Assertions.assertEquals(0L, diskCount());
    }

    @Test
    void uploadFile_UnknownParent_Rejects() throws Exception {
        Assertions.assertThrows(NotFoundException.class, () -> file("a", UUID.randomUUID(), 1));
        Assertions.assertEquals(0L, diskCount());
    }

    @Test
    void uploadFile_FileParent_Rejects() throws Exception {
        var p = file("p", null, 1);
        Assertions.assertThrows(NotFoundException.class, () -> file("a", p, 1));
    }

    @Test
    void uploadFile_DuplicateFile_Rejects() throws Exception {
        file("a", null, 1);
        Assertions.assertThrows(ConflictException.class, () -> file("a", null, 2));
        Assertions.assertEquals(1L, diskCount());
    }

    @Test
    void uploadFile_DuplicateDirectory_Rejects() throws Exception {
        dir("a", null);
        Assertions.assertThrows(ConflictException.class, () -> file("a", null, 1));
    }

    @Test
    void uploadFile_InsufficientSpace_Rejects() throws Exception {
        Assertions.assertThrows(InsufficientStorageException.class, () -> files.uploadFile("a", null, null, null, Long.MAX_VALUE, new ByteArrayInputStream(new byte[0])));
    }

    @Test
    void uploadFile_ReadFailure_CleansDisk() throws Exception {
        var input = new InputStream() {
            public int read() throws IOException {
                throw new IOException("test");
            }
        };
        Assertions.assertThrows(IOException.class, () -> files.uploadFile("a", null, null, null, -1, input));
        Assertions.assertEquals(0L, diskCount());
        Assertions.assertEquals(0L, repository.count());
    }

    @Test
    void getFile_DirectoryId_Rejects() throws Exception {
        var id = dir("a", null);
        Assertions.assertThrows(NotFoundException.class, () -> files.getFile(id));
    }

    @Test
    void getFile_UnknownId_Rejects() throws Exception {
        Assertions.assertThrows(NotFoundException.class, () -> files.getFile(UUID.randomUUID()));
    }

    @Test
    void prepareDownload_ExistingFile_ReturnsContentAndDigest() throws Exception {
        var bytes = new byte[]{1, 2, 3};
        var dto = upload("a", null, bytes, null, "text/plain");
        var result = files.prepareDownload(dto.getId());
        Assertions.assertEquals("a", result.name());
        Assertions.assertEquals(3L, result.size());
        Assertions.assertEquals("text/plain", result.contentType().toString());
        Assertions.assertEquals("sha-256=:" + Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes)) + ":", result.contentDigest());
        try (var in = result.resource().getInputStream()) {
            Assertions.assertArrayEquals(bytes, in.readAllBytes());
        }
    }

    @Test
    void prepareDownload_NullMime_ReturnsOctetStream() throws Exception {
        var dto = upload("a", null, new byte[1], null, null);
        Assertions.assertEquals("application/octet-stream", files.prepareDownload(dto.getId()).contentType().toString());
    }

    @Test
    void prepareDownload_MissingDiskFile_Rejects() throws Exception {
        var id = file("a", null, 1);
        Files.delete(disk.resolve(id.toString()));
        Assertions.assertThrows(IllegalStateException.class, () -> files.prepareDownload(id));
    }

    @Test
    void updateFileContent_ValidContent_ReplacesBytesAndChecksum() throws Exception {
        var id = file("a", null, 1);
        var bytes = new byte[]{4, 5, 6};
        files.updateFileContent(id, hash(bytes), "text/plain", 3, new ByteArrayInputStream(bytes));
        Assertions.assertArrayEquals(bytes, Files.readAllBytes(disk.resolve(id.toString())));
        Assertions.assertEquals(hash(bytes), files.getFile(id).getChecksum());
        Assertions.assertEquals("text/plain", files.getFile(id).getContentType());
        Assertions.assertEquals(1L, diskCount());
    }

    @Test
    void updateFileContent_WrongChecksum_PreservesOriginal() throws Exception {
        var p = dir("p", null);
        var id = file("a", p, 2);
        var before = files.getFile(id);
        Assertions.assertThrows(ChecksumMismatchException.class, () -> files.updateFileContent(id, "0".repeat(64), null, 5, new ByteArrayInputStream(new byte[5])));
        Assertions.assertEquals(before.getChecksum(), files.getFile(id).getChecksum());
        Assertions.assertArrayEquals(new byte[2], Files.readAllBytes(disk.resolve(id.toString())));
        size(p, 2);
        Assertions.assertEquals(1L, diskCount());
    }

    @Test
    void updateFileContent_UnknownId_Rejects() throws Exception {
        Assertions.assertThrows(NotFoundException.class, () -> replace(UUID.randomUUID(), 1));
    }

    @Test
    void deleteFile_ExistingFile_RemovesDatabaseAndDisk() throws Exception {
        var id = file("a", null, 1);
        files.deleteFile(id);
        absent(id);
    }

    @Test
    void deleteFile_MissingPhysicalFile_RemovesDatabase() throws Exception {
        var id = file("a", null, 1);
        Files.delete(disk.resolve(id.toString()));
        files.deleteFile(id);
        absent(id);
    }

    @Test
    void deleteFile_DirectoryId_Rejects() throws Exception {
        var id = dir("a", null);
        Assertions.assertThrows(NotFoundException.class, () -> files.deleteFile(id));
    }

    @Test
    void deleteFile_UnknownId_Rejects() throws Exception {
        Assertions.assertThrows(NotFoundException.class, () -> files.deleteFile(UUID.randomUUID()));
    }

    @Test
    void updateFile_Rename_ChangesNameWithoutChangingDisk() throws Exception {
        var id = file("a", null, 2);
        var r = new UpdateFileRequest();
        r.setName(JsonNullable.of("b"));
        files.updateFile(id, r);
        Assertions.assertEquals("b", files.getFile(id).getName());
        Assertions.assertArrayEquals(new byte[2], Files.readAllBytes(disk.resolve(id.toString())));
    }

    @Test
    void updateFile_MoveAndRename_ValidatesFinalCombination() throws Exception {
        var a = dir("a", null);
        var b = dir("b", null);
        var id = file("x", a, 3);
        file("x", b, 2);
        var r = new UpdateFileRequest();
        r.setName(JsonNullable.of("y"));
        r.setParentId(JsonNullable.of(b));
        files.updateFile(id, r);
        Assertions.assertEquals(b, files.getFile(id).getParentId());
        Assertions.assertEquals("y", files.getFile(id).getName());
        size(a, 0);
        size(b, 5);
    }

    @Test
    void updateFile_DestinationCollision_PreservesOriginal() throws Exception {
        var a = dir("a", null);
        var b = dir("b", null);
        var id = file("x", a, 3);
        dir("x", b);
        Assertions.assertThrows(ConflictException.class, () -> moveFile(id, b));
        Assertions.assertEquals(a, files.getFile(id).getParentId());
        size(a, 3);
        size(b, 0);
    }

    @Test
    void updateFile_FileParent_Rejects() throws Exception {
        var a = file("a", null, 1);
        var b = file("b", null, 1);
        Assertions.assertThrows(NotFoundException.class, () -> moveFile(a, b));
    }

    @Test
    void updateFile_UnknownParent_Rejects() throws Exception {
        var a = file("a", null, 1);
        Assertions.assertThrows(NotFoundException.class, () -> moveFile(a, UUID.randomUUID()));
    }

    @Test
    void updateFile_SameNameAndParent_Accepts() throws Exception {
        var a = dir("a", null);
        var id = file("x", a, 3);
        var r = new UpdateFileRequest();
        r.setName(JsonNullable.of("x"));
        r.setParentId(JsonNullable.of(a));
        files.updateFile(id, r);
        size(a, 3);
    }
}
