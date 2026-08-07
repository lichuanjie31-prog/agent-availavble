package com.youkeda.assistant.feature.housing.graph;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus;
import com.youkeda.assistant.platform.agent.workflow.graph.AgentNode;
import com.youkeda.assistant.platform.agent.workflow.graph.NodeOutcome;
import com.youkeda.assistant.feature.housing.HousingDecisionState;
import com.youkeda.assistant.feature.housing.node.CollectSurroundingNode;
import com.youkeda.assistant.feature.housing.node.CollectTransitNode;
import com.youkeda.assistant.feature.housing.node.GenerateReportNode;
import com.youkeda.assistant.feature.housing.node.ParseInputNode;
import com.youkeda.assistant.feature.housing.node.ScoreCandidateNode;
import com.youkeda.assistant.feature.housing.tool.HousingCandidate;
import com.youkeda.assistant.feature.chat.tool.search.WebSearchTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 将住房决策领域节点适配为全局状态图节点。
 */
final class HousingGraphNodes {

    static final String PARSE = "housing_parse";
    static final String WAIT_INPUT = "housing_wait_input";
    static final String SEARCH_HOUSING = "housing_search";
    static final String SURROUNDING = "housing_collect_surrounding";
    static final String TRANSIT = "housing_collect_transit";
    static final String SCORE = "housing_score";
    static final String REPORT = "housing_report";
    static final String NEXT = "next";
    static final String NEED_INPUT = "need_input";
    static final String INPUT_RECEIVED = "input_received";
    static final String SEARCH_NEEDED = "search_needed";

    private static final Logger log = LoggerFactory.getLogger(HousingGraphNodes.class);
    private static final Pattern RENT_EXTRACT = Pattern.compile("(\\d+)\\s*(?:元|块)(?:/月|\\s*每月)?");
    private static final Pattern AREA_EXTRACT = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:平|㎡|平方米)");

    private HousingGraphNodes() {
    }

    static AgentNode<HousingDecisionState> parse(ParseInputNode delegate) {
        return adapting(PARSE, delegate::execute);
    }

    static AgentNode<HousingDecisionState> waitInput() {
        return node(WAIT_INPUT, (context, state) -> {
            if (!WAIT_INPUT.equals(state.getCurrentStep())) {
                state.setCurrentStep(WAIT_INPUT);
                return NodeOutcome.waitForInput(state, state.getPendingQuestion());
            }
            String previous = state.getInput() == null ? "" : state.getInput();
            state.setInput(previous + "\n" + context.event().input());
            state.setStatus(AgentLoopStatus.COMPLETED);
            return NodeOutcome.continueWith(state, INPUT_RECEIVED);
        });
    }

    static AgentNode<HousingDecisionState> searchHousing(WebSearchTool webSearchTool) {
        return node(SEARCH_HOUSING, (context, state) -> {
            String city = state.getCity() != null ? state.getCity() : "杭州";
            BigDecimal budget = state.getBudget();
            String budgetStr = budget != null ? budget.intValue() + "元" : "";
            boolean purchase = isPurchase(state.getInput());
            String housingType = purchase ? "买房 新房 二手房 小区房价" : "租房推荐";
            String query = city + housingType
                    + (budgetStr.isEmpty() ? "" : " " + budgetStr + "以内");
            log.info("自动搜索房源: query={}", query);
            String raw;
            try {
                raw = webSearchTool.searchWeb(query, null, 8);
            } catch (Exception e) {
                log.warn("房源搜索失败", e);
                raw = "";
            }
            List<HousingCandidate> candidates = parseCandidatesFromSearch(raw, city);
            if (candidates.isEmpty()) {
                return NodeOutcome.fail(state, "未找到符合条件的房源信息，请手动提供房源详情。");
            }
            state.setCandidates(candidates);
            if (state.getTargetAddress() == null || state.getTargetAddress().isBlank()) {
                state.setTargetAddress(city + "市中心");
            }
            return NodeOutcome.continueWith(state, NEXT);
        });
    }

    private static boolean isPurchase(String input) {
        return input != null && (input.contains("买房") || input.contains("购房")
                || input.contains("新房") || input.contains("二手房"));
    }

    private static List<HousingCandidate> parseCandidatesFromSearch(String raw, String city) {
        List<HousingCandidate> candidates = new ArrayList<>();
        if (raw == null || raw.isBlank()) return candidates;
        // 按行拆分，尝试从搜索结果中提取房源
        String[] lines = raw.split("[\\n；;]");
        int index = 0;
        for (String line : lines) {
            line = line.trim();
            if (line.length() < 8) continue;
            if (!containsHousingSignal(line)) continue;
            String id = String.valueOf((char) ('A' + index));
            String name = extractName(line);
            BigDecimal rent = extractRent(line);
            BigDecimal area = extractArea(line);
            if (name != null) {
                candidates.add(new HousingCandidate(id, name, city, rent, area, "", List.of()));
                index++;
            }
            if (candidates.size() >= 5) break;  // 最多 5 个候选
        }
        return candidates;
    }

    private static boolean containsHousingSignal(String text) {
        return text.contains("元") || text.contains("租") || text.contains("小区")
                || text.contains("公寓") || text.contains("房源") || text.contains("整租")
                || text.contains("合租") || text.contains("月");
    }

    private static String extractName(String line) {
        // 取逗号/空格前的前缀作为名称
        String cleaned = line.replaceAll("^\\d+[\\.、]\\s*", "").trim();
        int cut = Math.min(
                cleaned.indexOf("，") > 0 ? cleaned.indexOf("，") : cleaned.length(),
                Math.min(cleaned.indexOf(",") > 0 ? cleaned.indexOf(",") : cleaned.length(),
                        cleaned.indexOf(" ") > 0 ? cleaned.indexOf(" ") : cleaned.length()));
        String name = cleaned.substring(0, Math.min(cut, 20)).trim();
        return name.isEmpty() ? null : name;
    }

    private static BigDecimal extractRent(String text) {
        Matcher m = RENT_EXTRACT.matcher(text);
        return m.find() ? new BigDecimal(m.group(1)) : null;
    }

    private static BigDecimal extractArea(String text) {
        Matcher m = AREA_EXTRACT.matcher(text);
        return m.find() ? new BigDecimal(m.group(1)) : null;
    }

    static AgentNode<HousingDecisionState> surrounding(
            CollectSurroundingNode delegate) {
        return adapting(SURROUNDING, delegate::execute);
    }

    static AgentNode<HousingDecisionState> transit(CollectTransitNode delegate) {
        return adapting(TRANSIT, delegate::execute);
    }

    static AgentNode<HousingDecisionState> score(ScoreCandidateNode delegate) {
        return adapting(SCORE, delegate::execute);
    }

    static AgentNode<HousingDecisionState> report(GenerateReportNode delegate) {
        return node(REPORT, (context, state) -> {
            HousingDecisionState updated = delegate.execute(state);
            if (updated.getStatus() == AgentLoopStatus.FAILED) {
                return NodeOutcome.fail(updated, failure(updated));
            }
            return NodeOutcome.complete(updated, updated.getOutput(), 0);
        });
    }

    private static AgentNode<HousingDecisionState> adapting(
            String id, StateAction action) {
        return node(id, (context, state) -> {
            HousingDecisionState updated = action.execute(state);
            if (updated.getStatus() == AgentLoopStatus.PAUSED) {
                if ("SEARCH_NEEDED".equals(updated.getCurrentStep())) {
                    return NodeOutcome.continueWith(updated, SEARCH_NEEDED);
                }
                return NodeOutcome.continueWith(updated, NEED_INPUT);
            }
            if (updated.getStatus() == AgentLoopStatus.FAILED) {
                return NodeOutcome.fail(updated, failure(updated));
            }
            return NodeOutcome.continueWith(updated, NEXT);
        });
    }

    private static AgentNode<HousingDecisionState> node(
            String id, NodeAction action) {
        return new AgentNode<>() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public NodeOutcome<HousingDecisionState> execute(
                    NodeContext context, HousingDecisionState state) {
                return action.execute(context, state);
            }
        };
    }

    private static String failure(HousingDecisionState state) {
        return state.getErrors().isEmpty()
                ? "住房决策执行失败" : String.join("；", state.getErrors());
    }

    @FunctionalInterface
    private interface StateAction {
        HousingDecisionState execute(HousingDecisionState state);
    }

    @FunctionalInterface
    private interface NodeAction {
        NodeOutcome<HousingDecisionState> execute(
                AgentNode.NodeContext context, HousingDecisionState state);
    }
}
