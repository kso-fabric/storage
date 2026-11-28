package cz.kso.fabric.storage.config;

import org.jspecify.annotations.NonNull;
import org.springframework.core.io.Resource;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.ResourceHttpMessageConverter;

import java.io.IOException;

public class StreamingResourceHttpMessageConverter extends ResourceHttpMessageConverter {

    @Override
    protected Resource readInternal(@NonNull Class<? extends Resource> clazz,
                                    HttpInputMessage inputMessage) throws IOException {

        if (clazz == Resource.class
                && inputMessage.getHeaders().getContentType() != null
                && org.springframework.http.MediaType.APPLICATION_OCTET_STREAM
                .includes(inputMessage.getHeaders().getContentType())) {

            return new InputStreamResource(inputMessage.getBody()) {

                @Override
                public long contentLength() {
                    return inputMessage.getHeaders().getContentLength();
                }
            };
        }

        return super.readInternal(clazz, inputMessage);
    }
}