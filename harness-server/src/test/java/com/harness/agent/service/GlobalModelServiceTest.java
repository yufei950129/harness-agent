package com.harness.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.harness.agent.entity.GlobalModelConfigEntity;
import com.harness.agent.repository.GlobalModelConfigRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class GlobalModelServiceTest {

    @Test
    void runtimeReadsPersistedConfiguration() {
        GlobalModelConfigRepository repo = mock(GlobalModelConfigRepository.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        GlobalModelConfigEntity entity = persisted("deepseek", "ops-model", "ops-key", "https://ops.example/v1");
        when(repo.findById(1L)).thenReturn(Optional.of(entity));
        GlobalModelService service = new GlobalModelService(repo, events);
        service.initialize();

        assertEquals("ops-model", service.modelName());
        assertEquals("ops-key", service.model().apiKey());
        assertEquals("https://ops.example/v1", service.baseUrl());
    }

    @Test
    void updatePreservesExistingKeyWhenOmittedAndPublishesChange() {
        GlobalModelConfigRepository repo = mock(GlobalModelConfigRepository.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        GlobalModelConfigEntity entity = persisted("deepseek", "old-model", "secret-key", "https://old.example/v1");
        when(repo.findById(1L)).thenReturn(Optional.of(entity));
        GlobalModelService service = new GlobalModelService(repo, events);

        GlobalModelService.ModelSettings result =
                service.update(
                        new GlobalModelService.UpdateModelSettings(
                                "deepseek",
                                "new-model",
                                "https://new.example/v1",
                                "fast-model",
                                null),
                        "admin");

        assertEquals("new-model", result.modelName());
        assertEquals("secret-key", entity.getApiKey());
        assertTrue(result.apiKeyConfigured());
        assertEquals("fast-model", service.compactionModel());
        assertEquals("admin", entity.getUpdatedBy());
        verify(repo).save(entity);
        verify(events).publishEvent(any(GlobalModelConfigChangedEvent.class));
    }

    @Test
    void changingProviderRequiresANewApiKey() {
        GlobalModelConfigRepository repo = mock(GlobalModelConfigRepository.class);
        GlobalModelConfigEntity entity = persisted("deepseek", "old-model", "secret-key", "https://old.example/v1");
        when(repo.findById(1L)).thenReturn(Optional.of(entity));
        GlobalModelService service =
                new GlobalModelService(repo, mock(ApplicationEventPublisher.class));

        ResponseStatusException error =
                assertThrows(
                        ResponseStatusException.class,
                        () ->
                                service.update(
                                        new GlobalModelService.UpdateModelSettings(
                                                "openai",
                                                "gpt-4o",
                                                "https://gateway.example/v1",
                                                "",
                                                ""),
                                        "admin"));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("deepseek", entity.getProvider());
    }

    @Test
    void supportsOpenAiAndAnthropicProviders() {
        GlobalModelConfigRepository repo = mock(GlobalModelConfigRepository.class);
        GlobalModelConfigEntity entity =
                persisted("deepseek", "old-model", "secret-key", "https://old.example/v1");
        when(repo.findById(1L)).thenReturn(Optional.of(entity));
        GlobalModelService service =
                new GlobalModelService(repo, mock(ApplicationEventPublisher.class));

        GlobalModelService.ModelSettings openai =
                service.update(
                        new GlobalModelService.UpdateModelSettings(
                                "openai",
                                "gpt-4o",
                                "https://api.openai.com/v1",
                                "",
                                "openai-key"),
                        "admin");
        assertEquals("openai", openai.provider());
        assertEquals("gpt-4o", openai.modelName());
        assertTrue(openai.apiKeyConfigured());

        GlobalModelService.ModelSettings anthropic =
                service.update(
                        new GlobalModelService.UpdateModelSettings(
                                "anthropic",
                                "claude-sonnet-4.5",
                                "https://api.anthropic.com",
                                "",
                                "anthropic-key"),
                        "admin");
        assertEquals("anthropic", anthropic.provider());
        assertEquals("claude-sonnet-4.5", anthropic.modelName());
        assertTrue(anthropic.apiKeyConfigured());
    }

    private static GlobalModelConfigEntity persisted(
            String provider, String modelName, String apiKey, String baseUrl) {
        GlobalModelConfigEntity entity = new GlobalModelConfigEntity();
        entity.setId(1L);
        entity.setProvider(provider);
        entity.setModelName(modelName);
        entity.setApiKey(apiKey);
        entity.setBaseUrl(baseUrl);
        entity.setUpdatedBy("system");
        entity.setUpdatedAt(Instant.now());
        return entity;
    }
}
