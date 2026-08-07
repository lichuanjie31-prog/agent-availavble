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
 * 通勤信息收集节点
 */
@Component
public class CollectTransitNode {

    private static final Logger log = LoggerFactory.getLogger(CollectTransitNode.class);

    private final HousingDataService housingDataService;
    private final HousingDecisionProperties properties;

    public CollectTransitNode(HousingDataService housingDataService,
                              HousingDecisionProperties properties) {
        this.housingDataService = housingDataService;
        this.properties = properties;
    }

    public HousingDecisionState execute(HousingDecisionState state) {
        state.setCurrentStep("COLLECT_TRANSIT");
        state.incrementStep();

        List<HousingCandidate> candidates = state.getCandidates();
        String targetAddress = state.getTargetAddress();

        if (candidates == null || candidates.isEmpty()) {
            state.setStatus(AgentLoopStatus.FAILED);
            state.addError("通勤收集节点缺少房源数据");
            return state;
        }
        if (targetAddress == null || targetAddress.isBlank()) {
            state.setStatus(AgentLoopStatus.FAILED);
            state.addError("通勤收集节点缺少目标地址");
            return state;
        }

        String city = properties.getDefaultCity();
        int commuteLimit = properties.getCommuteLimitMinutes();
        Map<String, HousingDecisionState.TransitInfo> allResults = new LinkedHashMap<>();

        for (HousingCandidate candidate : candidates) {
            String address = candidate.address();
            if (address == null || address.isBlank()) {
                log.warn("房源 {} 地址为空，跳过通勤查询", candidate.name());
                continue;
            }

            try {
                String rawResult = housingDataService.queryTransit(address, targetAddress, city);
                HousingDecisionState.TransitInfo info = housingDataService.parseTransitInfo(rawResult, commuteLimit);
                allResults.put(candidate.id(), info);
            } catch (RuntimeException e) {
                log.warn("房源 {} 通勤查询失败: {}", candidate.name(), e.getMessage());
                state.addError(candidate.name() + "通勤查询失败");
                allResults.put(candidate.id(), new HousingDecisionState.TransitInfo());
            }
        }

        state.setTransitResults(allResults);
        state.setStatus(AgentLoopStatus.COMPLETED);
        return state;
    }
}
