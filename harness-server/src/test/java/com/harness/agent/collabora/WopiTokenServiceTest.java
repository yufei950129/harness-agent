package com.harness.agent.collabora;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.harness.agent.auth.AuthProperties;
import com.harness.agent.config.CollaboraProperties;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class WopiTokenServiceTest {

    @Test
    void signedTokenIsBoundToFileUserAndExpiry() {
        AtomicLong clock = new AtomicLong(1_000_000L);
        CollaboraProperties properties = new CollaboraProperties();
        properties.setTokenSecret("test-wopi-secret-with-enough-entropy");
        properties.setTokenTtlSeconds(600);
        AuthProperties auth = new AuthProperties();
        auth.setSecret("fallback-secret");
        WopiTokenService service = new WopiTokenService(properties, auth, clock::get);

        WopiTokenService.IssuedToken issued =
                service.issue(
                        "file-a", "session-1", "artifact-1", "alice", true, "http://localhost:5173");
        WopiTokenService.WopiClaims claims = service.verify(issued.token(), "file-a");

        assertEquals("session-1", claims.sessionId());
        assertEquals("artifact-1", claims.artifactId());
        assertEquals("alice", claims.username());
        assertEquals("http://localhost:5173", claims.publicOrigin());
        assertEquals(WopiTokenService.ResourceType.ARTIFACT, claims.resourceType());
        assertTrue(claims.writable());
        assertEquals(1_600_000L, issued.expiresAtMillis());

        assertUnauthorized(() -> service.verify(issued.token(), "file-b"));
        assertUnauthorized(() -> service.verify(issued.token() + "x", "file-a"));
        assertUnauthorized(() -> service.verify(null, "file-a"));

        clock.set(1_600_001L);
        assertUnauthorized(() -> service.verify(issued.token(), "file-a"));
    }

    @Test
    void personalDocumentTokenCarriesSignedResourceType() {
        CollaboraProperties properties = new CollaboraProperties();
        properties.setTokenSecret("test-wopi-secret-with-enough-entropy");
        AuthProperties auth = new AuthProperties();
        auth.setSecret("fallback-secret");
        WopiTokenService service = new WopiTokenService(properties, auth);

        WopiTokenService.IssuedToken issued =
                service.issue(
                        "doc-file",
                        "",
                        "doc-1",
                        "alice",
                        true,
                        "https://example.test",
                        WopiTokenService.ResourceType.MY_DOCUMENT);
        WopiTokenService.WopiClaims claims = service.verify(issued.token(), "doc-file");

        assertEquals(WopiTokenService.ResourceType.MY_DOCUMENT, claims.resourceType());
        assertEquals("doc-1", claims.artifactId());
        assertEquals("alice", claims.username());
        assertEquals("https://example.test", claims.publicOrigin());
    }

    @Test
    void readOnlyTokenCannotBeEscalatedByEditingPayload() {
        CollaboraProperties properties = new CollaboraProperties();
        properties.setTokenSecret("secret");
        AuthProperties auth = new AuthProperties();
        WopiTokenService service = new WopiTokenService(properties, auth);
        String token = service.issue("f", "s", "a", "u", false).token();

        assertTrue(!service.verify(token, "f").writable());
    }

    private static void assertUnauthorized(Runnable action) {
        WopiException error = assertThrows(WopiException.class, action::run);
        assertEquals(HttpStatus.UNAUTHORIZED, error.status());
    }
}
