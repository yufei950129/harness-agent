package com.harness.agent.digitalhuman;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.entity.DigitalHumanProfileEntity;
import com.harness.agent.repository.DigitalHumanProfileRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DigitalHumanServiceMigrationTest {

    @Mock private DigitalHumanProfileRepository profiles;
    @Mock private OpenTalkingClient openTalking;

    @Test
    void migratesLegacyDefaultsWithoutOverwritingOpenTalkingProfiles() {
        DigitalHumanProfileEntity legacy = new DigitalHumanProfileEntity();
        legacy.setName("旧默认配置");
        legacy.setAvatarId("wav2lip256_avatar1");
        legacy.setModelType("wav2lip");
        legacy.setTtsProvider("piper");
        legacy.setVoiceId("zh_CN-huayan-medium");
        legacy.setVoiceName("华妍");

        DigitalHumanProfileEntity current = new DigitalHumanProfileEntity();
        current.setName("CosyVoice 克隆配置");
        current.setAvatarId("custom-my-avatar");
        current.setModelType("musetalk");
        current.setTtsProvider("local_cosyvoice");
        current.setVoiceId("my-cloned-voice");

        when(profiles.count()).thenReturn(2L);
        when(profiles.findAllByOrderBySortOrderAscIdAsc()).thenReturn(List.of(legacy, current));
        when(profiles.save(any(DigitalHumanProfileEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        DigitalHumanService service = new DigitalHumanService(profiles, openTalking, new ObjectMapper());

        service.initialize();

        assertEquals("companion", legacy.getAvatarId());
        assertEquals("quicktalk", legacy.getModelType());
        assertEquals("edge", legacy.getTtsProvider());
        assertEquals("zh-CN-XiaoxiaoNeural", legacy.getVoiceId());
        assertEquals("晓晓", legacy.getVoiceName());
        assertEquals("system-migration", legacy.getUpdatedBy());
        assertEquals("custom-my-avatar", current.getAvatarId());
        assertEquals("musetalk", current.getModelType());
        assertEquals("local_cosyvoice", current.getTtsProvider());
        assertEquals("my-cloned-voice", current.getVoiceId());
        verify(profiles).save(legacy);
        verify(profiles, org.mockito.Mockito.never()).save(current);
    }
}
