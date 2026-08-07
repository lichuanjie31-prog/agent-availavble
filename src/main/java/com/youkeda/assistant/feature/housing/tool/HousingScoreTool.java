package com.youkeda.assistant.feature.housing.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Component
@ToolBean
public class HousingScoreTool {

    private final ObjectMapper objectMapper;

    public HousingScoreTool(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Tool("根据房源候选信息和评分维度，计算每个房源的综合得分。当用户需要对比多个房源时调用。")
    public String scoreHousingCandidates(
            @P("房源候选列表，JSON 数组") String candidatesJson,
            @P("评分维度列表，JSON 数组") String criteriaJson) {
        try {
            List<HousingCandidate> candidates = objectMapper.readValue(
                    candidatesJson,
                    objectMapper.getTypeFactory().constructCollectionType(
                            List.class, HousingCandidate.class));
            List<HousingCriterion> criteria = objectMapper.readValue(
                    criteriaJson,
                    objectMapper.getTypeFactory().constructCollectionType(
                            List.class, HousingCriterion.class));
            List<HousingScore> scores = new ArrayList<>();
            for (HousingCandidate candidate : candidates) {
                scores.add(calculate(candidate, criteria));
            }
            return objectMapper.writeValueAsString(scores);
        } catch (Exception error) {
            return "{\"error\": \"评分计算失败: " + error.getMessage() + "\"}";
        }
    }

    private static HousingScore calculate(
            HousingCandidate candidate,
            List<HousingCriterion> criteria) {
        List<DimensionScore> dimensions = new ArrayList<>();
        double total = 0;
        int totalWeight = criteria.stream().mapToInt(HousingCriterion::weight).sum();
        for (HousingCriterion criterion : criteria) {
            double score = 60;
            String reason = "基础分，等待工具查询结果修正";
            if ("价格".equals(criterion.name()) && candidate.rent() != null) {
                score = Math.max(0, 100 - candidate.rent().doubleValue() / 50);
                reason = "月租 " + candidate.rent() + " 元";
            }
            double weighted = totalWeight == 0
                    ? 0 : score * criterion.weight() / totalWeight;
            total += weighted;
            dimensions.add(new DimensionScore(
                    criterion.name(), round(score), round(weighted), reason));
        }
        return new HousingScore(
                candidate.id(), candidate.name(), round(total), dimensions);
    }

    private static double round(double value) {
        return BigDecimal.valueOf(value)
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
    }
}
