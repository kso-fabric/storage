package cz.kso.fabric.storage.api;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;

class DirectoryApiTests extends ApiTestBase {

    @Test
    void getDirectory_UnknownId_ReturnsNotFound() throws Exception {
        var url = "/directories/" + unknown();
        error(404, get(url));
    }

    @Test
    void updateDirectory_UnknownId_ReturnsNotFound() throws Exception {
        var url = "/directories/" + unknown();
        error(404, patch(url, "{\"name\":\"new\"}"));
    }

    @Test
    void deleteDirectory_UnknownId_ReturnsNotFound() throws Exception {
        var url = "/directories/" + unknown();
        error(404, api().delete(url));
    }

    @Test
    void getDirectory_WrongType_ReturnsNotFound() throws Exception {
        var url = "/directories/" + file("wrong", null, new byte[]{1});
        error(404, get(url));
    }

    @Test
    void updateDirectory_WrongType_ReturnsNotFound() throws Exception {
        var url = "/directories/" + file("wrong", null, new byte[]{1});
        error(404, patch(url, "{\"name\":\"new\"}"));
    }

    @Test
    void deleteDirectory_WrongType_ReturnsNotFound() throws Exception {
        var url = "/directories/" + file("wrong", null, new byte[]{1});
        error(404, api().delete(url));
    }

    @Test
    void updateDirectory_Rename_AppliesPatch() throws Exception {
        var parent = dir("parent", null);
        var id = dir("x", parent);
        var r = status(200, patch("/directories/" + id, "{\"name\":\"new\"}"));
        Assertions.assertEquals("new", r.jsonPath().getString("name"));
        Assertions.assertEquals(parent, r.jsonPath().getString("parentId"));
    }

    @Test
    void updateDirectory_ExplicitNullParent_AppliesPatch() throws Exception {
        var parent = dir("parent", null);
        var id = dir("x", parent);
        var r = status(200, patch("/directories/" + id, "{\"parentId\":null}"));
        Assertions.assertNull(r.jsonPath().getString("parentId"));
        Assertions.assertEquals("x", r.jsonPath().getString("name"));
    }

    @Test
    void getDirectory_InvalidUuid_ReturnsBadRequest() throws Exception {
        status(400, get("/directories/invalid"));
    }

    @Test
    void listDirectories_SecondPage_ReturnsCorrectItems() throws Exception {
        dir("x", null);
        dir("a", null);
        file("ignored", null, new byte[]{1});
        page(api().queryParam("limit", 1).queryParam("page", 1).get("/directories"), 1, 1, 2, 2, "x");
    }

    @Test
    void listDirectories_EmptyRoot_ReturnsEmptyArray() throws Exception {
        page(get("/directories"), 0, 100, 0, 0);
    }

    @Test
    void createDirectory_ValidRequest_ReturnsCreatedMetadata() throws Exception {
        var r = status(201, create("x", null));
        item(r, "x", "DIRECTORY", 0);
        Assertions.assertNull(r.jsonPath().getString("parentId"));
        Assertions.assertNull(r.jsonPath().getString("checksum"));
    }

    @Test
    void createDirectory_MissingName_RejectsRequest() throws Exception {
        status(400, api().contentType("application/json").body("{}").post("/directories"));
    }

    @Test
    void createDirectory_EmptyName_RejectsRequest() throws Exception {
        status(400, create("", null));
    }

    @Test
    void createDirectory_UnknownParent_RejectsRequest() throws Exception {
        error(404, create("x", unknown()));
    }

    @Test
    void createDirectory_DuplicateName_RejectsRequest() throws Exception {
        dir("x", null);
        error(409, create("x", null));
    }

    @Test
    void createDirectory_FileNameCollision_RejectsRequest() throws Exception {
        file("x", null, new byte[]{1});
        error(409, create("x", null));
    }

    @Test
    void updateDirectory_DescendantParent_ReturnsConflict() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        error(409, patch("/directories/" + a, parentJson(b)));
    }

    @Test
    void updateDirectory_SelfParent_ReturnsConflict() throws Exception {
        var a = dir("a", null);
        error(409, patch("/directories/" + a, parentJson(a)));
    }

    @Test
    void deleteDirectory_NonEmptyWithoutRecursive_ReturnsConflict() throws Exception {
        var a = dir("a", null);
        file("x", a, new byte[]{1});
        status(409, api().delete("/directories/" + a));
        size(a, 1);
    }

    @Test
    void deleteDirectory_Recursive_RemovesSubtree() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        var id = file("x", b, new byte[]{1});
        noContent(api().queryParam("recursive", true).delete("/directories/" + a));
        error(404, get("/items/" + b));
        error(404, get("/items/" + id));
        Assertions.assertFalse(Files.exists(DISK.resolve(id)));
    }

    @Test
    void deleteDirectory_EmptyDirectory_ReturnsNoContent() throws Exception {
        var a = dir("a", null);
        noContent(api().delete("/directories/" + a));
        error(404, get("/directories/" + a));
    }
}
