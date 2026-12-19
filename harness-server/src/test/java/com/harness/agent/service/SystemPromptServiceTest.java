package com.harness.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.harness.agent.auth.UserEntity;
import com.harness.agent.auth.UserRepository;
import com.harness.agent.config.HarnessProperties;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SystemPromptServiceTest {

    @Test
    void updatePersistsPromptAndEvictsAgents() {
        UserRepository users = mock(UserRepository.class);
        HarnessProperties properties = mock(HarnessProperties.class);
        AgentCache agents = mock(AgentCache.class);
        UserEntity user = new UserEntity();
        when(users.findByUsername("alice")).thenReturn(Optional.of(user));
        when(properties.getSysPrompt()).thenReturn("default");

        SystemPromptService service = new SystemPromptService(users, properties, agents);

        assertEquals("default", service.current("alice"));
        assertEquals("custom prompt", service.update("alice", "custom prompt"));
        assertEquals("custom prompt", service.current("alice"));
        verify(users).save(user);
        verify(agents).evictAll();
    }
}
