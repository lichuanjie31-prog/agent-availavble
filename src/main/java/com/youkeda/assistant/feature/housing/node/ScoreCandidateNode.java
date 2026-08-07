package com.youkeda.assistant.feature.housing.node;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus;
import com.youkeda.assistant.feature.housing.HousingDecisionProperties;
import com.youkeda.assistant.feature.housing.HousingDecisionState;
import com.youkeda.assistant.feature.housing.service.HousingDataService;
import com.youkeda.assistant.feature.housing.tool.DimensionScore;
import com.youkeda.assistant.feature.housing.tool.HousingCandidate;
import com.youkeda.assistant.feature.housing.tool.HousingDecisionReport;
import com.youkeda.assistant.feature.housing.tool.HousingScore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 房源评分节点
 */
@Component
public class ScoreCandidateNode {

    private static final Logger log = LoggerFactory.getLogger(ScoreCandidateNode.class);

    private final HousingDataService housingDataService;
    private final HousingDecisionProperties properties;

    public ScoreCandidateNode(HousingDataService housingDataService,
                              HousingDecisionProperties properties) {
        this.housingDataService = housingDataService;
        this.properties = properties;
    }

    public HousingDecisionState execute(HousingDecisionState state) {
        state.setCurrentStep("SCORE_CANDIDATE");
        state.incrementStep();

        if (state.getCandidates() == null || state.getCandidates().isEmpty()) {
            state.setStatus(AgentLoopStatus.FAILED);
            state.addError("评分节点缺少房源数据");
            return state;
        }

        try {
            List<HousingScore> baseScores = housingDataService.scoreCandidates(
                    state.getCandidates(), state.getCriteria());

            List<HousingScore> finalScores = recalculate(baseScores, state);

            for (HousingScore score : finalScores) {
                if (shouldEliminate(score)) {
                    state.getEliminatedCandidates().add(score.candidateId());
                }
            }

            state.setScores(finalScores);
            state.setReport(generateReport(finalScores));
            state.setStatus(AgentLoopStatus.COMPLETED);

        } catch (RuntimeException e) {
            log.error("房源评分失败", e);
            state.addError("房源评分失败: " + e.getMessage());
            state.setStatus(AgentLoopStatus.FAILED);
        }

        return state;
    }

    private List<HousingScore> recalculate(List<HousingScore> baseScores, HousingDecisionState state) {
        List<HousingCandidate> candidates = state.getCandidates();
        Map<String, HousingDecisionState.TransitInfo> transitResults = state.getTransitResults();
        Map<String, Map<String, String>> surroundingResults = state.getSurroundingResults();
        BigDecimal budget = state.getBudget();
        int commuteLimit = properties.getCommuteLimitMinutes();

        List<HousingScore> result = new ArrayList<>();
        for (HousingScore score : baseScores) {
            HousingCandidate candidate = candidates.stream()
                    .filter(c -> c.id().equals(score.candidateId()))
                    .findFirst()
                    .orElse(null);
            if (candidate == null) {
                result.add(score);
                continue;
            }

            List<DimensionScore> newDimensions = new ArrayList<>();
            double total = 0;

            for (DimensionScore dim : score.dimensions()) {
                double newScore = dim.score();
                String reason = dim.reason();

                if ("价格".equals(dim.name())) {
                    if (candidate.rent() != null && budget != null && candidate.rent().compareTo(budget) > 0) {
                        newScore = Math.max(0, newScore - 30);
                        reason = reason + "，超过预算" + budget + "元";
                    }
                } else if ("通勤".equals(dim.name())) {
                    HousingDecisionState.TransitInfo transit = transitResults.get(score.candidateId());
                    if (transit != null && transit.getDurationMinutes() > 0) {
                        newScore = calculateCommuteScore(transit.getDurationMinutes(), commuteLimit);
                        reason = "通勤时间约" + transit.getDurationMinutes() + "分钟，换乘" + transit.getTransferCount() + "次";
                    }
                } else if ("配套".equals(dim.name())) {
                    Map<String, String> surrounding = surroundingResults.get(score.candidateId());
                    if (surrounding != null && !surrounding.isEmpty()) {
                        newScore = calculateSurroundingScore(surrounding);
                        reason = "周边共查询" + surrounding.size() + "类配套";
                    }
                }

                double weighted = dim.weightedScore() / Math.max(dim.score(), 1) * newScore;
                total += weighted;
                newDimensions.add(new DimensionScore(dim.name(), round(newScore), round(weighted), reason));
            }

            result.add(new HousingScore(score.candidateId(), score.candidateName(), round(total), newDimensions));
        }
        return result;
    }

    private HousingDecisionReport generateReport(List<HousingScore> scores) {
        if (scores == null || scores.isEmpty()) {
            return new HousingDecisionReport(List.of(), "暂无可用评分结果", "无房源可评估");
        }

        List<HousingScore> sorted = scores.stream()
                .sorted((a, b) -> Double.compare(b.totalScore(), a.totalScore()))
                .toList();

        HousingScore best = sorted.get(0);
        String recommendation = "推荐房源：" + best.candidateName() + "（综合得分 " + best.totalScore() + "）";

        StringBuilder risk = new StringBuilder();
        for (HousingScore score : sorted) {
            for (DimensionScore dim : score.dimensions()) {
                if (dim.score() < 40) {
                    risk.append(score.candidateName()).append(" 的 ").append(dim.name()).append(" 得分较低（").append(dim.score()).append("）；");
                }
            }
        }

        return new HousingDecisionReport(sorted, recommendation, risk.isEmpty() ? "无明显短板" : risk.toString());
    }

    private boolean shouldEliminate(HousingScore score) {
        for (DimensionScore dim : score.dimensions()) {
            if (("价格".equals(dim.name()) || "通勤".equals(dim.name())) && dim.score() < 30) {
                return true;
            }
        }
        return false;
    }

    private double calculateCommuteScore(int minutes, int limit) {
        if (minutes <= 20) {
            return 95;
        }
        if (minutes >= limit) {
            return 30;
        }
        return 95 - (double) (minutes - 20) / (limit - 20) * 65;
    }

    private double calculateSurroundingScore(Map<String, String> surrounding) {
        int totalLines = surrounding.values().stream()
                .mapToInt(s -> s.split("\n").length)
                .sum();
        double avg = surrounding.isEmpty() ? 0 : (double) totalLines / surrounding.size();
        return Math.min(100, 60 + avg * 10);
    }

    private double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
