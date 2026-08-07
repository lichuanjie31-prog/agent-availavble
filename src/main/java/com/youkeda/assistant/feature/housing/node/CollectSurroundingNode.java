package com.youkeda.assistant.feature.housing.node;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus;
import com.youkeda.assistant.feature.housing.HousingDecisionProperties;
import com.youkeda.assistant.feature.housing.HousingDecisionState;
import com.youkeda.assistant.feature.housing.service.HousingDataService;
import com.youkeda.assistant.feature.housing.tool.HousingCandidate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 周边配套收集节点
 */
@Component
public class CollectSurroundingNode {

    private static final Logger log = LoggerFactory.getLogger(CollectSurroundingNode.class);

    private static final List<String> DEFAULT_CATEGORIES = List.of("地铁站", "公交站", "超市", "医院", "餐饮");

    private final HousingDataService housingDataService;
    private final HousingDecisionProperties properties;

    public CollectSurroundingNode(HousingDataService housingDataService,
                                  HousingDecisionProperties properties) {
        this.housingDataService = housingDataService;
        this.properties = properties;
    }

    public HousingDecisionState execute(HousingDecisionState state) {
        state.setCurrentStep("COLLECT_SURROUNDING");
        state.incrementStep();

        List<HousingCandidate> candidates = state.getCandidates();
        if (candidates == null || candidates.isEmpty()) {
            state.setStatus(AgentLoopStatus.FAILED);
            state.addError("周边收集节点缺少房源数据");
            return state;
        }

        int radius = properties.getSurroundingRadius();
        Map<String, Map<String, String>> allResults = new LinkedHashMap<>();

        for (HousingCandidate candidate : candidates) {
            String address = candidate.address();
            if (address == null || address.isBlank()) {
                log.warn("房源 {} 地址为空，跳过周边查询", candidate.name());
                continue;
            }

            Map<String, String> candidateResults = new LinkedHashMap<>();
            for (String category : DEFAULT_CATEGORIES) {
                try {
                    String result = housingDataService.querySurrounding(address, category, radius);
                    candidateResults.put(category, result);
                } catch (RuntimeException e) {
                    log.warn("房源 {} 周边 {} 查询失败: {}", candidate.name(), category, e.getMessage());
                    state.addError(candidate.name() + " " + category + "查询失败");
                }
            }

            if (!candidateResults.isEmpty()) {
                allResults.put(candidate.id(), candidateResults);
            }
        }

        state.setSurroundingResults(allResults);
        state.setStatus(AgentLoopStatus.COMPLETED);
        return state;
    }
}
