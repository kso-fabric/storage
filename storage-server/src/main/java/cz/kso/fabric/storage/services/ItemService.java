package cz.kso.fabric.storage.services;

import cz.kso.fabric.storage.api.model.ItemDTO;
import cz.kso.fabric.storage.api.model.ItemListDTO;
import cz.kso.fabric.storage.api.model.UpdateMetadataRequest;
import cz.kso.fabric.storage.entities.ItemEntity;
import cz.kso.fabric.storage.entities.MetadataEntity;
import cz.kso.fabric.storage.entities.enums.ItemTypeDb;
import cz.kso.fabric.storage.exceptions.ConflictException;
import cz.kso.fabric.storage.exceptions.NotFoundException;
import cz.kso.fabric.storage.mappers.ItemMapper;
import cz.kso.fabric.storage.repositories.ItemRepository;
import cz.kso.fabric.storage.utils.MapperUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ItemService {

    private final ItemRepository itemRepository;
    private final MapperUtils mapperUtils;

    @Transactional(readOnly = true)
    public ItemListDTO listItems(UUID directoryId, ItemTypeDb type, Integer limit, Integer page) {
        log.info("Listing items => type: {}, limit: {}, page: {}, directoryId: {}", type, limit, page, directoryId);
        // TODO authorization
        var pageable = PageRequest.of(
                page,
                limit,
                Sort.by(Sort.Order.asc("name"),
                        Sort.Order.asc("id"))
        );

        Page<ItemEntity> items;
        if (type == null) {
            items = itemRepository.findByParentId(directoryId, pageable);
        } else {
            items = itemRepository.findByParentIdAndType(directoryId, type, pageable);
        }

        var resp = new ItemListDTO();
        resp.setTotal(items.getTotalElements());
        resp.setTotalPages((long) items.getTotalPages());
        resp.setLimit(limit);
        resp.setPage(page);
        for (var item : items) {
            resp.addItemsItem(ItemMapper.toDto(item));
        }

        return resp;
    }

    @Transactional(readOnly = true)
    public ItemDTO getItem(UUID id, ItemTypeDb type) {
        log.info("Getting item {}: {}", type, id);
        // TODO authorization
        ItemEntity item;
        if (type == null) {
            item = itemRepository.findById(id)
                    .orElseThrow(() -> new NotFoundException("Any", id));
        } else {
            item = itemRepository.findByIdAndType(id, type)
                    .orElseThrow(() -> new NotFoundException(type.name(), id));
        }

        return ItemMapper.toDto(item);
    }

    @Transactional(readOnly = true)
    public ItemEntity createItem(String name,
                                 UUID parentId,
                                 ItemTypeDb type) {
        log.info("Creating new item {} in directory {} named '{}'", type, parentId, name);
        // TODO authorization
        if (type == null) {
            throw new IllegalArgumentException("Type cannot be null");
        }

        if (parentId != null && !itemRepository.existsDirectoryById(parentId)) {
            throw new NotFoundException("Directory", parentId);
        }

        if (itemRepository.existsByParentIdAndName(parentId, name)) {
            throw new ConflictException("Item with name '%s' already exists in %s", name, parentId);
        }

        var item = new ItemEntity();
        item.setId(UUID.randomUUID());
        item.setName(name);
        item.setParentId(parentId);
        item.setSize(0);
        item.setType(type);
        item.setMetadata(new MetadataEntity());

        return item;
    }

    @Transactional
    public void updateItem(ItemEntity item,
                           JsonNullable<String> name,
                           JsonNullable<UUID> parentId,
                           JsonNullable<UpdateMetadataRequest> additionalData) {
        var oldParentId = item.getParentId();
        var oldName = item.getName();

        var newParentId = parentId.orElse(oldParentId);
        var newName = name.orElse(oldName);

        boolean parentChanged = !Objects.equals(oldParentId, newParentId);
        boolean nameChanged = !Objects.equals(oldName, newName);

        // Validate changes

        if (parentChanged) {
            validateParent(item, newParentId);
        }

        if (parentChanged || nameChanged) {
            validateName(item, newParentId, newName);
        }

        // Update directory sizes

        if (parentChanged) {
            updateDirectorySize(oldParentId, -item.getSize());
            updateDirectorySize(newParentId, item.getSize());
        }

        // Apply changes

        MapperUtils.applyIfPresent(name, item::setName);
        MapperUtils.applyIfPresent(parentId, item::setParentId);
        mapperUtils.updateIfPresent(additionalData, item);
    }

    @Transactional
    public void updateDirectorySize(UUID id, long diff) {
        if (id == null || diff == 0) {
            return;
        }

        log.info("Updating directory size of {} by {}", id, diff);
        if (itemRepository.updateDirectorySize(id, diff) == 0) {
            throw new NotFoundException("Directory", id);
        }
    }

    private void validateName(ItemEntity item,
                              UUID parentId,
                              String name) {
        if (itemRepository.existsByParentIdAndNameAndIdNot(
                parentId, name, item.getId())) {
            throw new ConflictException(
                    "Item with name '%s' already exists in %s",
                    name, parentId
            );
        }
    }

    private void validateParent(ItemEntity item, UUID parentId) {
        if (parentId == null) {
            return;
        }

        if (!itemRepository.existsDirectoryById(parentId)) {
            throw new NotFoundException("Directory", parentId);
        }

        if (item.getType() == ItemTypeDb.DIRECTORY
                && itemRepository.wouldCreateCycle(
                item.getId(), parentId)) {
            throw new ConflictException(
                    "Cannot move directory into itself or its descendants"
            );
        }
    }
}
