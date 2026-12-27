package cz.kso.fabric.storage.services;

import cz.kso.fabric.common.exceptions.BadRequestException;
import cz.kso.fabric.common.exceptions.ConflictException;
import cz.kso.fabric.common.exceptions.NotFoundException;
import cz.kso.fabric.storage.api.model.CreateDirectoryRequest;
import cz.kso.fabric.storage.api.model.ItemDTO;
import cz.kso.fabric.storage.api.model.ItemListDTO;
import cz.kso.fabric.storage.api.model.UpdateDirectoryRequest;
import cz.kso.fabric.storage.config.StorageProperties;
import cz.kso.fabric.storage.entities.enums.ItemTypeDb;
import cz.kso.fabric.storage.mappers.ItemMapper;
import cz.kso.fabric.storage.repositories.ItemRepository;
import cz.kso.fabric.storage.services.filters.ItemFilter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class DirectoryService {

    private final ItemRepository itemRepository;
    private final ItemService itemService;
    private final FileService fileService;
    private final StorageProperties storageProperties;

    public ItemListDTO listDirectories(UUID directoryId, Integer limit, Integer page) {
        return itemService.listItems(directoryId, ItemTypeDb.DIRECTORY, limit, page);
    }

    public ItemListDTO listDirectories(ItemFilter filter) {
        return itemService.listItems(filter);
    }

    public ItemDTO getDirectory(UUID id) {
        return itemService.getItem(id, ItemTypeDb.DIRECTORY);
    }

    @Transactional
    public ItemDTO createDirectory(CreateDirectoryRequest request) {
        var dirEntity = itemService.createItem(request.getName(),
                                               request.getParentId(),
                                               ItemTypeDb.DIRECTORY);
        dirEntity = itemRepository.saveAndFlush(dirEntity);

        log.info("New directory created: {}", dirEntity.getId());
        return ItemMapper.toDto(dirEntity);
    }

    @Transactional
    public ItemDTO updateDirectory(UUID id, UpdateDirectoryRequest request) {
        log.info("Updating directory: {}", id);
        // TODO authorization
        var dirEntity = itemRepository.findDirectoryById(id)
                .orElseThrow(() -> new NotFoundException(id, "Directory"));

        itemService.updateItem(dirEntity,
                               request.getName(),
                               request.getParentId(),
                               request.getAdditionalData());

        return ItemMapper.toDto(dirEntity);
    }

    public void deleteDirectory(UUID id, Boolean recursive) throws IOException {
        deleteDirectory(id, recursive, true);
    }

    public void deleteDirectory(UUID id, Boolean recursive, boolean updateDirSizes) throws IOException {
        log.info("Deleting directory: {}", id);

        // TODO authorization
        // TODO locking
        if (id == null) {
            throw new BadRequestException("Cannot delete root directory");
        }

        var item = itemRepository.findDirectoryById(id)
                .orElseThrow(() -> new NotFoundException(id, "Directory"));

        if (itemRepository.existsByParentId(id) && !Boolean.TRUE.equals(recursive)) {
            throw new ConflictException("Directory %s is not empty and recursive is not allowed", id);
        }

        if (Boolean.TRUE.equals(recursive)) {
            deleteDirectoryFiles(id);
            deleteDirectoriesInParent(id);
        }

        if (updateDirSizes) {
            itemService.updateDirectorySize(item.getParentId(), item.getSize() * -1);
        }
        itemRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public DirectoryDownload prepareDownload(UUID id, boolean useIds) {
        log.info("Downloading directory: {}", id);

        var item = itemRepository.findDirectoryById(id)
                .orElseThrow(() -> new NotFoundException(id, "Directory"));

        // TODO authorization

        var zipFile = Path.of(storageProperties.getTempDiscRoot(), UUID.randomUUID() + ".tmp").toFile();
        try {
            try (var zip = new ZipOutputStream(Files.newOutputStream(zipFile.toPath()))) {
                compressDirectory(id, zip, useIds, "");
            }
            return new DirectoryDownload(item.getName() + ".zip",
                                         zipFile.toPath(),
                                         zipFile.length(),
                                         getContentDigest(zipFile.toPath()),
                                         new FileSystemResource(zipFile));
        } catch (Exception e) {
            if (zipFile.exists()) {
                if (!zipFile.delete()) {
                    log.error("Cannot delete zip file");
                }
            }
            throw new RuntimeException("Unexpected error occurred while downloading directory", e);
        }
    }

    //region Delete directory

    private void deleteDirectoryFiles(UUID directoryId) throws IOException {
        var firstPage = PageRequest.of(0, 100);

        while (true) {
            var fileIds = itemRepository.findFileIdsByParentId(directoryId,
                                                               firstPage);

            if (fileIds.isEmpty()) {
                break;
            }

            for (UUID fileId : fileIds) {
                fileService.deleteFile(fileId, false);
            }
        }
    }

    private void deleteDirectoriesInParent(UUID parentId) throws IOException {
        var firstPage = PageRequest.of(0, 100);

        while (true) {
            var dirIds = itemRepository.findDirectoryIdsByParentId(parentId,
                                                                   firstPage);

            if (dirIds.isEmpty()) {
                break;
            }

            for (UUID dirId : dirIds) {
                deleteDirectory(dirId, true, false);
            }
        }
    }

    //endregion

    //region Download directory

    private void compressDirectory(UUID id,
                                   ZipOutputStream zip,
                                   boolean useIds,
                                   String parentPath) throws IOException {
        try (var itemStream = itemRepository.streamItemIdsAndNamesByParentId(id)) {
            var iterator = itemStream.iterator();

            while (iterator.hasNext()) {
                var item = iterator.next();
                var itemName = useIds ? item.id().toString() : item.name();
                if (!useIds) {
                    validateZipEntryName(itemName);
                }
                var entryPath = parentPath + itemName;

                if (item.isFile()) {
                    var file = Path.of(storageProperties.getDiscRoot(), item.id().toString());

                    zip.putNextEntry(new ZipEntry(entryPath));
                    Files.copy(file, zip);
                    zip.closeEntry();
                } else {
                    var directoryPath = entryPath + "/";

                    zip.putNextEntry(new ZipEntry(directoryPath));
                    zip.closeEntry();

                    compressDirectory(item.id(), zip, useIds, directoryPath);
                }
            }
        }
    }

    private String getContentDigest(Path path) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");

            try (var input = new DigestInputStream(Files.newInputStream(path), digest)) {
                input.transferTo(OutputStream.nullOutputStream());
            }

            return "sha-256=:" + Base64.getEncoder().encodeToString(digest.digest()) + ":";
        } catch (IOException e) {
            throw new RuntimeException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static void validateZipEntryName(String name) {
        if (name.isBlank()
                || name.equals(".")
                || name.equals("..")
                || name.contains("/")
                || name.contains("\\")
                || name.contains(":")
                || name.indexOf('\0') >= 0) {
            throw new ConflictException(
                    "Invalid ZIP entry name: %s", name);
        }
    }

    public record DirectoryDownload(String name,
                                    Path path,
                                    long size,
                                    String contentDigest,
                                    Resource resource) {
    }

    //endregion
}
