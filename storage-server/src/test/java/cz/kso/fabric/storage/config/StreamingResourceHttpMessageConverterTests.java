package cz.kso.fabric.storage.config;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

class StreamingResourceHttpMessageConverterTests {
    private final StreamingResourceHttpMessageConverter converter = new StreamingResourceHttpMessageConverter();

    @Test
    void read_BinaryBody_DoesNotConsumeStream() throws Exception {
        var stream = new ByteArrayInputStream(new byte[]{1, 2, 3});
        var resource = converter.read(Resource.class, message(stream, 3));
        Assertions.assertEquals(3, stream.available());
        Assertions.assertSame(stream, resource.getInputStream());
        Assertions.assertArrayEquals(new byte[]{1, 2, 3}, stream.readAllBytes());
    }

    @Test
    void contentLength_KnownLength_DoesNotConsumeStream() throws Exception {
        var stream = new ByteArrayInputStream(new byte[]{1, 2, 3});
        var resource = converter.read(Resource.class, message(stream, 3));
        Assertions.assertEquals(3L, resource.contentLength());
        Assertions.assertEquals(3L, resource.contentLength());
        Assertions.assertEquals(3, stream.available());
    }

    @Test
    void contentLength_UnknownLength_ReturnsMinusOneWithoutReading() throws Exception {
        var stream = new ByteArrayInputStream(new byte[]{1, 2, 3});
        var resource = converter.read(Resource.class, message(stream, -1));
        Assertions.assertEquals(-1L, resource.contentLength());
        Assertions.assertEquals(3, stream.available());
    }

    private HttpInputMessage message(InputStream stream, long length) {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        if (length >= 0) headers.setContentLength(length);
        return new HttpInputMessage() {
            @Override
            public InputStream getBody() {
                return stream;
            }

            @Override
            public HttpHeaders getHeaders() {
                return headers;
            }
        };
    }
}
