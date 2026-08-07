package com.youkeda.assistant.infrastructure.mcp.browser.runtime;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrowserVerificationDetectorTest {
    private final BrowserVerificationDetector detector = new BrowserVerificationDetector();

    @Test
    void detectsBaiduHumanVerificationPage() {
        assertTrue(detector.requiresHuman(
                "https://wappass.baidu.com/static/captcha/tuxing_v2.html?logid=1",
                "百度安全验证",
                "请完成下方验证后继续操作 拖动左侧滑块使图片为正"));
    }

    @Test
    void acceptsOrdinarySearchResults() {
        assertFalse(detector.requiresHuman(
                "https://www.baidu.com/s?wd=test", "百度搜索", "搜索结果"));
    }

    @Test
    void detectsLoginDialogSeparatelyFromCaptcha() {
        String snapshot = "登录后免费畅享高清视频 扫码登录 验证码登录 密码登录 请输入手机号";

        assertTrue(detector.requiresAuthentication("抖音精选电脑版", snapshot));
        assertFalse(detector.requiresHuman("https://www.douyin.com/jingxuan",
                "抖音精选电脑版", snapshot));
    }
}
