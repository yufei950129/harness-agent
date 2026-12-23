package com.harness.agent.digitalhuman;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.config.DigitalHumanProperties;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

class OpenTalkingClientTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) server.stop(0);
    }

    @Test
    void statusUsesSingleHealthRequest() throws Exception {
        server = server();
        json(
                server,
                "/health",
                200,
                "{\"status\":\"ok\",\"tts_default_provider\":\"edge\",\"default_model\":\"quicktalk\",\"tts_enabled_providers\":[\"edge\"]}");

        OpenTalkingClient.RuntimeStatus status = client().status();

        assertTrue(status.available());
        assertEquals("OpenTalking 服务已连接", status.message());
        assertEquals("edge", status.engine());
        assertEquals("quicktalk", status.model());
        assertEquals("companion", status.defaultAvatarId());
        assertEquals(java.util.List.of("quicktalk"), status.models());
        assertEquals(java.util.List.of("edge"), status.ttsProviders());
    }

    @Test
    void voicesUsesSingleCatalogRequest() throws Exception {
        server = server();
        json(
                server,
                "/voices",
                200,
                "{\"items\":[{\"provider\":\"local_cosyvoice\",\"voice_id\":\"my-clone\",\"display_label\":\"我的克隆\",\"source\":\"clone\"}]}");

        OpenTalkingClient.VoiceCatalog catalog = client().voices();

        assertEquals("edge", catalog.engine());
        assertEquals("zh-CN-XiaoxiaoNeural", catalog.defaultVoice());
        assertTrue(catalog.voices().stream().anyMatch(v -> "edge".equals(v.provider()) && "zh-CN-XiaoxiaoNeural".equals(v.id())));
        assertTrue(catalog.voices().stream().anyMatch(v -> "local_cosyvoice".equals(v.provider()) && "我的克隆".equals(v.name())));
    }

    @Test
    void avatarThumbnailIsCachedAcrossRequests() throws Exception {
        server = server();
        AtomicInteger calls = new AtomicInteger();
        server.createContext(
                "/avatars/companion/preview",
                exchange -> {
                    calls.incrementAndGet();
                    byte[] image = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47};
                    exchange.sendResponseHeaders(200, image.length);
                    exchange.getResponseBody().write(image);
                    exchange.close();
                });
        OpenTalkingClient client = client();

        byte[] first = client.avatarThumbnail("companion");
        byte[] second = client.avatarThumbnail("companion");

        assertEquals(4, first.length);
        assertEquals(1, calls.get());
        assertTrue(java.util.Arrays.equals(first, second));
    }

    @Test
    void previewUsesOpenTalkingContract() throws Exception {
        server = server();
        AtomicReference<String> requestBody = new AtomicReference<>();
        server.createContext(
                "/tts/preview",
                exchange -> {
                    requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    byte[] audio = new byte[] {0x52, 0x49, 0x46, 0x46};
                    exchange.getResponseHeaders().add("Content-Type", "audio/wav");
                    exchange.sendResponseHeaders(200, audio.length);
                    exchange.getResponseBody().write(audio);
                    exchange.close();
                });

        OpenTalkingClient.PreviewAudio preview = client().previewVoice("edge", "zh-CN-XiaoxiaoNeural", "你好");

        assertEquals("audio/wav", preview.contentType());
        JsonNode sent = mapper.readTree(requestBody.get());
        assertEquals("edge", sent.path("tts_provider").asText());
        assertEquals("zh-CN-XiaoxiaoNeural", sent.path("voice").asText());
        assertEquals("你好", sent.path("text").asText());
    }

    @Test
    void customAvatarUploadsOpenTalkingFieldsAndReturnsGeneratedId() throws Exception {
        server = server();
        AtomicReference<String> requestBody = new AtomicReference<>();
        server.createContext(
                "/avatars/custom",
                exchange -> {
                    requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    json(exchange, 200, "{\"id\":\"custom-my-avatar\",\"name\":\"我的数字人\"}");
                });
        MockMultipartFile video =
                new MockMultipartFile("video", "avatar.mp4", "video/mp4", new byte[] {1, 2, 3, 4});

        OpenTalkingClient.AvatarCreateResult result =
                client().createAvatar(video, "companion", "我的数字人", "quicktalk", "single", false);

        assertEquals("custom-my-avatar", result.avatarId());
        String multipart = requestBody.get();
        assertTrue(multipart.contains("name=\"base_avatar_id\"\r\n\r\ncompanion"));
        assertTrue(multipart.contains("name=\"model\"\r\n\r\nquicktalk"));
        assertTrue(multipart.contains("name=\"video\"; filename=\"avatar.mp4\""));
    }

    @Test
    void mapsFastApiDetailToFriendlyError() throws Exception {
        server = server();
        server.createContext(
                "/avatars/builtin",
                exchange -> json(exchange, 403, "{\"detail\":\"cannot delete a built-in avatar\"}"));

        DigitalHumanException error =
                assertThrows(DigitalHumanException.class, () -> client().deleteAvatar("builtin"));

        assertEquals(HttpStatus.FORBIDDEN, error.status());
        assertEquals("cannot delete a built-in avatar", error.getMessage());
    }

    private OpenTalkingClient client() {
        DigitalHumanProperties properties = new DigitalHumanProperties();
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/");
        properties.setRequestTimeoutSeconds(5);
        properties.setPreviewTimeoutSeconds(5);
        properties.setUploadTimeoutSeconds(5);
        return new OpenTalkingClient(properties, mapper);
    }

    private static HttpServer server() throws IOException {
        HttpServer value = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        value.start();
        return value;
    }

    private static void json(HttpServer target, String path, int status, String body) {
        target.createContext(path, exchange -> json(exchange, status, body));
    }

    private static void json(HttpExchange exchange, int status, String body) throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, response.length);
        exchange.getResponseBody().write(response);
        exchange.close();
    }
}
