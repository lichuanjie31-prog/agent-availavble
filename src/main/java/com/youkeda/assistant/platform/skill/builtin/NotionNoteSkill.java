package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import com.youkeda.assistant.platform.tool.runtime.AgentToolAllowlistCatalog;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

@Component
@ConditionalOnProperty(name = "agent.note.notion.enabled", havingValue = "true",
        matchIfMissing = true)
public final class NotionNoteSkill implements Skill {
    @Override public String getName() { return "notion-notes"; }
    @Override public String getDescription() { return "连接 Notion 并保存微信对话总结"; }
    @Override public List<String> getBoundTools() {
        return List.of("connectNotion", "getNotionConnectionStatus",
                "disconnectNotion", "saveConversationNote");
    }
    @Override public List<String> getTriggerKeywords() {
        return List.of("notion", "保存笔记", "保存到笔记", "连接笔记", "断开笔记");
    }
    @Override public Set<String> supportedAgentIds() {
        return Set.of(AgentToolAllowlistCatalog.CHAT_AGENT);
    }
    @Override public int getPriority() { return 35; }
    @Override public String getPromptSegment() {
        return """
                ## Notion 对话笔记
                - 用户说“连接 Notion”时调用 connectNotion，并原样展示授权链接。
                - 用户问连接情况时调用 getNotionConnectionStatus。
                - 用户明确说“断开 Notion”时调用 disconnectNotion。
                - 只有用户明确要求“保存笔记”或“保存到 Notion”时，才调用 saveConversationNote；无需再次确认。
                - 用户每一次明确要求保存时都必须实际调用 saveConversationNote，不得因上一次网络或字段错误而直接拒绝重试。
                - 用户给出目标 Notion 数据库 URL 时传入 databaseUrl，否则必须留空并使用自动创建的“微信对话笔记”数据库。
                - 保存内容是结构化总结，不包含逐字聊天记录。首次覆盖最近 24 小时，之后从上次成功保存处继续。
                - 工具失败时如实说明错误，不得声称已经保存。
                """;
    }
}
