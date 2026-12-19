package com.harness.agent.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.harness.agent.service.AttachmentService;
import com.harness.agent.service.AttachmentService.UploadedAttachment;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class AttachmentControllerTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void delegatesUploadToMinioBackedAttachmentService() {
        AttachmentService service = mock(AttachmentService.class);
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken("alice", "", List.of()));
        MockMultipartFile file =
                new MockMultipartFile("file", "photo.PNG", "image/png", new byte[] {1, 2, 3});
        UploadedAttachment expected =
                new UploadedAttachment(
                        "attachment-1",
                        "photo.PNG",
                        ".uploads/session-1/attachment-1-photo.PNG",
                        "image/png",
                        3,
                        true);
        when(service.upload("alice", "session-1", file)).thenReturn(expected);

        AttachmentController controller = new AttachmentController(service);

        assertEquals(expected, controller.upload(file, "session-1"));
    }
}
