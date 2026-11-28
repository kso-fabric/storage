package cz.kso.fabric.storage.services;

import cz.kso.fabric.storage.api.model.*;
import cz.kso.fabric.storage.exceptions.BadRequestException;
import cz.kso.fabric.storage.exceptions.NotFoundException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.openapitools.jackson.nullable.JsonNullable;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public class ItemServiceTests extends StorageServiceTestBase {

    @Test
    void listItems_MixedRoot_ReturnsSortedItems() throws Exception {
        dir("b", null);
        file("a", null, 1);
        var r = items.listItems(null, null, 100, 0);
        Assertions.assertEquals(List.of("a", "b"), r.getItems().stream().map(ItemDTO::getName).toList());
        Assertions.assertEquals(2L, r.getTotal().longValue());
    }

    @Test
    void listItems_ChildDirectory_ExcludesOtherLevels() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        file("x", b, 1);
        Assertions.assertEquals(List.of(b), items.listItems(a, null, 100, 0).getItems().stream().map(ItemDTO::getId).toList());
    }

    @Test
    void listItems_SecondPage_ReturnsCorrectMetadata() throws Exception {
        for (int i = 0; i < 5; i++) dir("d" + i, null);
        var r = items.listItems(null, null, 2, 1);
        Assertions.assertEquals(5L, r.getTotal().longValue());
        Assertions.assertEquals(3L, r.getTotalPages().longValue());
        Assertions.assertEquals(1, r.getPage().intValue());
        Assertions.assertEquals(2, r.getLimit().intValue());
        Assertions.assertEquals(List.of("d2", "d3"), r.getItems().stream().map(ItemDTO::getName).toList());
    }

    @Test
    void listItems_BeyondLastPage_ReturnsEmpty() throws Exception {
        dir("a", null);
        var r = items.listItems(null, null, 1, 5);
        Assertions.assertTrue(r.getItems().isEmpty());
        Assertions.assertEquals(1L, r.getTotal().longValue());
    }

    @Test
    void listItems_EmptyStorage_ReturnsZeroTotals() throws Exception {
        var r = items.listItems(null, null, 100, 0);
        Assertions.assertTrue(r.getItems().isEmpty());
        Assertions.assertEquals(0L, r.getTotal().longValue());
        Assertions.assertEquals(0L, r.getTotalPages().longValue());
    }

    @Test
    void listFiles_MixedItems_ReturnsOnlyFiles() throws Exception {
        dir("a", null);
        var b = file("b", null, 1);
        Assertions.assertEquals(List.of(b), files.listFiles(null, 100, 0).getItems().stream().map(ItemDTO::getId).toList());
    }

    @Test
    void listDirectories_MixedItems_ReturnsOnlyDirectories() throws Exception {
        var a = dir("a", null);
        file("b", null, 1);
        Assertions.assertEquals(List.of(a), directories.listDirectories(null, 100, 0).getItems().stream().map(ItemDTO::getId).toList());
    }

    @Test
    void getItem_BothTypes_ReturnsCorrectType() throws Exception {
        var a = dir("a", null);
        var b = file("b", null, 1);
        Assertions.assertEquals(ItemType.DIRECTORY, items.getItem(a, null).getType());
        Assertions.assertEquals(ItemType.FILE, items.getItem(b, null).getType());
    }

    @Test
    void getItem_UnknownId_Rejects() throws Exception {
        Assertions.assertThrows(NotFoundException.class, () -> items.getItem(UUID.randomUUID(), null));
    }

    @Test
    void createItem_NullType_Rejects() throws Exception {
        Assertions.assertThrows(IllegalArgumentException.class, () -> items.createItem("a", null, null));
    }

    @Test
    void updateItem_MetadataOnly_PreservesNameAndParent() throws Exception {
        var a = dir("a", null);
        var id = file("x", a, 3);
        var m = new UpdateMetadataRequest();
        m.setDescription(JsonNullable.of("description"));
        var r = new UpdateFileRequest();
        r.setAdditionalData(JsonNullable.of(m));
        files.updateFile(id, r);
        var dto = files.getFile(id);
        Assertions.assertEquals("description", dto.getAdditionalData().getDescription());
        Assertions.assertEquals("x", dto.getName());
        Assertions.assertEquals(a, dto.getParentId());
        size(a, 3);
    }

    @Test
    void updateItem_NullDescription_ClearsDescription() throws Exception {
        var id = dir("a", null);
        var m = new UpdateMetadataRequest();
        m.setDescription(JsonNullable.of("old"));
        var r = new UpdateDirectoryRequest();
        r.setAdditionalData(JsonNullable.of(m));
        directories.updateDirectory(id, r);
        m.setDescription(JsonNullable.of(null));
        directories.updateDirectory(id, r);
        Assertions.assertNull(directories.getDirectory(id).getAdditionalData().getDescription());
    }

    @Test
    void updateItem_TagAddAndDelete_UpdatesTags() throws Exception {
        var id = dir("a", null);
        var m = new UpdateMetadataRequest();
        var t = new UpdateTagItem();
        t.setValue("astro");
        t.setAction(UpdateTagItem.ActionEnum.ADD);
        m.setTags(List.of(t));
        var r = new UpdateDirectoryRequest();
        r.setAdditionalData(JsonNullable.of(m));
        directories.updateDirectory(id, r);
        directories.updateDirectory(id, r);
        Assertions.assertEquals(Set.of("astro"), directories.getDirectory(id).getAdditionalData().getTags());
        t.setAction(UpdateTagItem.ActionEnum.DELETE);
        directories.updateDirectory(id, r);
        Assertions.assertTrue(directories.getDirectory(id).getAdditionalData().getTags().isEmpty());
    }

    @Test
    void updateItem_DuplicateTagActions_Rejects() throws Exception {
        var id = dir("a", null);
        var m = new UpdateMetadataRequest();
        var t = new UpdateTagItem();
        t.setValue("astro");
        t.setAction(UpdateTagItem.ActionEnum.ADD);
        m.setTags(List.of(t, t));
        var r = new UpdateDirectoryRequest();
        r.setAdditionalData(JsonNullable.of(m));
        Assertions.assertThrows(BadRequestException.class, () -> directories.updateDirectory(id, r));
    }
}
