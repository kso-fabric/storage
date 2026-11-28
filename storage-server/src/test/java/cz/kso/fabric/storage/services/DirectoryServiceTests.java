package cz.kso.fabric.storage.services;

import cz.kso.fabric.storage.api.model.ItemType;
import cz.kso.fabric.storage.api.model.UpdateDirectoryRequest;
import cz.kso.fabric.storage.exceptions.BadRequestException;
import cz.kso.fabric.storage.exceptions.ConflictException;
import cz.kso.fabric.storage.exceptions.NotFoundException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.openapitools.jackson.nullable.JsonNullable;

import java.util.ArrayList;
import java.util.UUID;

public class DirectoryServiceTests extends StorageServiceTestBase {

    @Test
    void createDirectory_Root_PersistsDirectory() throws Exception {
        var id = dir("a", null);
        var dto = directories.getDirectory(id);
        Assertions.assertEquals(ItemType.DIRECTORY, dto.getType());
        Assertions.assertNull(dto.getParentId());
        Assertions.assertNull(dto.getChecksum());
        Assertions.assertNull(dto.getContentType());
        size(id, 0);
    }

    @Test
    void createDirectory_Child_PersistsParent() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        Assertions.assertEquals(a, directories.getDirectory(b).getParentId());
    }

    @Test
    void createDirectory_UnknownParent_Rejects() throws Exception {
        Assertions.assertThrows(NotFoundException.class, () -> dir("a", UUID.randomUUID()));
    }

    @Test
    void createDirectory_FileParent_Rejects() throws Exception {
        var a = file("a", null, 1);
        Assertions.assertThrows(NotFoundException.class, () -> dir("b", a));
    }

    @Test
    void createDirectory_DuplicateName_Rejects() throws Exception {
        dir("a", null);
        Assertions.assertThrows(ConflictException.class, () -> dir("a", null));
    }

    @Test
    void createDirectory_FileNameCollision_Rejects() throws Exception {
        file("a", null, 1);
        Assertions.assertThrows(ConflictException.class, () -> dir("a", null));
    }

    @Test
    void createDirectory_SameNameDifferentParents_Accepts() throws Exception {
        var a = dir("a", null);
        var b = dir("b", null);
        Assertions.assertNotEquals(dir("x", a), dir("x", b));
    }

    @Test
    void getDirectory_FileId_Rejects() throws Exception {
        var a = file("a", null, 1);
        Assertions.assertThrows(NotFoundException.class, () -> directories.getDirectory(a));
    }

    @Test
    void getDirectory_UnknownId_Rejects() throws Exception {
        Assertions.assertThrows(NotFoundException.class, () -> directories.getDirectory(UUID.randomUUID()));
    }

    @Test
    void updateDirectory_SelfParent_Rejects() throws Exception {
        var a = dir("a", null);
        Assertions.assertThrows(ConflictException.class, () -> moveDirectory(a, a));
    }

    @Test
    void updateDirectory_DescendantParent_Rejects() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        var c = dir("c", b);
        file("x", c, 5);
        Assertions.assertThrows(ConflictException.class, () -> moveDirectory(a, c));
        Assertions.assertNull(directories.getDirectory(a).getParentId());
        size(a, 5);
    }

    @Test
    void updateDirectory_FileParent_Rejects() throws Exception {
        var a = dir("a", null);
        var b = file("b", null, 1);
        Assertions.assertThrows(NotFoundException.class, () -> moveDirectory(a, b));
    }

    @Test
    void updateDirectory_UnknownParent_Rejects() throws Exception {
        var a = dir("a", null);
        Assertions.assertThrows(NotFoundException.class, () -> moveDirectory(a, UUID.randomUUID()));
    }

    @Test
    void updateDirectory_RenameCollision_Rejects() throws Exception {
        var a = dir("a", null);
        file("b", null, 1);
        var r = new UpdateDirectoryRequest();
        r.setName(JsonNullable.of("b"));
        Assertions.assertThrows(ConflictException.class, () -> directories.updateDirectory(a, r));
        Assertions.assertEquals("a", directories.getDirectory(a).getName());
    }

    @Test
    void updateDirectory_MoveAndRename_AcceptsFinalCombination() throws Exception {
        var a = dir("a", null);
        var b = dir("b", null);
        var x = dir("x", a);
        dir("x", b);
        var r = new UpdateDirectoryRequest();
        r.setName(JsonNullable.of("y"));
        r.setParentId(JsonNullable.of(b));
        directories.updateDirectory(x, r);
        Assertions.assertEquals(b, directories.getDirectory(x).getParentId());
        Assertions.assertEquals("y", directories.getDirectory(x).getName());
    }

    @Test
    void deleteDirectory_Empty_RemovesDirectory() throws Exception {
        var a = dir("a", null);
        directories.deleteDirectory(a, false);
        absent(a);
    }

    @Test
    void deleteDirectory_NonEmptyWithoutRecursive_Rejects() throws Exception {
        var a = dir("a", null);
        var x = file("x", a, 3);
        Assertions.assertThrows(ConflictException.class, () -> directories.deleteDirectory(a, false));
        Assertions.assertTrue(repository.existsById(x));
        size(a, 3);
    }

    @Test
    void deleteDirectory_ChildDirectoryWithoutRecursive_Rejects() throws Exception {
        var a = dir("a", null);
        dir("b", a);
        Assertions.assertThrows(ConflictException.class, () -> directories.deleteDirectory(a, false));
    }

    @Test
    void deleteDirectory_Root_Rejects() throws Exception {
        Assertions.assertThrows(BadRequestException.class, () -> directories.deleteDirectory(null, true));
    }

    @Test
    void deleteDirectory_UnknownId_Rejects() throws Exception {
        Assertions.assertThrows(NotFoundException.class, () -> directories.deleteDirectory(UUID.randomUUID(), true));
    }

    @Test
    void deleteDirectory_FileId_Rejects() throws Exception {
        var a = file("a", null, 1);
        Assertions.assertThrows(NotFoundException.class, () -> directories.deleteDirectory(a, true));
    }

    @Test
    void deleteDirectory_MultiplePagesOfFiles_RemovesAll() throws Exception {
        var a = dir("a", null);
        var ids = new ArrayList<UUID>();
        for (int i = 0; i < 105; i++) ids.add(file("f" + i, a, 1));
        directories.deleteDirectory(a, true);
        for (var id : ids) absent(id);
        absent(a);
    }

    @Test
    void deleteDirectory_MultiplePagesOfDirectories_RemovesAll() throws Exception {
        var a = dir("a", null);
        var ids = new ArrayList<UUID>();
        for (int i = 0; i < 105; i++) ids.add(dir("d" + i, a));
        directories.deleteDirectory(a, true);
        for (var id : ids) absent(id);
        absent(a);
    }
}
