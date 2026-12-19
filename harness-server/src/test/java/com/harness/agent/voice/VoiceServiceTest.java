package com.harness.agent.voice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.harness.agent.config.VoiceProperties;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

class VoiceServiceTest {

    @Test
    void forwardsValidWavAudioToAsrClient() {
        VoiceProperties properties = new VoiceProperties();
        properties.setEnabled(true);
        FunAsrNanoClient client = mock(FunAsrNanoClient.class);
        byte[] wav = minimalWav();
        MockMultipartFile file = new MockMultipartFile("file", "voice.wav", "audio/wav", wav);
        FunAsrNanoClient.TranscriptionResult expected =
                new FunAsrNanoClient.TranscriptionResult("你好", "zh", 0.5, 120, "Fun-ASR-Nano");
        when(client.transcribe(wav, "zh")).thenReturn(expected);

        VoiceService service = new VoiceService(properties, client);

        assertEquals(expected, service.transcribe(file, " zh "));
        verify(client).transcribe(wav, "zh");
    }

    @Test
    void rejectsNonWavUploadBeforeCallingModel() {
        VoiceProperties properties = new VoiceProperties();
        properties.setEnabled(true);
        FunAsrNanoClient client = mock(FunAsrNanoClient.class);
        MockMultipartFile file =
                new MockMultipartFile(
                        "file", "voice.webm", "audio/webm", "not audio".getBytes(StandardCharsets.UTF_8));

        VoiceService service = new VoiceService(properties, client);
        VoiceException error =
                assertThrows(VoiceException.class, () -> service.transcribe(file, "zh"));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("仅支持 WAV 格式录音", error.getMessage());
        verifyNoInteractions(client);
    }

    @Test
    void rejectsUnsupportedLanguage() {
        VoiceProperties properties = new VoiceProperties();
        properties.setEnabled(true);
        FunAsrNanoClient client = mock(FunAsrNanoClient.class);
        MockMultipartFile file =
                new MockMultipartFile("file", "voice.wav", "audio/wav", minimalWav());

        VoiceService service = new VoiceService(properties, client);
        VoiceException error =
                assertThrows(VoiceException.class, () -> service.transcribe(file, "fr"));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        verifyNoInteractions(client);
    }

    private byte[] minimalWav() {
        byte[] wav = new byte[44];
        wav[0] = 'R';
        wav[1] = 'I';
        wav[2] = 'F';
        wav[3] = 'F';
        wav[8] = 'W';
        wav[9] = 'A';
        wav[10] = 'V';
        wav[11] = 'E';
        return wav;
    }
}
