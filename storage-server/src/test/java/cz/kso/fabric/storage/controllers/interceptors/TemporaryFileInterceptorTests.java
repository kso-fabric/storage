package cz.kso.fabric.storage.controllers.interceptors;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

class TemporaryFileInterceptorTests {

    @TempDir
    Path temp;

    private final TemporaryFileInterceptor interceptor = new TemporaryFileInterceptor();

    @Test
    void afterCompletion_Success_RemovesTemporaryFile() throws IOException {
        var archive = Files.createFile(temp.resolve("archive.tmp"));
        var request = new MockHttpServletRequest();
        request.setAttribute(TemporaryFileInterceptor.TEMP_FILE, archive);

        interceptor.afterCompletion(request, new MockHttpServletResponse(), this, null);

        Assertions.assertFalse(Files.exists(archive));
    }

    @Test
    void afterCompletion_FailedResponse_RemovesTemporaryFile() throws IOException {
        var archive = Files.createFile(temp.resolve("archive.tmp"));
        var request = new MockHttpServletRequest();
        request.setAttribute(TemporaryFileInterceptor.TEMP_FILE, archive);

        interceptor.afterCompletion(request, new MockHttpServletResponse(), this,
                                    new IOException("Client disconnected"));

        Assertions.assertFalse(Files.exists(archive));
    }

    @Test
    void afterCompletion_NoTemporaryFile_PreservesOtherFiles() throws IOException {
        var unrelated = Files.createFile(temp.resolve("unrelated.tmp"));

        interceptor.afterCompletion(new MockHttpServletRequest(),
                                    new MockHttpServletResponse(), this, null);

        Assertions.assertTrue(Files.exists(unrelated));
    }

    @Test
    void afterCompletion_TemporaryFileAlreadyDeleted_DoesNotThrow() {
        var request = new MockHttpServletRequest();
        request.setAttribute(TemporaryFileInterceptor.TEMP_FILE, temp.resolve("missing.tmp"));

        Assertions.assertDoesNotThrow(() ->
                interceptor.afterCompletion(request, new MockHttpServletResponse(), this, null));
    }
}
