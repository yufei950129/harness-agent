package com.harness.agent.service;

import com.harness.agent.config.SandboxProperties;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** 将 Office 文档转换为 PDF 预览，兼容后端运行在容器内且通过 Docker Socket 调用兄弟容器的场景。 */
public class OfficePreviewConverter {

    private static final Logger log = LoggerFactory.getLogger(OfficePreviewConverter.class);

    /** 执行外部命令并返回合并后的输出。 */
    @FunctionalInterface
    interface CommandExecutor {
        String execute(List<String> command, long timeoutSeconds) throws Exception;
    }

    private final SandboxProperties sandboxProperties;
    private final CommandExecutor executor;
    private final BooleanSupplier localSofficeProbe;
    private volatile Boolean localSoffice;

    public OfficePreviewConverter(SandboxProperties sandboxProperties) {
        this(sandboxProperties, OfficePreviewConverter::executeProcess, null);
    }

    /** 供单测替换外部命令执行器。 */
    OfficePreviewConverter(
            SandboxProperties sandboxProperties,
            CommandExecutor executor,
            BooleanSupplier localSofficeProbe) {
        this.sandboxProperties = sandboxProperties;
        this.executor = executor;
        this.localSofficeProbe =
                localSofficeProbe == null ? this::hasLocalSoffice : localSofficeProbe;
    }

    /** 转换输入文件并在 output 生成 PDF；相同缓存已存在时直接返回。 */
    public Path convert(Path work, Path input, Path output, String extension) {
        try {
            Files.createDirectories(work);
            if (isUsable(output)) return output;
            Files.deleteIfExists(output);
            if (localSofficeProbe.getAsBoolean()) {
                convertLocal(input, output, work);
            } else {
                convertDocker(input, output, extension);
            }
            if (!isUsable(output)) {
                throw new IllegalStateException("转换命令已结束，但没有生成 PDF 文件");
            }
            return output;
        } catch (ResponseStatusException error) {
            throw error;
        } catch (Exception error) {
            log.warn(
                    "Office preview conversion failed: file={}, error={}",
                    input.getFileName(),
                    error.getMessage());
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "生成文档预览失败", error);
        }
    }

    /** 判断输出是否为可用的非空 PDF。 */
    public static boolean isUsable(Path output) {
        try {
            return Files.isRegularFile(output) && Files.size(output) > 0;
        } catch (Exception error) {
            return false;
        }
    }

    private void convertLocal(Path input, Path output, Path work) throws Exception {
        executor.execute(
                List.of(
                        "soffice",
                        "--headless",
                        "--convert-to",
                        "pdf",
                        "--outdir",
                        work.toString(),
                        input.toString()),
                120);
    }

    /**
     * 通过 Docker API 在临时容器内转换，再用 docker cp 传输输入输出。
     *
     * <p>不能把后端容器内的临时目录直接作为 {@code docker run -v} 挂载源，因为宿主机 Docker
     * 守护进程看到的是宿主机路径；容器内路径在宿主机通常不存在或不包含输入文件。</p>
     */
    private void convertDocker(Path input, Path output, String extension) throws Exception {
        String container = "harness-preview-" + UUID.randomUUID().toString().replace("-", "");
        String image = sandboxProperties.getDocker().getImage();
        String inputTarget = "/tmp/input." + extension;
        String outputTarget = "/tmp/input.pdf";
        try {
            executor.execute(
                    List.of(
                            "docker",
                            "create",
                            "--name",
                            container,
                            "--network",
                            "none",
                            image,
                            "soffice",
                            "--headless",
                            "--convert-to",
                            "pdf",
                            "--outdir",
                            "/tmp",
                            inputTarget),
                    30);
            executor.execute(
                    List.of("docker", "cp", input.toString(), container + ":" + inputTarget),
                    30);
            executor.execute(List.of("docker", "start", "-a", container), 120);
            executor.execute(
                    List.of("docker", "cp", container + ":" + outputTarget, output.toString()),
                    30);
        } finally {
            try {
                executor.execute(List.of("docker", "rm", "-f", container), 20);
            } catch (Exception cleanupError) {
                log.debug("Failed to remove preview container {}: {}", container, cleanupError.getMessage());
            }
        }
    }

    private boolean hasLocalSoffice() {
        if (localSoffice == null) {
            try {
                CommandResult result = executeDetailed(List.of("soffice", "--version"), 8);
                localSoffice = result.exitCode() == 0;
            } catch (Exception error) {
                localSoffice = false;
            }
        }
        return localSoffice;
    }

    private static String executeProcess(List<String> command, long timeoutSeconds)
            throws Exception {
        CommandResult result = executeDetailed(command, timeoutSeconds);
        if (result.exitCode() != 0) {
            throw new IllegalStateException(
                    "命令执行失败（exit=" + result.exitCode() + "）：" + result.output());
        }
        return result.output();
    }

    private static CommandResult executeDetailed(List<String> command, long timeoutSeconds)
            throws Exception {
        Process process =
                new ProcessBuilder(command).redirectErrorStream(true).start();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Thread reader =
                new Thread(
                        () -> {
                            try (var input = process.getInputStream()) {
                                input.transferTo(output);
                            } catch (Exception ignored) {
                                // 进程被终止时流关闭异常不影响退出码判断。
                            }
                        },
                        "office-preview-log-reader");
        reader.setDaemon(true);
        reader.start();
        boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            process.waitFor(5, TimeUnit.SECONDS);
            reader.join(1000);
            throw new IllegalStateException("文档转换超时");
        }
        reader.join(2000);
        String text = output.toString(StandardCharsets.UTF_8).trim();
        if (text.length() > 4000) text = text.substring(0, 4000);
        return new CommandResult(process.exitValue(), text);
    }

    private record CommandResult(int exitCode, String output) {}
}
