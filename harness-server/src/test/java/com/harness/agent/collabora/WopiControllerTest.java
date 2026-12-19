package com.harness.agent.collabora;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.harness.agent.config.CollaboraProperties;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

class WopiControllerTest {

    @Test
    void checkFileInfoAdvertisesEditingAndLocks() {
        WopiTokenService tokens = mock(WopiTokenService.class);
        CollaboraDocumentService documents = mock(CollaboraDocumentService.class);
        WopiTokenService.WopiClaims claims =
                new WopiTokenService.WopiClaims("f", "s", "a", "alice", Long.MAX_VALUE, true);
        when(tokens.verify("token", "f")).thenReturn(claims);
        when(documents.info(claims))
                .thenReturn(
                        new CollaboraDocumentService.WopiFileInfo(
                                "report.docx", 123, "v1", 1_000L, "application/msword", true));
        CollaboraProperties properties = new CollaboraProperties();
        properties.setPublicUrl("https://office.example/");
        WopiController controller =
                new WopiController(tokens, documents, mock(WopiLockService.class), properties);

        Map<String, Object> info = controller.checkFileInfo("f", "token").getBody();

        assertEquals("report.docx", info.get("BaseFileName"));
        assertEquals(Boolean.TRUE, info.get("UserCanWrite"));
        assertEquals(Boolean.TRUE, info.get("SupportsUpdate"));
        assertEquals(Boolean.TRUE, info.get("SupportsLocks"));
        assertEquals("https://office.example", info.get("PostMessageOrigin"));
    }

    @Test
    void putFileWithoutCurrentLockIsRejectedBeforeSaving() throws Exception {
        WopiTokenService tokens = mock(WopiTokenService.class);
        CollaboraDocumentService documents = mock(CollaboraDocumentService.class);
        WopiLockService locks = mock(WopiLockService.class);
        WopiTokenService.WopiClaims claims =
                new WopiTokenService.WopiClaims("f", "s", "a", "alice", Long.MAX_VALUE, true);
        when(tokens.verify("token", "f")).thenReturn(claims);
        when(locks.check("f", "wrong-lock"))
                .thenReturn(new WopiLockService.LockOutcome(false, "current-lock"));
        WopiController controller =
                new WopiController(tokens, documents, locks, new CollaboraProperties());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-WOPI-Override", "PUT");
        request.addHeader("X-WOPI-Lock", "wrong-lock");
        byte[] bytes = "new bytes".getBytes(StandardCharsets.UTF_8);
        request.setContent(bytes);

        ResponseEntity<Void> response = controller.putFile("f", "token", request);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("current-lock", response.getHeaders().getFirst("X-WOPI-Lock"));
        verify(documents, never()).save(claims, bytes);
    }

    @Test
    void lockConflictReturnsCurrentLockHeader() {
        WopiTokenService tokens = mock(WopiTokenService.class);
        WopiLockService locks = mock(WopiLockService.class);
        WopiTokenService.WopiClaims claims =
                new WopiTokenService.WopiClaims("f", "s", "a", "alice", Long.MAX_VALUE, true);
        when(tokens.verify("token", "f")).thenReturn(claims);
        when(locks.lock("f", "requested"))
                .thenReturn(new WopiLockService.LockOutcome(false, "other"));
        WopiController controller =
                new WopiController(
                        tokens, mock(CollaboraDocumentService.class), locks, new CollaboraProperties());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-WOPI-Override", "LOCK");
        request.addHeader("X-WOPI-Lock", "requested");

        ResponseEntity<Void> response = controller.lockOperation("f", "token", request);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("other", response.getHeaders().getFirst("X-WOPI-Lock"));
    }
}
