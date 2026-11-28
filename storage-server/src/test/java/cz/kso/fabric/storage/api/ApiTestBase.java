package cz.kso.fabric.storage.api;

import cz.kso.fabric.storage.TestBase;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class ApiTestBase extends TestBase {
    static final Path DISK = createDisk();
    @LocalServerPort
    int port;

    private static Path createDisk() {
        try {
            return Files.createTempDirectory("storage-api-tests-");
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("cz.kso.fabric.storage.discroot", DISK::toString);
    }

    @BeforeEach
    void cleanDisk() throws IOException {
        try (var paths = Files.walk(DISK)) {
            for (var path : paths.sorted(Comparator.reverseOrder()).toList()) {
                if (!path.equals(DISK)) Files.delete(path);
            }
        }
    }

    RequestSpecification api() {
        return io.restassured.RestAssured.given().baseUri("http://localhost")
                .port(port).basePath("/storage-api/v1");
    }

    Response status(int expected, Response response) {
        Assertions.assertEquals(expected, response.statusCode(), response.asString());
        return response;
    }

    void error(int expected, Response response) {
        status(expected, response);
        Assertions.assertEquals(expected, response.jsonPath().getInt("status"));
        Assertions.assertNotNull(response.jsonPath().getString("title"));
        Assertions.assertNotNull(response.jsonPath().getString("detail"));
    }

    void noContent(Response response) {
        status(204, response);
        Assertions.assertEquals(0, response.asByteArray().length);
    }

    Response create(String name, String parent) {
        String body = parent == null ? "{\"name\":\"" + name + "\"}" :
                "{\"name\":\"" + name + "\",\"parentId\":\"" + parent + "\"}";
        return api().contentType("application/json").body(body).post("/directories");
    }

    String dir(String name, String parent) {
        return status(201, create(name, parent)).jsonPath().getString("id");
    }

    RequestSpecification binary(byte[] bytes) {
        return api().contentType("application/octet-stream").body(bytes);
    }

    Response upload(String name, String parent, byte[] bytes) {
        var request = binary(bytes).header("X-File-Name", name);
        if (parent != null) request.header("X-Directory-Id", parent);
        return request.post("/files");
    }

    String file(String name, String parent, byte[] bytes) {
        return status(201, upload(name, parent, bytes)).jsonPath().getString("id");
    }

    Response patch(String path, String json) {
        return api().contentType("application/json").body(json).patch(path);
    }

    Response get(String path) {
        return api().get(path);
    }

    String unknown() {
        return UUID.randomUUID().toString();
    }

    String parentJson(String parent) {
        return "{\"parentId\":\"" + parent + "\"}";
    }

    byte[] digest(byte[] bytes) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(bytes);
    }

    String sha(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(digest(bytes));
    }

    void size(String id, long expected) {
        Assertions.assertEquals(expected, status(200, get("/items/" + id)).jsonPath().getLong("size"));
    }

    void item(Response response, String name, String type, long size) {
        var json = response.jsonPath();
        UUID.fromString(json.getString("id"));
        Assertions.assertEquals(name, json.getString("name"));
        Assertions.assertEquals(type, json.getString("type"));
        Assertions.assertEquals(size, json.getLong("size"));
        OffsetDateTime.parse(json.getString("createdAt"));
        OffsetDateTime.parse(json.getString("updatedAt"));
    }

    void page(Response response, int page, int limit, long total, long pages, String... names) {
        var json = status(200, response).jsonPath();
        Assertions.assertEquals(page, json.getInt("page"));
        Assertions.assertEquals(limit, json.getInt("limit"));
        Assertions.assertEquals(total, json.getLong("total"));
        Assertions.assertEquals(pages, json.getLong("totalPages"));
        Assertions.assertEquals(List.of(names), json.getList("items.name", String.class));
    }
}
