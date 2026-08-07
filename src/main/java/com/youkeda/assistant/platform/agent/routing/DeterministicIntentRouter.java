package com.youkeda.assistant.platform.agent.routing;

import com.youkeda.assistant.feature.housing.graph.HousingDecisionGraphDefinition;
import com.youkeda.assistant.feature.learning.studycoach.StudyCoachAgentLoop;
import com.youkeda.assistant.feature.travel.guide.graph.TravelGuideGraphDefinition;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.runtime.internal.AgentDefinitionCatalog;

import java.util.List;
import java.util.Locale;

/** 使用领域组合特征进行互斥路由，避免单个通用词决定 Agent。 */
public final class DeterministicIntentRouter implements IntentRouter {
    @Override
    public IntentDecision route(AgentRequest request) {
        String text = request.text().toLowerCase(Locale.ROOT);
        if (rideHailing(text)) return decision("ride-hailing",
                AgentDefinitionCatalog.CHAT_AGENT, 0.95, "ride-hailing-features");
        if (housing(text)) return decision("housing-decision",
                HousingDecisionGraphDefinition.ID, 0.95, "housing-domain-features");
        if (learning(text)) return decision("study-coach",
                StudyCoachAgentLoop.ID, 0.95, "learning-domain-features");
        if (travel(text)) return decision("travel-guide",
                TravelGuideGraphDefinition.ID, 0.90, "travel-domain-features");
        if (knowledge(text)) return decision("knowledge-search",
                AgentDefinitionCatalog.CHAT_AGENT, 0.85, "knowledge-domain-features");
        if (approval(text)) return decision("lark-approval",
                AgentDefinitionCatalog.CHAT_AGENT, 0.88, "lark-approval-features");
        return decision("general-chat", AgentDefinitionCatalog.CHAT_AGENT,
                0.50, "default-route");
    }

    private static boolean learning(String text) {
        return any(text, "学习计划", "学习路线", "职业路线", "成长路线", "复习计划", "学习任务",
                "学习进度", "学习打卡", "督学", "课程计划");
    }

    private static boolean housing(String text) {
        return any(text, "租房", "买房", "房价", "楼盘", "房源", "首付", "房贷",
                "学区房", "合租", "整租", "两居", "一居")
                || any(text, "预算", "通勤", "离地铁近")
                && any(text, "住房", "房", "公寓", "居住");
    }

    private static boolean travel(String text) {
        boolean domain = any(text, "旅游", "旅行", "出游", "景点", "门票", "酒店",
                "航班", "机票", "火车票", "高铁", "自由行", "一日游", "两日游", "三日游");
        boolean planning = any(text, "行程", "攻略", "怎么玩", "怎么去", "交通路线");
        boolean colloquialTrip = text.contains("去") && text.contains("玩")
                && any(text, "天", "周末", "十一", "国庆", "假期");
        boolean transitStructure = text.matches(".*从\\s*.+?\\s*(?:到|至)\\s*.+")
                && any(text, "怎么走", "走么走", "路线", "公交", "地铁", "交通", "步行", "驾车", "打车");
        return domain || (planning || colloquialTrip || transitStructure) && !learning(text);
    }

    private static boolean rideHailing(String text) {
        return any(text, "滴滴", "打车", "叫车", "网约车", "出租车");
    }

    private static boolean knowledge(String text) {
        return any(text, "文件", "文档", "知识库", "上传", "原文", "文中", "资料",
                "培养方案", "毕业要求", "多少学分", "课程要求");
    }

    private static boolean approval(String text) {
        return any(text, "审批", "提审批", "加班", "报销", "申请", "请假", "请个假",
                "确认提交", "提交审批", "确认加班", "确认报销",
                "报修", "bug反馈", "bug 反馈");
    }

    private static boolean any(String text, String... keywords) {
        return List.of(keywords).stream().anyMatch(text::contains);
    }

    private static IntentDecision decision(
            String intent, String agentId, double confidence, String reason) {
        return new IntentDecision(intent, agentId, confidence, reason);
    }
}
