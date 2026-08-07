package com.youkeda.assistant.infrastructure.mcp.browser.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "agent.browser")
public class BrowserProperties {
    private boolean enabled = true;
    private boolean headless = true;
    private String command = "npx";
    private String packageName = "chrome-devtools-mcp@1.6.0";
    private boolean isolated = true;
    private Duration startupTimeout = Duration.ofSeconds(60);
    private Duration navigationTimeout = Duration.ofSeconds(20);
    private Duration actionTimeout = Duration.ofSeconds(10);
    private Duration sessionTimeout = Duration.ofMinutes(15);
    private int maxPageText = 20_000;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isHeadless() {
        return headless;
    }

    public void setHeadless(boolean headless) {
        this.headless = headless;
    }

    public String getCommand() {
        return command;
    }

    public void setCommand(String command) {
        this.command = command;
    }

    public String getPackageName() {
        return packageName;
    }

    public void setPackageName(String packageName) {
        this.packageName = packageName;
    }

    public boolean isIsolated() {
        return isolated;
    }

    public void setIsolated(boolean isolated) {
        this.isolated = isolated;
    }

    public Duration getStartupTimeout() {
        return startupTimeout;
    }

    public void setStartupTimeout(Duration startupTimeout) {
        this.startupTimeout = startupTimeout;
    }

    public Duration getNavigationTimeout() {
        return navigationTimeout;
    }

    public void setNavigationTimeout(Duration navigationTimeout) {
        this.navigationTimeout = navigationTimeout;
    }

    public Duration getActionTimeout() {
        return actionTimeout;
    }

    public void setActionTimeout(Duration actionTimeout) {
        this.actionTimeout = actionTimeout;
    }

    public Duration getSessionTimeout() {
        return sessionTimeout;
    }

    public void setSessionTimeout(Duration sessionTimeout) {
        this.sessionTimeout = sessionTimeout;
    }

    public int getMaxPageText() {
        return maxPageText;
    }

    public void setMaxPageText(int maxPageText) {
        this.maxPageText = maxPageText;
    }
}
