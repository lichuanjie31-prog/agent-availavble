package com.youkeda.assistant.feature.housing.node;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus;
import com.youkeda.assistant.feature.housing.HousingDecisionState;
import com.youkeda.assistant.feature.housing.tool.HousingCandidate;
import com.youkeda.assistant.feature.housing.tool.HousingCriterion;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 输入解析节点
 */
@Component
public class ParseInputNode {

    private static final Pattern RENT_PATTERN = Pattern.compile("(\\d+)[\\s/]*(?:元|块|月|\\/月)?");
    private static final Pattern AREA_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)[\\s]*(?:平|平方米|平米|㎡)");
    private static final Pattern BUDGET_PATTERN = Pattern.compile("预算[\\s:：]*(\\d+)[\\s]*(?:元|块|以内|内)?");
    private static final Pattern COMPANY_PATTERN = Pattern.compile("公司[在是于]?[\\s:：]*([^，。；;\\n]{2,50})");

    public HousingDecisionState execute(HousingDecisionState state) {
        state.setCurrentStep("PARSE_INPUT");
        state.incrementStep();

        String input = state.getInput();
        if (input == null || input.isBlank()) {
            return pause(state, "请输入您想对比的房源信息、公司地址和预算。");
        }

        try {
            List<HousingCandidate> candidates = parseCandidates(input);
            String targetAddress = parseTargetAddress(input);
            BigDecimal budget = parseBudget(input);
            List<HousingCriterion> criteria = parseCriteria(input);
            String city = parseCity(input);

            if (candidates.size() < 2) {
                if (city != null) {
                    // 有城市信息但没具体房源，触发自动搜索
                    state.setCity(city);
                    state.setTargetAddress(targetAddress != null ? targetAddress : city);
                    state.setBudget(budget);
                    state.setCriteria(criteria);
                    state.setCurrentStep("SEARCH_NEEDED");
                    state.setStatus(AgentLoopStatus.PAUSED);
                    state.setOutput("正在为您搜索" + city + "的房源...");
                    return state;
                }
                return pause(state, "请至少提供两个房源信息，例如：" +
                        "A 滨江天街 4500元/月 60平，B 萧山世纪城 3800元/月 55平。");
            }
            if (targetAddress == null || targetAddress.isBlank()) {
                if (city != null) {
                    targetAddress = city + "市中心";
                } else {
                    return pause(state, "请提供您的公司或目标地址，例如：公司在西湖区黄龙万科中心。");
                }
            }

            state.setCandidates(candidates);
            state.setTargetAddress(targetAddress);
            state.setBudget(budget);
            state.setCriteria(criteria);
            state.setStatus(AgentLoopStatus.COMPLETED);
            return state;

        } catch (Exception e) {
            state.addError("输入解析异常: " + e.getMessage());
            state.setStatus(AgentLoopStatus.FAILED);
            return state;
        }
    }

    private List<HousingCandidate> parseCandidates(String input) {
        List<HousingCandidate> candidates = new ArrayList<>();
        String[] parts = input.split("[，；;。\\n]");

        int index = 0;
        for (String part : parts) {
            if (!containsCandidateSignal(part)) {
                continue;
            }

            String id = String.valueOf((char) ('A' + index));
            String name = extractName(part);
            String address = extractAddress(part);
            BigDecimal rent = extractRent(part);
            BigDecimal area = extractArea(part);

            if (name != null || address != null || rent != null) {
                candidates.add(new HousingCandidate(id, name, address, rent, area, "", List.of()));
                index++;
            }
        }

        return candidates;
    }

    private boolean containsCandidateSignal(String text) {
        String lowered = text.toLowerCase();
        return lowered.contains("元") || lowered.contains("块") || lowered.contains("平")
                || lowered.contains("室") || lowered.contains("厅") || lowered.contains("小区")
                || lowered.contains("附近") || lowered.contains("路");
    }

    private String extractName(String part) {
        // 尝试按空格或逗号提取第一个有意义的词组
        String cleaned = part.replaceAll("[A-Z][\\s:：]*", "").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        int cut = cleaned.indexOf("，");
        if (cut > 0) {
            return cleaned.substring(0, cut).trim();
        }
        // 取前 10 个字符作为名称
        return cleaned.length() > 10 ? cleaned.substring(0, 10) : cleaned;
    }

    private String extractAddress(String part) {
        // 简单策略：去掉租金、面积、房型等数字信息后的剩余文本作为地址
        String address = part.replaceAll("\\d+[\\s/]*(?:元|块|月|\\/月)?", "")
                .replaceAll("\\d+(?:\\.\\d+)?[\\s]*(?:平|平方米|平米|㎡)", "")
                .replaceAll("[A-Z][\\s:：]*", "")
                .replaceAll("[，,]", "")
                .trim();
        return address.isEmpty() ? null : address;
    }

    private BigDecimal extractRent(String part) {
        Matcher matcher = RENT_PATTERN.matcher(part);
        if (matcher.find()) {
            return new BigDecimal(matcher.group(1));
        }
        return null;
    }

    private BigDecimal extractArea(String part) {
        Matcher matcher = AREA_PATTERN.matcher(part);
        if (matcher.find()) {
            return new BigDecimal(matcher.group(1));
        }
        return null;
    }

    private String parseTargetAddress(String input) {
        Matcher matcher = COMPANY_PATTERN.matcher(input);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        return null;
    }

    private BigDecimal parseBudget(String input) {
        Matcher matcher = BUDGET_PATTERN.matcher(input);
        if (matcher.find()) {
            return new BigDecimal(matcher.group(1));
        }
        return null;
    }

    private String parseCity(String input) {
        // 常见城市名
        String[] cities = {"北京", "上海", "广州", "深圳", "杭州", "成都", "武汉", "南京",
                "西安", "重庆", "天津", "苏州", "长沙", "郑州", "青岛", "厦门",
                "大连", "宁波", "福州", "合肥", "昆明", "贵阳", "济南", "哈尔滨"};
        for (String city : cities) {
            if (input.contains(city)) return city;
        }
        // 匹配"在XX"模式
        Matcher matcher = Pattern.compile("在([\\u4e00-\\u9fa5]{2,4})").matcher(input);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    private List<HousingCriterion> parseCriteria(String input) {
        List<HousingCriterion> criteria = new ArrayList<>();
        String lowered = input.toLowerCase();

        int commuteWeight = 4;
        int priceWeight = 3;
        int surroundingWeight = 2;
        int environmentWeight = 1;

        if (lowered.contains("通勤优先") || lowered.contains("交通优先")) {
            commuteWeight = 5;
            priceWeight = 2;
        } else if (lowered.contains("价格优先") || lowered.contains("预算优先")) {
            priceWeight = 5;
            commuteWeight = 2;
        } else if (lowered.contains("配套优先") || lowered.contains("生活优先")) {
            surroundingWeight = 5;
            commuteWeight = 3;
        }

        criteria.add(new HousingCriterion("通勤", commuteWeight, "到公司的通勤便利性"));
        criteria.add(new HousingCriterion("价格", priceWeight, "租金/价格是否符合预算"));
        criteria.add(new HousingCriterion("配套", surroundingWeight, "周边生活配套设施"));
        criteria.add(new HousingCriterion("环境", environmentWeight, "居住环境质量"));

        return criteria;
    }

    private HousingDecisionState pause(HousingDecisionState state, String question) {
        state.setStatus(AgentLoopStatus.PAUSED);
        state.setPendingQuestion(question);
        state.setOutput(question);
        return state;
    }
}
