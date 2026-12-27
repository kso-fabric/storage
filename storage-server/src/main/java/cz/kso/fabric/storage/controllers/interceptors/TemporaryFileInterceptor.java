package cz.kso.fabric.storage.controllers.interceptors;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Slf4j
@Component
public class TemporaryFileInterceptor implements HandlerInterceptor {

    public static final String TEMP_FILE = "storage.tempFile";

    @Override
    public void afterCompletion(HttpServletRequest request,
                                @NonNull HttpServletResponse response,
                                @NonNull Object handler,
                                Exception ex) {

        if (request.getAttribute(TEMP_FILE) instanceof Path path) {
            try {
                Files.deleteIfExists(path);
                log.info("Temporary file deleted: {}", path);
            } catch (IOException e) {
                log.error("Cannot delete temporary file: {}", path, e);
            }
        }
    }
}
