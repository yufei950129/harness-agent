package com.harness.agent.service;

import jakarta.annotation.PreDestroy;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** 登录图形验证码：内存保存短时挑战，校验一次后立即失效。 */
@Service
public class CaptchaService {

    private static final int WIDTH = 132;
    private static final int HEIGHT = 44;
    private static final int CODE_LENGTH = 4;
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final long TTL_SECONDS = TimeUnit.MINUTES.toSeconds(5);
    private static final long TTL_MILLIS = TimeUnit.SECONDS.toMillis(TTL_SECONDS);
    private static final int MAX_CHALLENGES = 5000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ConcurrentHashMap<String, StoredChallenge> challenges = new ConcurrentHashMap<>();

    /** 生成一张新的图形验证码。 */
    public CaptchaResponse create() {
        return issue().response();
    }

    /** 校验并消费验证码；每个验证码只允许提交一次。 */
    public void verify(String captchaId, String captchaCode) {
        String id = captchaId == null ? "" : captchaId.trim();
        StoredChallenge challenge = id.isEmpty() ? null : challenges.remove(id);
        long now = System.currentTimeMillis();
        String actual = captchaCode == null ? "" : captchaCode.trim().toUpperCase(Locale.ROOT);
        boolean valid =
                challenge != null
                        && challenge.expiresAtMillis() > now
                        && MessageDigest.isEqual(
                                challenge.code().getBytes(StandardCharsets.UTF_8),
                                actual.getBytes(StandardCharsets.UTF_8));
        if (!valid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "验证码错误或已过期");
        }
    }

    /** 测试和生成接口共用的内部签发结果。 */
    IssuedCaptcha issue() {
        long now = System.currentTimeMillis();
        purgeExpired(now);
        if (challenges.size() >= MAX_CHALLENGES) {
            String oldest = challenges.keySet().iterator().next();
            challenges.remove(oldest);
        }
        String code = randomCode();
        String id = UUID.randomUUID().toString().replace("-", "");
        challenges.put(id, new StoredChallenge(code, now + TTL_MILLIS));
        CaptchaResponse response =
                new CaptchaResponse(id, "data:image/png;base64," + renderPng(code), TTL_SECONDS);
        return new IssuedCaptcha(code, response);
    }

    private void purgeExpired(long now) {
        for (Map.Entry<String, StoredChallenge> entry : challenges.entrySet()) {
            if (entry.getValue().expiresAtMillis() <= now) {
                challenges.remove(entry.getKey(), entry.getValue());
            }
        }
    }

    private static String randomCode() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int index = 0; index < CODE_LENGTH; index++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    private static String renderPng(String code) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(
                    RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setPaint(
                    new GradientPaint(0, 0, new Color(247, 252, 251), WIDTH, HEIGHT, new Color(232, 245, 242)));
            graphics.fillRect(0, 0, WIDTH, HEIGHT);

            graphics.setStroke(new BasicStroke(1.1f));
            for (int index = 0; index < 6; index++) {
                graphics.setColor(
                        new Color(
                                80 + RANDOM.nextInt(100),
                                130 + RANDOM.nextInt(80),
                                125 + RANDOM.nextInt(85),
                                105));
                graphics.drawLine(
                        RANDOM.nextInt(WIDTH),
                        RANDOM.nextInt(HEIGHT),
                        RANDOM.nextInt(WIDTH),
                        RANDOM.nextInt(HEIGHT));
            }

            for (int index = 0; index < code.length(); index++) {
                AffineTransform original = graphics.getTransform();
                int x = 12 + index * 27 + RANDOM.nextInt(4) - 2;
                int y = 31 + RANDOM.nextInt(5) - 2;
                double angle = (RANDOM.nextDouble() - 0.5) * 0.34;
                graphics.rotate(angle, x, y);
                graphics.setFont(
                        new Font(Font.SANS_SERIF, Font.BOLD, 27 + RANDOM.nextInt(4)));
                graphics.setColor(
                        new Color(
                                35 + RANDOM.nextInt(40),
                                70 + RANDOM.nextInt(45),
                                72 + RANDOM.nextInt(45)));
                graphics.drawString(String.valueOf(code.charAt(index)), x, y);
                graphics.setTransform(original);
            }

            for (int index = 0; index < 48; index++) {
                graphics.setColor(new Color(50, 110, 105, 55 + RANDOM.nextInt(65)));
                int size = 1 + RANDOM.nextInt(2);
                graphics.fillOval(RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT), size, size);
            }
        } finally {
            graphics.dispose();
        }

        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", output);
            return Base64.getEncoder().encodeToString(output.toByteArray());
        } catch (IOException error) {
            throw new IllegalStateException("无法生成登录验证码", error);
        }
    }

    @PreDestroy
    void clear() {
        challenges.clear();
    }

    private record StoredChallenge(String code, long expiresAtMillis) {}

    record IssuedCaptcha(String code, CaptchaResponse response) {}

    /** 前端渲染验证码所需的数据。 */
    public record CaptchaResponse(String captchaId, String image, long expiresInSeconds) {}
}
