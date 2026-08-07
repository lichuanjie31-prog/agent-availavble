package com.youkeda.assistant.infrastructure.mcp.recruitment;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** 招聘场景使用的官方 Playwright MCP 进程配置。 */
@Component
@ConfigurationProperties(prefix = "agent.recruitment.playwright-mcp")
public class PlaywrightMcpProperties {

    private String command = "cmd.exe";
    private String npxCommand = "npx.cmd";
    private String packageSpec = "@playwright/mcp@0.0.78";
    private String browser = "msedge";
    private String npmCache = ".data/npm-cache";
    private String runtimeDirectory = ".data/playwright-mcp";
    private Duration timeout = Duration.ofSeconds(90);
    private int maxResponseChars = 30_000;

    public String getCommand() {
        return command;
    }

    public void setCommand(String command) {
        this.command = command;
    }

    public String getNpxCommand() {
        return npxCommand;
    }

    public void setNpxCommand(String npxCommand) {
        this.npxCommand = npxCommand;
    }

    public String getPackageSpec() {
        return packageSpec;
    }

    public void setPackageSpec(String packageSpec) {
        this.packageSpec = packageSpec;
    }

    public String getBrowser() {
        return browser;
    }

    public void setBrowser(String browser) {
        this.browser = browser;
    }

    public String getNpmCache() {
        return npmCache;
    }

    public void setNpmCache(String npmCache) {
        this.npmCache = npmCache;
    }

    public String getRuntimeDirectory() {
        return runtimeDirectory;
    }

    public void setRuntimeDirectory(String runtimeDirectory) {
        this.runtimeDirectory = runtimeDirectory;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public void setTimeout(Duration timeout) {
        this.timeout = timeout;
    }

    public int getMaxResponseChars() {
        return maxResponseChars;
    }

    public void setMaxResponseChars(int maxResponseChars) {
        this.maxResponseChars = maxResponseChars;
    }
}
