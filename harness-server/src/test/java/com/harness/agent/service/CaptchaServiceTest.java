package com.harness.agent.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Base64;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class CaptchaServiceTest {

    @Test
    void generatedCaptchaIsAValidPngAndCanOnlyBeUsedOnce() throws Exception {
        CaptchaService service = new CaptchaService();
        CaptchaService.IssuedCaptcha issued = service.issue();
        CaptchaService.CaptchaResponse response = issued.response();

        assertNotNull(response.captchaId());
        assertEquals(300, response.expiresInSeconds());
        assertTrue(response.image().startsWith("data:image/png;base64,"));
        byte[] png = Base64.getDecoder().decode(response.image().substring(22));
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        assertNotNull(image);
        assertEquals(132, image.getWidth());
        assertEquals(44, image.getHeight());

        assertDoesNotThrow(
                () -> service.verify(response.captchaId(), issued.code().toLowerCase()));
        ResponseStatusException reused =
                assertThrows(
                        ResponseStatusException.class,
                        () -> service.verify(response.captchaId(), issued.code()));
        assertEquals(HttpStatus.BAD_REQUEST, reused.getStatusCode());
    }

    @Test
    void wrongCodeConsumesCaptcha() {
        CaptchaService service = new CaptchaService();
        CaptchaService.CaptchaResponse response = service.create();

        assertThrows(
                ResponseStatusException.class,
                () -> service.verify(response.captchaId(), "0000"));
        assertThrows(
                ResponseStatusException.class,
                () -> service.verify(response.captchaId(), "0000"));
    }
}
