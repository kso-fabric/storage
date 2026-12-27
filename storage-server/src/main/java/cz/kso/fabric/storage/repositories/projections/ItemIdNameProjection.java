package cz.kso.fabric.storage.repositories.projections;

import java.util.UUID;

public record ItemIdNameProjection(UUID id,
                                   String name,
                                   boolean isFile) {
}
