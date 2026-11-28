package cz.kso.fabric.storage.services.filters;

import cz.kso.fabric.storage.api.model.ItemSort;
import cz.kso.fabric.storage.api.model.SortOrder;
import cz.kso.fabric.storage.entities.enums.ItemTypeDb;

import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

public record ItemFilter(UUID directoryId,
                         String name,
                         Set<String> tags,
                         Long minSize,
                         Long maxSize,
                         OffsetDateTime createdFrom,
                         OffsetDateTime createdTo,
                         OffsetDateTime updatedFrom,
                         OffsetDateTime updatedTo,
                         ItemTypeDb type,
                         ItemSort sort,
                         SortOrder order,
                         Integer limit,
                         Integer page
) {

    public ItemFilter(UUID directoryId,
                      ItemTypeDb type,
                      Integer limit,
                      Integer page) {
        this(directoryId, null, null,
             null, null, null, null, null, null,
             type, ItemSort.NAME, SortOrder.ASC,
             limit, page);
    }
}
