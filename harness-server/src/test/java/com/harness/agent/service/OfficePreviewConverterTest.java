package com.harness.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.harness.agent.config.SandboxProperties;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class OfficePreviewConverterTest {

    @TempDir Path temp;

    @Test
    void dockerConversionCopiesFilesThroughContainerWithoutHostBindMount() throws Exception {
        SandboxProperties properties = new SandboxProperties();
        properties.getDocker().setImage("harness-sandbox:latest");
        List<List<String>> commands = new ArrayList<>();
        OfficePreviewConverter.CommandExecutor executor =
                (command, timeout) -> {
                    commands.add(List.copyOf(command));
                    if (command.size() >= 4
                            && "cp".equals(command.get(1))
                            && command.get(2).endsWith(":/tmp/input.pdf")) {
                        Files.writeString(Path.of(command.get(3)), "%PDF-1.4");
                    }
                    return "ok";
                };
        OfficePreviewConverter converter =
                new OfficePreviewConverter(properties, executor, () -> false);
        Path work = temp.resolve("preview");
        Path input = temp.resolve("input.pptx");
        Files.writeString(input, "pptx");
        Path output = work.resolve("input.pdf");

        Path result = converter.convert(work, input, output, "pptx");

        assertEquals(output, result);
        assertEquals("%PDF-1.4", Files.readString(output, StandardCharsets.UTF_8));
        assertEquals(List.of("docker", "create"), commands.get(0).subList(0, 2));
        assertEquals("cp", commands.get(1).get(1));
        assertEquals(List.of("docker", "start", "-a"), commands.get(2).subList(0, 3));
        assertEquals("cp", commands.get(3).get(1));
        assertEquals(List.of("docker", "rm", "-f"), commands.get(4).subList(0, 3));
        assertTrue(commands.stream().flatMap(List::stream).noneMatch("-v"::equals));
        assertFalse(commands.get(0).contains("run"));
    }

    @Test
    void failedDockerConversionStillCleansTemporaryContainer() throws Exception {
        SandboxProperties properties = new SandboxProperties();
        List<List<String>> commands = new ArrayList<>();
        OfficePreviewConverter.CommandExecutor executor =
                (command, timeout) -> {
                    commands.add(List.copyOf(command));
                    if (command.size() > 1 && "start".equals(command.get(1))) {
                        throw new IllegalStateException("LibreOffice failed");
                    }
                    return "ok";
                };
        OfficePreviewConverter converter =
                new OfficePreviewConverter(properties, executor, () -> false);
        Path work = temp.resolve("failed");
        Path input = temp.resolve("failed.pptx");
        Files.writeString(input, "pptx");

        ResponseStatusException error =
                assertThrows(
                        ResponseStatusException.class,
                        () -> converter.convert(work, input, work.resolve("input.pdf"), "pptx"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, error.getStatusCode());
        assertTrue(
                commands.stream()
                        .anyMatch(
                                command ->
                                        command.size() >= 3
                                                && "rm".equals(command.get(1))
                                                && "-f".equals(command.get(2))));
    }

    @Test
    void localSofficeUsesDirectConversionCommand() throws Exception {
        SandboxProperties properties = new SandboxProperties();
        List<String> command = new ArrayList<>();
        OfficePreviewConverter.CommandExecutor executor =
                (args, timeout) -> {
                    command.addAll(args);
                    Path output = Path.of(args.get(args.indexOf("--outdir") + 1), "input.pdf");
                    Files.writeString(output, "%PDF-local");
                    return "converted";
                };
        OfficePreviewConverter converter =
                new OfficePreviewConverter(properties, executor, () -> true);
        Path work = temp.resolve("local");
        Path input = temp.resolve("local.docx");
        Files.writeString(input, "docx");

        Path result = converter.convert(work, input, work.resolve("input.pdf"), "docx");

        assertTrue(Files.isRegularFile(result));
        assertEquals("soffice", command.get(0));
        assertFalse(command.contains("docker"));
    }
}
