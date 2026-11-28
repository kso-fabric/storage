package cz.kso.fabric.storage.services;

import cz.kso.fabric.storage.api.model.UpdateFileRequest;
import cz.kso.fabric.storage.exceptions.BadRequestException;
import cz.kso.fabric.storage.exceptions.NotFoundException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.openapitools.jackson.nullable.JsonNullable;

import java.util.UUID;

public class DirectorySizeTests extends StorageServiceTestBase {

    @Test
    void uploadFile_NestedDirectory_IncrementsAllAncestors() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        var c = dir("c", b);
        var sibling = dir("s", a);
        file("x", c, 7);
        file("y", b, 3);
        size(a, 10);
        size(b, 10);
        size(c, 7);
        size(sibling, 0);
    }

    @Test
    void deleteFile_NestedDirectory_DecrementsAllAncestors() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        var x = file("x", b, 7);
        file("y", a, 3);
        files.deleteFile(x);
        size(a, 3);
        size(b, 0);
    }

    @Test
    void updateFileContent_GrowingAndShrinking_PropagatesDelta() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        var x = file("x", b, 5);
        replace(x, 12);
        size(a, 12);
        size(b, 12);
        replace(x, 2);
        size(a, 2);
        size(b, 2);
        replace(x, 0);
        size(a, 0);
        size(b, 0);
    }

    @Test
    void updateFile_MoveBetweenSiblings_PreservesCommonAncestor() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        var c = dir("c", a);
        var x = file("x", b, 7);
        moveFile(x, c);
        size(a, 7);
        size(b, 0);
        size(c, 7);
    }

    @Test
    void updateFile_MoveToAndFromRoot_UpdatesAncestors() throws Exception {
        var a = dir("a", null);
        var x = file("x", null, 7);
        moveFile(x, a);
        size(a, 7);
        moveFile(x, null);
        size(a, 0);
        Assertions.assertNull(files.getFile(x).getParentId());
    }

    @Test
    void updateDirectory_MoveSubtree_TransfersFullSize() throws Exception {
        var a = dir("a", null);
        var b = dir("b", null);
        var c = dir("c", a);
        var d = dir("d", c);
        file("x", d, 7);
        file("y", c, 3);
        moveDirectory(c, b);
        size(a, 0);
        size(b, 10);
        size(c, 10);
        size(d, 7);
    }

    @Test
    void updateDirectory_MoveToAndFromRoot_TransfersFullSize() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        file("x", b, 7);
        moveDirectory(b, null);
        size(a, 0);
        size(b, 7);
        moveDirectory(b, a);
        size(a, 7);
    }

    @Test
    void deleteDirectory_NestedSubtree_SubtractsExactlyOnce() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        var c = dir("c", b);
        var s = dir("s", a);
        var x = file("x", b, 3);
        var y = file("y", c, 7);
        var z = file("z", s, 2);
        directories.deleteDirectory(b, true);
        size(a, 2);
        size(s, 2);
        absent(b);
        absent(c);
        absent(x);
        absent(y);
        Assertions.assertTrue(repository.existsById(z));
    }

    @Test
    void updateDirectorySize_Rollback_RestoresAllAncestors() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        transactions.executeWithoutResult(status -> {
            items.updateDirectorySize(b, 7);
            status.setRollbackOnly();
        });
        size(a, 0);
        size(b, 0);
    }

    @Test
    void updateDirectorySize_UnknownDirectory_Rejects() throws Exception {
        Assertions.assertThrows(NotFoundException.class, () -> items.updateDirectorySize(UUID.randomUUID(), 1));
    }

    @Test
    void updateDirectorySize_FileId_Rejects() throws Exception {
        var x = file("x", null, 1);
        Assertions.assertThrows(NotFoundException.class, () -> items.updateDirectorySize(x, 1));
    }

    @Test
    void updateDirectorySize_RootAndZeroDelta_DoesNothing() throws Exception {
        Assertions.assertDoesNotThrow(() -> items.updateDirectorySize(null, 5));
        Assertions.assertDoesNotThrow(() -> items.updateDirectorySize(UUID.randomUUID(), 0));
    }

    @Test
    void updateFile_InvalidMetadataAfterMove_RollsBackSizes() throws Exception {
        var a = dir("a", null);
        var b = dir("b", null);
        var x = file("x", a, 7);
        var r = new UpdateFileRequest();
        r.setParentId(JsonNullable.of(b));
        r.setAdditionalData(JsonNullable.of(null));
        Assertions.assertThrows(BadRequestException.class, () -> files.updateFile(x, r));
        size(a, 7);
        size(b, 0);
        Assertions.assertEquals(a, files.getFile(x).getParentId());
    }
}
