package cz.kso.fabric.storage.client.converters;

import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractHttpMessageConverter;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public class FileHttpMessageConverter extends AbstractHttpMessageConverter<File> {

    public FileHttpMessageConverter() {
        super(MediaType.APPLICATION_OCTET_STREAM, MediaType.ALL);
    }

    @Override
    protected boolean supports(Class<?> clazz) {
        return File.class.equals(clazz);
    }

    @Override
    protected Long getContentLength(File file, MediaType contentType) {
        return file.length();
    }

    @Override
    protected void writeInternal(File file, HttpOutputMessage output) throws IOException {
        Files.copy(file.toPath(), output.getBody());
    }

    @Override
    protected File readInternal(Class<? extends File> clazz,
                                HttpInputMessage input) throws IOException {
        var path = Files.createTempFile("storage-", ".tmp");

        try {
            Files.copy(input.getBody(), path,
                       StandardCopyOption.REPLACE_EXISTING);
            return path.toFile();
        } catch (IOException e) {
            Files.deleteIfExists(path);
            throw e;
        }
    }
}
