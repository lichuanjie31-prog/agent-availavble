package com.youkeda.assistant.infrastructure.mcp.browser.runtime;

import com.youkeda.assistant.infrastructure.mcp.browser.client.BrowserMcpClient;
import com.youkeda.assistant.infrastructure.mcp.browser.client.BrowserMcpClientFactory;
import com.youkeda.assistant.infrastructure.mcp.browser.config.BrowserProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

class BrowserRuntimeTest {
    private final BrowserProperties properties = new BrowserProperties();
    private final BrowserMcpClientFactory factory = mock(BrowserMcpClientFactory.class);
    private final BrowserMcpClient client = mock(BrowserMcpClient.class);
    private final BrowserRuntime runtime =
            new BrowserRuntime(properties, new BrowserSecurityPolicy(), factory);

    @BeforeEach
    void keepMockClientAlive() {
        when(client.isAlive()).thenReturn(true);
    }

    @AfterEach
    void shutdown() {
        runtime.shutdown();
    }

    @Test
    void navigatesThroughChromeDevToolsMcpAndCapturesAttachedImage() {
        when(factory.create()).thenReturn(client);
        when(client.callTool(eq("take_snapshot"), anyMap())).thenReturn("""
                ## Page content
                uid=1_0 RootWebArea "Example Domain" url="https://example.com/"
                  uid=1_1 heading "Example Domain" level="1"
                """);
        when(client.callToolForImage(eq("take_screenshot"), anyMap()))
                .thenReturn(new byte[]{1, 2, 3});

        BrowserOperation operation = runtime.open("account:user", "https://example.com/");

        verify(client).callTool("navigate_page", Map.of(
                "type", "url",
                "url", "https://example.com/",
                "timeout", properties.getNavigationTimeout().toMillis()),
                properties.getNavigationTimeout().plusSeconds(5));
        assertEquals("Example Domain", operation.title());
        assertArrayEquals(new byte[]{1, 2, 3}, operation.screenshot());
    }

    @Test
    void clicksExactVisibleTextThroughChromeDevToolsMcp() {
        String snapshot = """
                ## Page content
                uid=1_0 RootWebArea "Example" url="https://example.com/"
                  uid=1_1 link "Open details" url="https://example.com/details"
                """;
        String updatedSnapshot = """
                ## Page content
                uid=2_0 RootWebArea "Details" url="https://example.com/details"
                  uid=2_1 heading "Details" level="1"
                """;
        when(factory.create()).thenReturn(client);
        when(client.callTool(eq("take_snapshot"), anyMap())).thenReturn(snapshot);
        when(client.callTool("click", Map.of(
                "uid", "1_1", "includeSnapshot", true))).thenReturn(updatedSnapshot);
        when(client.callToolForImage(eq("take_screenshot"), anyMap()))
                .thenReturn(new byte[]{4, 5, 6});
        runtime.open("account:user", "https://example.com/");

        BrowserOperation operation = runtime.clickText(
                "account:user", "Open details", null);

        verify(client).callTool("click", Map.of(
                "uid", "1_1", "includeSnapshot", true));
        assertEquals("https://example.com/details", operation.url());
        assertEquals("Details", operation.title());
    }

    @Test
    void readsChromeErrorPageWithoutTreatingItAsUserNavigation() {
        String publicPage = """
                uid=1_0 RootWebArea "Example" url="https://example.com/"
                """;
        String errorPage = """
                uid=2_0 RootWebArea "Page unavailable" url="chrome-error://chromewebdata/"
                  uid=2_1 heading "Page unavailable" level="1"
                """;
        when(factory.create()).thenReturn(client);
        when(client.callTool(eq("take_snapshot"), anyMap()))
                .thenReturn(publicPage, errorPage);
        when(client.callToolForImage(eq("take_screenshot"), anyMap()))
                .thenReturn(new byte[]{7});
        runtime.open("account:user", "https://example.com/");

        BrowserOperation operation = runtime.readPage("account:user");

        assertEquals("chrome-error://chromewebdata/", operation.url());
        assertEquals("Page unavailable", operation.title());
    }

    @Test
    void fillsFieldGoesBackAndClosesExistingSession() {
        String page = """
                uid=1_0 RootWebArea "Search" url="https://example.com/"
                  uid=1_1 textbox "Search"
                """;
        String filledPage = """
                uid=2_0 RootWebArea "Search" url="https://example.com/"
                  uid=2_1 textbox "Search" value="Java"
                """;
        when(factory.create()).thenReturn(client);
        when(client.callTool(eq("take_snapshot"), anyMap())).thenReturn(page);
        when(client.callTool("fill", Map.of(
                "uid", "1_1", "value", "Java", "includeSnapshot", true)))
                .thenReturn(filledPage);
        when(client.callToolForImage(eq("take_screenshot"), anyMap()))
                .thenReturn(new byte[]{8});
        runtime.open("account:user", "https://example.com/");

        BrowserOperation filled = runtime.fillLabel("account:user", "Search", "Java");
        BrowserOperation back = runtime.goBack("account:user");
        BrowserOperation closed = runtime.close("account:user");

        verify(client).callTool("fill", Map.of(
                "uid", "1_1", "value", "Java", "includeSnapshot", true));
        verify(client).callTool("navigate_page", Map.of(
                "type", "back", "timeout", properties.getNavigationTimeout().toMillis()),
                properties.getNavigationTimeout());
        verify(client).close();
        assertEquals("填写“Search”", filled.action());
        assertEquals("返回上一页", back.action());
        assertEquals("关闭浏览器会话", closed.action());
    }

    @Test
    void replacesDeadMcpClientWhenOpeningAnotherPage() {
        BrowserMcpClient replacement = mock(BrowserMcpClient.class);
        String firstPage = "uid=1_0 RootWebArea \"First\" url=\"https://example.com/\"";
        String secondPage = "uid=2_0 RootWebArea \"Second\" url=\"https://example.org/\"";
        when(factory.create()).thenReturn(client, replacement);
        when(client.callTool(eq("take_snapshot"), anyMap())).thenReturn(firstPage);
        when(client.callToolForImage(eq("take_screenshot"), anyMap())).thenReturn(new byte[]{1});
        when(client.isAlive()).thenReturn(false);
        when(replacement.callTool(eq("take_snapshot"), anyMap())).thenReturn(secondPage);
        when(replacement.callToolForImage(eq("take_screenshot"), anyMap()))
                .thenReturn(new byte[]{2});

        runtime.open("account:user", "https://example.com/");
        BrowserOperation operation = runtime.open("account:user", "https://example.org/");

        verify(client).close();
        assertEquals("Second", operation.title());
    }

    @Test
    void returnsPageStateWhenScreenshotIsUnavailable() {
        when(factory.create()).thenReturn(client);
        when(client.callTool(eq("take_snapshot"), anyMap())).thenReturn("""
                uid=1_0 RootWebArea "Douyin" url="https://www.douyin.com/jingxuan"
                  uid=1_1 dialog "登录后免费畅享高清视频"
                  uid=1_2 StaticText "扫码登录"
                """);
        doThrow(new IllegalStateException("截图响应缺少图片"))
                .when(client).callToolForImage(eq("take_screenshot"), anyMap());

        BrowserOperation operation = runtime.open(
                "account:user", "https://www.douyin.com/jingxuan");

        assertEquals("Douyin", operation.title());
        assertEquals(0, operation.screenshot().length);
        org.junit.jupiter.api.Assertions.assertTrue(operation.authenticationRequired());
    }
}
