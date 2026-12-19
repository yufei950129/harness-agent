package com.harness.agent.voice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.config.VoiceProperties;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class FunAsrNanoClientTest {

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) server.stop(0);
    }

    @Test
    void sendsRawWavWithLanguageAndTokenAndParsesResult() throws Exception {
        AtomicReference<String> seenToken = new AtomicReference<>();
        AtomicReference<String> seenQuery = new AtomicReference<>();
        byte[] wav = new byte[] {1, 2, 3, 4};
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext(
                "/transcribe",
                exchange -> {
                    seenToken.set(exchange.getRequestHeaders().getFirst("X-ASR-Token"));
                    seenQuery.set(exchange.getRequestURI().getQuery());
                    byte[] body = exchange.getRequestBody().readAllBytes();
                    assertEquals(4, body.length);
                    byte[] response =
                            "{\"text\":\"你好世界\",\"language\":\"zh\",\"duration_seconds\":1.25,\"processing_ms\":320,\"model\":\"Fun-ASR-Nano\"}"
                                    .getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, response.length);
                    exchange.getResponseBody().write(response);
                    exchange.close();
                });
        server.start();

        VoiceProperties properties = properties(server.getAddress().getPort());
        FunAsrNanoClient client = new FunAsrNanoClient(properties, new ObjectMapper());

        FunAsrNanoClient.TranscriptionResult result = client.transcribe(wav, "zh");

        assertEquals("你好世界", result.text());
        assertEquals("zh", result.language());
        assertEquals(1.25, result.durationSeconds());
        assertEquals(320, result.processingMs());
        assertEquals("token-123", seenToken.get());
        assertEquals("language=zh", seenQuery.get());
    }

    @Test
    void mapsModelUnavailableToFriendlyError() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext(
                "/transcribe",
                exchange -> {
                    byte[] response =
                            "{\"detail\":\"语音识别模型尚未加载完成\"}"
                                    .getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(503, response.length);
                    exchange.getResponseBody().write(response);
                    exchange.close();
                });
        server.start();
        VoiceProperties properties = properties(server.getAddress().getPort());
        FunAsrNanoClient client = new FunAsrNanoClient(properties, new ObjectMapper());

        VoiceException error =
                assertThrows(VoiceException.class, () -> client.transcribe(new byte[] {1}, "zh"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.status());
        assertEquals("语音识别模型尚未加载完成", error.getMessage());
    }

    @Test
    void disabledServiceDoesNotSendRequest() {
        VoiceProperties properties = properties(1);
        properties.setEnabled(false);
        FunAsrNanoClient client = new FunAsrNanoClient(properties, new ObjectMapper());

        VoiceException error =
                assertThrows(VoiceException.class, () -> client.transcribe(new byte[] {1}, "zh"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.status());
        assertEquals("语音识别服务未启用", error.getMessage());
    }

    private VoiceProperties properties(int port) {
        VoiceProperties properties = new VoiceProperties();
        properties.setEnabled(true);
        properties.setBaseUrl("http://127.0.0.1:" + port + "/");
        properties.setServiceToken("token-123");
        properties.setRequestTimeoutSeconds(10);
        return properties;
    }
}
