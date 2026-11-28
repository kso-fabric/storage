package cz.kso.fabric.storage.exceptions;

import java.util.UUID;

public class NotFoundException extends RuntimeException {

    public NotFoundException(String resource, UUID id) {
        super("%s with ID %s not found".formatted(resource, id));
    }

    public NotFoundException(String msg, Object... args) {
        super(String.format(msg, args));
    }
}
