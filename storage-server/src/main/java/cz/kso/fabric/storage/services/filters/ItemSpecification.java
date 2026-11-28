package cz.kso.fabric.storage.services.filters;

import cz.kso.fabric.storage.entities.ItemEntity;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Locale;

public final class ItemSpecification {

    private ItemSpecification() {
    }

    public static Specification<ItemEntity> from(ItemFilter filter) {
        return (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();

            // Parent directory

            if (filter.directoryId() == null) {
                predicates.add(cb.isNull(root.get("parentId")));
            } else {
                predicates.add(cb.equal(
                        root.get("parentId"),
                        filter.directoryId()
                ));
            }

            // Item type

            if (filter.type() != null) {
                predicates.add(cb.equal(
                        root.get("type"),
                        filter.type()
                ));
            }

            // Name

            if (filter.name() != null) {
                var pattern = "%"
                        + escapeLike(filter.name().toLowerCase(Locale.ROOT))
                        + "%";

                predicates.add(cb.like(
                        cb.lower(root.get("name")),
                        pattern,
                        '\\'
                ));
            }

            // Size

            if (filter.minSize() != null) {
                predicates.add(cb.ge(
                        root.get("size"),
                        filter.minSize()
                ));
            }

            if (filter.maxSize() != null) {
                predicates.add(cb.le(
                        root.get("size"),
                        filter.maxSize()
                ));
            }

            // Creation timestamp

            if (filter.createdFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(
                        root.get("createdAt"),
                        filter.createdFrom().toInstant()
                ));
            }

            if (filter.createdTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(
                        root.get("createdAt"),
                        filter.createdTo().toInstant()
                ));
            }

            // Modification timestamp

            if (filter.updatedFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(
                        root.get("updatedAt"),
                        filter.updatedFrom().toInstant()
                ));
            }

            if (filter.updatedTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(
                        root.get("updatedAt"),
                        filter.updatedTo().toInstant()
                ));
            }

            // Tags — every requested tag must exist

            if (filter.tags() != null && !filter.tags().isEmpty()) {
                for (var tag : filter.tags()) {
                    var subquery = query.subquery(Integer.class);
                    var item = subquery.correlate(root);
                    var tags = item.join("metadata").join("tags");

                    subquery.select(cb.literal(1));
                    subquery.where(cb.equal(tags.get("value"), tag));

                    predicates.add(cb.exists(subquery));
                }
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
