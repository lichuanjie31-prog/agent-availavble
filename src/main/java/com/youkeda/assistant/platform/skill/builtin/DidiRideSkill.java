package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import com.youkeda.assistant.platform.tool.runtime.AgentToolAllowlistCatalog;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/** 仅在用户明确表达打车意图时启用滴滴 MCP 工具链。 */
@Component
@ConditionalOnProperty(name = "agent.didi.mcp.enabled", havingValue = "true")
public final class DidiRideSkill implements Skill {

    @Override public String getName() { return "ride-hailing"; }

    @Override public String getDescription() {
        return "滴滴地点搜索、价格预估和 App 打车链接";
    }

    @Override public List<String> getBoundTools() {
        return List.of("searchDidiPlace", "estimateDidiRide",
                "generateDidiRideAppLink");
    }

    @Override public List<String> getTriggerKeywords() {
        return List.of("滴滴", "打车", "叫车", "网约车", "出租车");
    }

    @Override public Set<String> supportedAgentIds() {
        return Set.of(AgentToolAllowlistCatalog.CHAT_AGENT);
    }

    @Override public int getPriority() { return 80; }

    @Override public String getPromptSegment() {
        return """
            ## 滴滴打车流程
            1. 只有用户明确提到滴滴、打车、叫车、网约车或出租车时执行本流程
            2. 缺少起点、终点或城市时，先询问用户
            3. 分别调用 searchDidiPlace 搜索起点和终点，不得猜测坐标
            4. 多个候选地点无法确定时，列出候选并等待用户确认
            5. 地点明确后调用 estimateDidiRide，向用户展示车型和预估价格
            6. 同一轮调用 generateDidiRideAppLink 并展示返回的完整链接
            6.1 所有打车链接必须来自 generateDidiRideAppLink 的真实返回值，必须原样输出完整链接，禁止猜测、缩写或编造链接
            7. 用户未指定车型时，productCategory 留空，让用户进入滴滴后选择车型
            8. 用户明确指定车型时，只使用价格预估返回的 productCategory
            9. 当前工具只生成 App 链接，不得声称已经创建订单
            10. 工具返回 terminal=true 时停止调用并直接解释原因
            """;
    }
}
