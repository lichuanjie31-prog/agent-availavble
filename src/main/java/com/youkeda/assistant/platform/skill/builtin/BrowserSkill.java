package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.List;

/** Chrome DevTools MCP 浏览器操作手册。 */
@Component
public final class BrowserSkill implements Skill {
    private static final List<String> TOOLS = List.of(
            "browserOpen",
            "browserClickText",
            "browserFill",
            "browserReadPage",
            "browserGoBack",
            "browserClose");

    private static final List<String> TRIGGERS = List.of(
            "用浏览器",
            "打开浏览器",
            "打开网页",
            "打开网站",
            "浏览网页",
            "访问网页",
            "访问网站",
            "读取网页",
            "查看当前网页",
            "查看当前页面",
            "查看网页",
            "查看页面",
            "网页内容",
            "页面内容",
            "当前网页",
            "当前页面",
            "点击",
            "点击页面",
            "填写网页",
            "填写",
            "填入",
            "输入框",
            "搜索框输入",
            "搜索输入",
            "返回上一页",
            "回到上一页",
            "浏览器后退",
            "网页后退",
            "关闭浏览器",
            "关闭当前网页",
            "结束浏览器",
            "网页截图",
            "网站截图",
            "验证完成",
            "已完成验证",
            "完成验证",
            "通过验证",
            "登录处理完成",
            "登录完成",
            "已登录",
            "刷新页面",
            "http://",
            "https://");

    private static final List<String> OPEN_ACTIONS = List.of("打开", "访问", "浏览");
    private static final List<String> WEB_TARGETS = List.of("网站", "网页", "网址");
    private static final List<String> INPUT_ACTIONS = List.of("输入", "填写", "填入");
    private static final List<String> INPUT_TARGETS = List.of(
            "搜索", "搜索框", "输入框", "文本框", "表单", "网页", "页面");

    @Override
    public String getName() {
        return "browser";
    }

    @Override
    public String getDescription() {
        return "使用 Chrome DevTools MCP 打开和操作网页";
    }

    @Override
    public List<String> getBoundTools() {
        return TOOLS;
    }

    @Override
    public List<String> getTriggerKeywords() {
        return TRIGGERS;
    }

    @Override
    public boolean supports(String input) {
        if (Skill.super.supports(input)) {
            return true;
        }
        String normalized = input == null ? "" : input.strip().toLowerCase(java.util.Locale.ROOT);
        boolean opensWebTarget = OPEN_ACTIONS.stream().anyMatch(normalized::contains)
                && WEB_TARGETS.stream().anyMatch(normalized::contains);
        boolean fillsPageField = INPUT_ACTIONS.stream().anyMatch(normalized::contains)
                && INPUT_TARGETS.stream().anyMatch(normalized::contains);
        return opensWebTarget || fillsPageField;
    }

    @Override
    public int getPriority() {
        return 35;
    }

    @Override
    public String getPromptSegment() {
        return """
                ## 浏览器工具规则

                1. 用户要求打开、浏览或操作网站时使用 browser 工具，不得调用桌面应用启动工具。
                2. browserOpen 必须使用完整的 HTTP 或 HTTPS 地址。用户未提供地址时，先询问目标网址。
                3. 打开网页后可连续读取页面、点击文字、填写表单或返回上一页，完成全部操作后再回复。
                4. 点击元素时使用页面上完整可见的文字；存在同名元素时传入从 1 开始的序号。
                5. 填写表单时优先使用输入框的可见标签或占位文字。
                6. browserClose 会关闭当前用户的独立会话。用户仅要求查看页面时可以保持会话供后续操作。
                7. 每次浏览器操作完成后，最终回复必须先说明已完成的操作和当前网页标题、地址。
                8. 必须根据工具返回的 pageText 简要描述页面上看到的主要内容，不得编造页面中没有的信息。
                9. 回复结尾主动询问用户下一步需要点击、读取、填写、返回或关闭哪项操作。
                10. 禁止只回复“已完成”或只发送截图。系统会在文字回复之后附加最新页面截图。
                11. 点击页面可见文本时只能调用 browserClickText，不存在 browserClick 工具。
                12. 只有工具返回 success=true 时才能声明操作成功。调用失败时应如实说明错误，不得推测页面已变化。
                13. 工具名称和用法如下，不得创造别名：
                    - browserOpen(url): 打开完整的 HTTP 或 HTTPS 地址。
                    - browserReadPage(): 读取当前页面标题、地址和可访问性快照。
                    - browserClickText(text, occurrence): 点击完整可见文本，occurrence 可选且从 1 开始。
                    - browserFill(label, value): 按输入框的可见标签填写内容，不会自动提交。
                    - browserGoBack(): 返回浏览器历史中的上一页。
                    - browserClose(): 关闭当前用户的独立浏览器会话。
                14. 读取、点击、填写、返回和关闭都依赖已存在的浏览器会话。会话不存在时，请用户先提供网址并调用 browserOpen。
                15. 用户要求在当前页面输入内容时调用 browserFill。不存在 browserType、browserInput 或 browser_fill 工具。
                16. 工具返回 humanVerificationRequired=true 时，立即停止所有自动操作，说明检测到安全验证，并请用户手动完成后回复“验证完成”。
                17. 用户回复“验证完成”“已完成验证”或类似表达时，只调用 browserReadPage 检查当前页面。不得调用 browserOpen，不得重复点击或填写。
                18. 当前工具集没有刷新工具。用户在验证页要求刷新时，提醒其在可见浏览器中手动刷新；验证完成后调用 browserReadPage。
                19. 工具返回 authenticationRequired=true 时，停止自动填写手机号、密码和验证码。请用户手动登录或关闭登录弹窗，并回复“登录处理完成”。
                20. 用户回复“登录处理完成”“登录完成”或“已登录”时，只调用 browserReadPage 检查当前页面，不得重新打开网站。
                """;
    }
}
