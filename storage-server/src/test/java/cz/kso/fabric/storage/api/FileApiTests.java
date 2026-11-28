package cz.kso.fabric.storage.api;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.Base64;
import java.util.List;

class FileApiTests extends ApiTestBase {

    @Test
    void uploadFile_ValidBinary_ReturnsCreatedMetadata() throws Exception {
        byte[] bytes = {0, 1, -1, 42};
        var r = status(201, binary(bytes).header("X-File-Name", "raw.bin").header("X-Content-SHA256", sha(bytes)).header("X-Content-Type", "image/x-canon-cr2").post("/files"));
        item(r, "raw.bin", "FILE", 4);
        Assertions.assertEquals(sha(bytes), r.jsonPath().getString("checksum"));
        Assertions.assertEquals("image/x-canon-cr2", r.jsonPath().getString("contentType"));
        Assertions.assertArrayEquals(bytes, Files.readAllBytes(DISK.resolve(r.jsonPath().getString("id"))));
    }

    @Test
    void uploadFile_MissingName_RejectsRequest() throws Exception {
        status(400, binary(new byte[]{1}).post("/files"));
    }

    @Test
    void uploadFile_InvalidParentUuid_RejectsRequest() throws Exception {
        status(400, binary(new byte[]{1}).header("X-File-Name", "x").header("X-Directory-Id", "invalid").post("/files"));
    }

    @Test
    void uploadFile_UnknownParent_RejectsRequest() throws Exception {
        error(404, upload("x", unknown(), new byte[]{1}));
    }

    @Test
    void uploadFile_DuplicateName_RejectsRequest() throws Exception {
        file("x", null, new byte[]{1});
        error(409, upload("x", null, new byte[]{2}));
    }

    @Test
    void uploadFile_DirectoryNameCollision_RejectsRequest() throws Exception {
        dir("x", null);
        error(409, upload("x", null, new byte[]{1}));
    }

    @Test
    void uploadFile_ChecksumMismatch_RejectsRequest() throws Exception {
        status(422, binary(new byte[]{1}).header("X-File-Name", "x").header("X-Content-SHA256", "0".repeat(64)).post("/files"));
        page(get("/files"), 0, 100, 0, 0);
    }

    @Test
    void uploadFile_InvalidChecksum_RejectsRequest() throws Exception {
        status(400, binary(new byte[]{1}).header("X-File-Name", "x").header("X-Content-SHA256", "invalid").post("/files"));
    }

    @Test
    void downloadFile_StoredBinary_ReturnsBytesAndHeaders() throws Exception {
        byte[] bytes = {0, -1, 12};
        var id = status(201, binary(bytes).header("X-File-Name", "raw.bin").header("X-Content-Type", "image/x-canon-cr2").post("/files")).jsonPath().getString("id");
        var r = status(200, get("/files/" + id + "/content"));
        Assertions.assertArrayEquals(bytes, r.asByteArray());
        Assertions.assertEquals("image/x-canon-cr2", r.header("Content-Type"));
        Assertions.assertEquals("3", r.header("Content-Length"));
        Assertions.assertEquals("sha-256=:" + Base64.getEncoder().encodeToString(digest(bytes)) + ":", r.header("Content-Digest"));
        Assertions.assertEquals("raw.bin", org.springframework.http.ContentDisposition.parse(r.header("Content-Disposition")).getFilename());
    }

    @Test
    void downloadFile_NoStoredMimeType_ReturnsOctetStream() throws Exception {
        var id = file("x", null, new byte[]{1});
        Assertions.assertEquals("application/octet-stream", status(200, get("/files/" + id + "/content")).header("Content-Type"));
    }

    @Test
    void updateFileContent_ValidBinary_ReplacesContentAndSize() throws Exception {
        var parent = dir("parent", null);
        var id = file("x", parent, new byte[]{1});
        byte[] bytes = {2, 3, 4};
        noContent(binary(bytes).header("X-Content-SHA256", sha(bytes)).put("/files/" + id + "/content"));
        Assertions.assertArrayEquals(bytes, status(200, get("/files/" + id + "/content")).asByteArray());
        size(parent, 3);
        size(id, 3);
    }

    @Test
    void updateFileContent_ChecksumMismatch_PreservesContent() throws Exception {
        var id = file("x", null, new byte[]{1});
        status(422, binary(new byte[]{2}).header("X-Content-SHA256", "0".repeat(64)).put("/files/" + id + "/content"));
        Assertions.assertArrayEquals(new byte[]{1}, status(200, get("/files/" + id + "/content")).asByteArray());
    }

    @Test
    void getFile_UnknownId_ReturnsNotFound() throws Exception {
        var url = "/files/" + unknown();
        error(404, get(url));
    }

    @Test
    void updateFile_UnknownId_ReturnsNotFound() throws Exception {
        var url = "/files/" + unknown();
        error(404, patch(url, "{\"name\":\"new\"}"));
    }

    @Test
    void deleteFile_UnknownId_ReturnsNotFound() throws Exception {
        var url = "/files/" + unknown();
        error(404, api().delete(url));
    }

    @Test
    void getFile_WrongType_ReturnsNotFound() throws Exception {
        var url = "/files/" + dir("wrong", null);
        error(404, get(url));
    }

    @Test
    void updateFile_WrongType_ReturnsNotFound() throws Exception {
        var url = "/files/" + dir("wrong", null);
        error(404, patch(url, "{\"name\":\"new\"}"));
    }

    @Test
    void deleteFile_WrongType_ReturnsNotFound() throws Exception {
        var url = "/files/" + dir("wrong", null);
        error(404, api().delete(url));
    }

    @Test
    void updateFile_Rename_AppliesPatch() throws Exception {
        var parent = dir("parent", null);
        var id = file("x", parent, new byte[]{1});
        var r = status(200, patch("/files/" + id, "{\"name\":\"new\"}"));
        Assertions.assertEquals("new", r.jsonPath().getString("name"));
        Assertions.assertEquals(parent, r.jsonPath().getString("parentId"));
    }

    @Test
    void updateFile_ExplicitNullParent_AppliesPatch() throws Exception {
        var parent = dir("parent", null);
        var id = file("x", parent, new byte[]{1});
        var r = status(200, patch("/files/" + id, "{\"parentId\":null}"));
        Assertions.assertNull(r.jsonPath().getString("parentId"));
        Assertions.assertEquals("x", r.jsonPath().getString("name"));
    }

    @Test
    void getFile_InvalidUuid_ReturnsBadRequest() throws Exception {
        status(400, get("/files/invalid"));
    }

    @Test
    void listFiles_SecondPage_ReturnsCorrectItems() throws Exception {
        file("x", null, new byte[]{1});
        file("a", null, new byte[]{1});
        dir("ignored", null);
        page(api().queryParam("limit", 1).queryParam("page", 1).get("/files"), 1, 1, 2, 2, "x");
    }

    @Test
    void listFiles_EmptyRoot_ReturnsEmptyArray() throws Exception {
        page(get("/files"), 0, 100, 0, 0);
    }

    @Test
    void deleteFile_ExistingFile_RemovesContentAndMetadata() throws Exception {
        var id = file("x", null, new byte[]{1});
        noContent(api().delete("/files/" + id));
        error(404, get("/files/" + id));
        Assertions.assertFalse(Files.exists(DISK.resolve(id)));
    }

    @Test
    void downloadFile_UnknownId_ReturnsNotFound() throws Exception {
        error(404, get("/files/" + unknown() + "/content"));
    }

    @Test
    void updateFileContent_UnknownId_ReturnsNotFound() throws Exception {
        error(404, binary(new byte[]{1}).put("/files/" + unknown() + "/content"));
    }

    @Test
    void downloadFile_DirectoryId_ReturnsNotFound() throws Exception {
        error(404, get("/files/" + dir("x", null) + "/content"));
    }

    @Test
    void updateFileContent_DirectoryId_ReturnsNotFound() throws Exception {
        error(404, binary(new byte[]{1}).put("/files/" + dir("x", null) + "/content"));
    }

    @Test
    void updateFile_MetadataOnly_PreservesNameAndParent() throws Exception {
        var a = dir("a", null);
        var id = file("x", a, new byte[]{1});
        var r = status(200, patch("/files/" + id, "{\"additionalData\":{\"description\":\"hello\",\"tags\":[{\"value\":\"raw\",\"action\":\"ADD\"}]}}"));
        Assertions.assertEquals("x", r.jsonPath().getString("name"));
        Assertions.assertEquals(a, r.jsonPath().getString("parentId"));
        Assertions.assertEquals("hello", r.jsonPath().getString("additionalData.description"));
        Assertions.assertEquals(List.of("raw"), r.jsonPath().getList("additionalData.tags"));
    }

    @Test
    void updateFile_MoveWithNameCollision_ReturnsConflict() throws Exception {
        var a = dir("a", null);
        dir("x", a);
        var id = file("x", null, new byte[]{1});
        error(409, patch("/files/" + id, parentJson(a)));
        size(a, 0);
    }
}
