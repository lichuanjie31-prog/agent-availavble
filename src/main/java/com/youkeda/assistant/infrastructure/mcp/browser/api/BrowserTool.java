package com.youkeda.assistant.infrastructure.mcp.browser.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.infrastructure.mcp.browser.delivery.BrowserScreenshotStore;
import com.youkeda.assistant.infrastructure.mcp.browser.runtime.BrowserOperation;
import com.youkeda.assistant.infrastructure.mcp.browser.runtime.BrowserRuntime;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContext;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContextHolder;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.function.Function;

@Component
@ToolBean
public final class BrowserTool {
    private static final Logger log = LoggerFactory.getLogger(BrowserTool.class);
    private static final String REQUEST_RULE = "可以连续调用多个 browser 工具完成用户的本次请求。"
            + "所有操作完成后，说明当前工作状态和页面主要内容，并询问下一步操作。"
            + "系统会在文字回复后附加最终页面截图。";

    private final BrowserRuntime runtime;
    private final BrowserScreenshotStore screenshotStore;
    private final ObjectMapper objectMapper;

    public BrowserTool(BrowserRuntime runtime,
                       BrowserScreenshotStore screenshotStore,
                       ObjectMapper objectMapper) {
        this.runtime = runtime;
        this.screenshotStore = screenshotStore;
        this.objectMapper = objectMapper;
    }

    @Tool("使用独立的 Chrome DevTools MCP 会话打开网站或网页，返回页面标题和可访问性快照。"
            + "用户要求打开B站、视频网站或其他网站时调用。不得调用桌面应用启动工具。"
            + REQUEST_RULE)
    public String browserOpen(@P("完整的 HTTP 或 HTTPS 网页地址") String url) {
        return execute(context -> runtime.open(context.userId(), url));
    }

    @Tool("点击当前 Chrome 页面中可见文本完全匹配的元素。存在多个同名元素时可指定序号。" + REQUEST_RULE)
    public String browserClickText(
            @P("要点击的元素可见文本") String text,
            @P(value = "同名可见元素序号，从1开始，不传时点击第1个", required = false)
            Integer occurrence) {
        return execute(context -> runtime.clickText(context.userId(), text, occurrence));
    }

    @Tool("在当前 Chrome 页面填写表单元素，优先匹配可访问性标签。" + REQUEST_RULE)
    public String browserFill(
            @P("输入框关联的可见标签") String label,
            @P("需要填写的内容") String value) {
        return execute(context -> runtime.fillLabel(context.userId(), label, value));
    }

    @Tool("读取当前 Chrome 页面的标题、地址和可访问性快照。" + REQUEST_RULE)
    public String browserReadPage() {
        return execute(context -> runtime.readPage(context.userId()));
    }

    @Tool("让当前用户的 Chrome 页面返回上一页。" + REQUEST_RULE)
    public String browserGoBack() {
        return execute(context -> runtime.goBack(context.userId()));
    }

    @Tool("保留最后页面截图并关闭当前用户独立的 Chrome DevTools MCP 会话。" + REQUEST_RULE)
    public String browserClose() {
        return execute(context -> runtime.close(context.userId()));
    }

    private String execute(Function<ToolExecutionContext, BrowserOperation> action) {
        try {
            ToolExecutionContext context = ToolExecutionContextHolder.require();
            BrowserOperation operation = action.apply(context);
            boolean screenshotQueued = operation.screenshot() != null
                    && operation.screenshot().length > 0;
            if (screenshotQueued) {
                screenshotStore.save(
                        context.userId(), operation.screenshot(), operation.action());
            }
            return json(BrowserResult.completed(
                    operation.action(), operation.url(), operation.title(), operation.pageText(),
                    operation.humanVerificationRequired(), operation.authenticationRequired(),
                    screenshotQueued));
        } catch (Exception exception) {
            log.warn("浏览器工具执行失败: {}", exception.getMessage());
            throw new IllegalStateException(safeMessage(exception), exception);
        }
    }

    private String json(BrowserResult result) {
        try {
            return objectMapper.writeValueAsString(result);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("浏览器结果序列化失败", exception);
        }
    }

    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? "未知错误" : message;
    }
}
