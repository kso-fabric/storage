package cz.kso.fabric.storage.services;

import cz.kso.fabric.storage.TestBase;
import cz.kso.fabric.storage.api.model.CreateDirectoryRequest;
import cz.kso.fabric.storage.api.model.ItemDTO;
import cz.kso.fabric.storage.api.model.UpdateDirectoryRequest;
import cz.kso.fabric.storage.api.model.UpdateFileRequest;
import cz.kso.fabric.storage.config.StorageProperties;
import cz.kso.fabric.storage.repositories.ItemRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

abstract class StorageServiceTestBase extends TestBase {
    @Autowired
    FileService files;
    @Autowired
    DirectoryService directories;
    @Autowired
    ItemService items;
    @Autowired
    StorageService storage;
    @Autowired
    ItemRepository repository;
    @Autowired
    StorageProperties properties;
    @Autowired
    TransactionTemplate transactions;
    @TempDir
    Path disk;
    private String previousRoot;

    @BeforeEach
    void configureDisk() {
        previousRoot = properties.getDiscRoot();
        properties.setDiscRoot(disk.toString());
    }

    @AfterEach
    void restoreDisk() {
        properties.setDiscRoot(previousRoot);
    }

    UUID dir(String name, UUID parent) {
        var request = new CreateDirectoryRequest();
        request.setName(name);
        request.setParentId(parent);
        return directories.createDirectory(request).getId();
    }

    UUID file(String name, UUID parent, int size) throws IOException {
        return upload(name, parent, new byte[size], null, "application/octet-stream").getId();
    }

    ItemDTO upload(String name, UUID parent, byte[] bytes, String hash, String mime) throws IOException {
        return files.uploadFile(name, parent, hash, mime, bytes.length, new ByteArrayInputStream(bytes));
    }

    void replace(UUID id, int size) throws IOException {
        files.updateFileContent(id, null, "application/octet-stream", size, new ByteArrayInputStream(new byte[size]));
    }

    void size(UUID id, long expected) {
        Assertions.assertEquals(expected, directories.getDirectory(id).getSize().longValue());
    }

    void moveFile(UUID id, UUID parent) {
        var request = new UpdateFileRequest();
        request.setParentId(JsonNullable.of(parent));
        files.updateFile(id, request);
    }

    void moveDirectory(UUID id, UUID parent) {
        var request = new UpdateDirectoryRequest();
        request.setParentId(JsonNullable.of(parent));
        directories.updateDirectory(id, request);
    }

    long diskCount() throws IOException {
        try (var stream = Files.list(disk)) {
            return stream.count();
        }
    }

    String hash(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    void absent(UUID id) {
        Assertions.assertFalse(repository.existsById(id));
        Assertions.assertFalse(Files.exists(disk.resolve(id.toString())));
    }
}
