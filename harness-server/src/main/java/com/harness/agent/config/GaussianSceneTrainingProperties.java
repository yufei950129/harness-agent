package com.harness.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 单视频自动生成 3DGS 场景的本机训练配置。 */
@ConfigurationProperties(prefix = "harness.gaussian-scene.training")
public class GaussianSceneTrainingProperties {
    private boolean enabled = true;
    private String distro = "HarnessAgent";
    private String python = "/opt/gsplat-venv/bin/python";
    private String prepareScript = "/mnt/d/gitee/HarnessAgent/services/3dgs-pipeline/process_video.py";
    private String trainScript = "/mnt/d/gitee/HarnessAgent/services/3dgs-pipeline/train_gsplat.py";
    private String workspaceDir = ".work/3dgs-jobs";
    private int maxFrames = 80;
    private int maxWidth = 960;
    private int maxSteps = 1200;
    private int maxPoints = 30000;
    private int maxSplats = 80000;
    private String cameraParams = "";
    private double minRegisteredRatio = 0.25;
    private boolean exclusiveGpu = true;
    /** 线上后端填写本地训练桥地址；留空表示本机直接训练。 */
    private String remoteUrl = "";
    /** 线上后端访问本地训练桥使用的共享令牌。 */
    private String remoteToken = "";
    /** 本机后端暴露训练桥接口时使用的共享令牌；留空时不开放。 */
    private String bridgeToken = "";
    private String openTalkingStopScript = "D:\\gitee\\HarnessAgent\\services\\opentalking\\stop-local.ps1";
    private String openTalkingStartScript = "D:\\gitee\\HarnessAgent\\services\\opentalking\\start-local.ps1";
    private String funAsrStopScript = "D:\\gitee\\HarnessAgent\\services\\fun-asr-nano\\stop-wsl-gpu.ps1";
    private String funAsrStartScript = "D:\\gitee\\HarnessAgent\\services\\fun-asr-nano\\start-wsl-gpu.ps1";

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getDistro() { return distro; }
    public void setDistro(String distro) { this.distro = distro; }
    public String getPython() { return python; }
    public void setPython(String python) { this.python = python; }
    public String getPrepareScript() { return prepareScript; }
    public void setPrepareScript(String prepareScript) { this.prepareScript = prepareScript; }
    public String getTrainScript() { return trainScript; }
    public void setTrainScript(String trainScript) { this.trainScript = trainScript; }
    public String getWorkspaceDir() { return workspaceDir; }
    public void setWorkspaceDir(String workspaceDir) { this.workspaceDir = workspaceDir; }
    public int getMaxFrames() { return maxFrames; }
    public void setMaxFrames(int maxFrames) { this.maxFrames = maxFrames; }
    public int getMaxWidth() { return maxWidth; }
    public void setMaxWidth(int maxWidth) { this.maxWidth = maxWidth; }
    public int getMaxSteps() { return maxSteps; }
    public void setMaxSteps(int maxSteps) { this.maxSteps = maxSteps; }
    public int getMaxPoints() { return maxPoints; }
    public void setMaxPoints(int maxPoints) { this.maxPoints = maxPoints; }
    public int getMaxSplats() { return maxSplats; }
    public void setMaxSplats(int maxSplats) { this.maxSplats = maxSplats; }
    public String getCameraParams() { return cameraParams; }
    public void setCameraParams(String cameraParams) { this.cameraParams = cameraParams; }
    public double getMinRegisteredRatio() { return minRegisteredRatio; }
    public void setMinRegisteredRatio(double value) { this.minRegisteredRatio = value; }
    public boolean isExclusiveGpu() { return exclusiveGpu; }
    public void setExclusiveGpu(boolean exclusiveGpu) { this.exclusiveGpu = exclusiveGpu; }
    public boolean hasRemoteTraining() { return remoteUrl != null && !remoteUrl.isBlank(); }
    public String getRemoteUrl() { return remoteUrl; }
    public void setRemoteUrl(String value) { this.remoteUrl = value; }
    public String getRemoteToken() { return remoteToken; }
    public void setRemoteToken(String value) { this.remoteToken = value; }
    public String getBridgeToken() { return bridgeToken; }
    public void setBridgeToken(String value) { this.bridgeToken = value; }
    public String getOpenTalkingStopScript() { return openTalkingStopScript; }
    public void setOpenTalkingStopScript(String value) { this.openTalkingStopScript = value; }
    public String getOpenTalkingStartScript() { return openTalkingStartScript; }
    public void setOpenTalkingStartScript(String value) { this.openTalkingStartScript = value; }
    public String getFunAsrStopScript() { return funAsrStopScript; }
    public void setFunAsrStopScript(String value) { this.funAsrStopScript = value; }
    public String getFunAsrStartScript() { return funAsrStartScript; }
    public void setFunAsrStartScript(String value) { this.funAsrStartScript = value; }
}
