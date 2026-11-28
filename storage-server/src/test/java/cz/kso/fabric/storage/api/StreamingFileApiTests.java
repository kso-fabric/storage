package cz.kso.fabric.storage.api;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;

class StreamingFileApiTests extends ApiTestBase {
    @TempDir
    Path temp;
    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void uploadFile_BinaryContent_PreservesSizeAndChecksum() throws Exception {
        verifyUpload(8L * 1024 * 1024);
    }

    @Test
    void updateFileContent_BinaryContent_PreservesSizeAndChecksum() throws Exception {
        verifyUpdate(8L * 1024 * 1024);
    }

    @Test
    void uploadFile_ContentLargerThanHeap_StreamsSuccessfully() throws Exception {
        verifyUpload(largeSize());
    }

    @Test
    void updateFileContent_ContentLargerThanHeap_StreamsSuccessfully() throws Exception {
        verifyUpdate(largeSize());
    }

    private long largeSize() {
        return Long.getLong("storage.test.largeBytes", 640L * 1024 * 1024);
    }

    private void verifyUpload(long length) throws Exception {
        var source = payload(length);
        var checksum = digest(source);
        var response = send("POST", "/files", source, checksum);
        Assertions.assertEquals(201, response.statusCode(), response.body());
        var id = io.restassured.path.json.JsonPath.from(response.body()).getString("id");
        verifyStored(id, length, checksum);
    }

    private void verifyUpdate(long length) throws Exception {
        var id = file("stream.bin", null, new byte[]{1});
        var source = payload(length);
        var checksum = digest(source);
        var response = send("PUT", "/files/" + id + "/content", source, checksum);
        Assertions.assertEquals(204, response.statusCode(), response.body());
        verifyStored(id, length, checksum);
    }

    private HttpResponse<String> send(String method, String path, Path source, String checksum) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path))
                .timeout(Duration.ofMinutes(10))
                .header("Content-Type", "application/octet-stream")
                .header("X-Content-SHA256", checksum)
                .method(method, HttpRequest.BodyPublishers.ofFile(source));
        if (method.equals("POST")) builder.header("X-File-Name", "stream.bin");
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void verifyStored(String id, long length, String checksum) throws Exception {
        var metadata = status(200, api().get("/files/" + id)).jsonPath();
        Assertions.assertEquals(length, metadata.getLong("size"));
        Assertions.assertEquals(checksum, metadata.getString("checksum"));
        var downloaded = temp.resolve("download.bin");
        var response = client.send(HttpRequest.newBuilder(uri("/files/" + id + "/content"))
                                           .timeout(Duration.ofMinutes(10)).GET().build(), HttpResponse.BodyHandlers.ofFile(downloaded));
        Assertions.assertEquals(200, response.statusCode());
        Assertions.assertEquals(length, Files.size(downloaded));
        Assertions.assertEquals(checksum, digest(downloaded));
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + "/storage-api/v1" + path);
    }

    private Path payload(long length) throws Exception {
        var path = temp.resolve("payload.bin");
        try (var file = new java.io.RandomAccessFile(path.toFile(), "rw")) {
            file.setLength(length);
            file.seek(length - 1);
            file.write(42);
        }
        return path;
    }

    private String digest(Path path) throws Exception {
        var digest = MessageDigest.getInstance("SHA-256");
        try (var input = Files.newInputStream(path)) {
            var buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
