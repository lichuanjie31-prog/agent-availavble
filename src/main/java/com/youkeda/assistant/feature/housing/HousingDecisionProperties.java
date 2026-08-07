package com.youkeda.assistant.feature.housing;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * 租房/购房决策 Loop 配置
 */
@Validated
@ConfigurationProperties(prefix = "agent.loop.housing-decision")
public class HousingDecisionProperties {

    /**
     * 是否启用该 Loop
     */
    private boolean enabled = false;

    /**
     * 最大执行步骤数
     */
    @Min(1)
    @Max(50)
    private int maxSteps = 20;

    /**
     * 单次 Loop 执行超时时间
     */
    private Duration timeout = Duration.ofSeconds(60);

    /**
     * 工具调用最大重试次数
     */
    @Min(0)
    @Max(5)
    private int maxRetries = 2;

    /**
     * 通勤时间容忍上限，单位分钟
     */
    @Min(1)
    @Max(180)
    private int commuteLimitMinutes = 60;

    /**
     * 默认城市
     */
    @NotBlank
    private String defaultCity = "杭州";

    /**
     * 周边搜索半径，单位米
     */
    @Min(100)
    @Max(20000)
    private int surroundingRadius = 2000;

    /**
     * 是否默认生成文档报告
     */
    private boolean defaultExportDocument = false;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getMaxSteps() {
        return maxSteps;
    }

    public void setMaxSteps(int maxSteps) {
        this.maxSteps = maxSteps;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public void setTimeout(Duration timeout) {
        this.timeout = timeout;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public void setMaxRetries(int maxRetries) {
        this.maxRetries = maxRetries;
    }

    public int getCommuteLimitMinutes() {
        return commuteLimitMinutes;
    }

    public void setCommuteLimitMinutes(int commuteLimitMinutes) {
        this.commuteLimitMinutes = commuteLimitMinutes;
    }

    public String getDefaultCity() {
        return defaultCity;
    }

    public void setDefaultCity(String defaultCity) {
        this.defaultCity = defaultCity;
    }

    public int getSurroundingRadius() {
        return surroundingRadius;
    }

    public void setSurroundingRadius(int surroundingRadius) {
        this.surroundingRadius = surroundingRadius;
    }

    public boolean isDefaultExportDocument() {
        return defaultExportDocument;
    }

    public void setDefaultExportDocument(boolean defaultExportDocument) {
        this.defaultExportDocument = defaultExportDocument;
    }
}
