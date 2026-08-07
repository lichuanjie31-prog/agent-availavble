package com.youkeda.assistant.feature.housing.node;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus;
import com.youkeda.assistant.feature.housing.HousingDecisionProperties;
import com.youkeda.assistant.feature.housing.HousingDecisionState;
import com.youkeda.assistant.feature.housing.service.HousingDataService;
import com.youkeda.assistant.feature.housing.tool.DimensionScore;
import com.youkeda.assistant.feature.housing.tool.HousingDecisionReport;
import com.youkeda.assistant.feature.housing.tool.HousingScore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 报告生成节点
 */
@Component
public class GenerateReportNode {

    private static final Logger log = LoggerFactory.getLogger(GenerateReportNode.class);

    private final HousingDataService housingDataService;
    private final HousingDecisionProperties properties;

    public GenerateReportNode(HousingDataService housingDataService,
                              HousingDecisionProperties properties) {
        this.housingDataService = housingDataService;
        this.properties = properties;
    }

    public HousingDecisionState execute(HousingDecisionState state) {
        state.setCurrentStep("GENERATE_REPORT");
        state.incrementStep();

        HousingDecisionReport report = state.getReport();
        if (report == null) {
            report = new HousingDecisionReport(List.of(), "未能生成评分报告", "评分结果为空");
            state.setReport(report);
        }

        String text = buildTextReport(report, state);

        // 根据属性或上下文决定是否导出文档
        boolean exportDocument = properties.isDefaultExportDocument()
                || Boolean.TRUE.equals(state.getAttributes().get("exportDocument"));

        if (exportDocument) {
            try {
                String documentPath = housingDataService.createReportDocument(
                        "租房购房决策报告", text, "word");
                state.setDocumentPath(documentPath);
                if (documentPath != null) {
                    text = text + "\n\n报告已生成：" + documentPath;
                }
            } catch (Exception e) {
                log.warn("文档生成失败: {}", e.getMessage());
                text = text + "\n\n（文档生成失败，已返回文字结果）";
            }
        }

        state.setOutput(text);
        state.setStatus(AgentLoopStatus.COMPLETED);
        return state;
    }

    private String buildTextReport(HousingDecisionReport report, HousingDecisionState state) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== 租房/购房决策报告 ===\n\n");

        if (report.scores() == null || report.scores().isEmpty()) {
            sb.append("暂无可用评分结果。");
            return sb.toString();
        }

        sb.append("【综合排名】\n");
        int rank = 1;
        for (HousingScore score : report.scores()) {
            sb.append(rank).append(". ").append(score.candidateName())
                    .append("：综合得分 ").append(score.totalScore());
            if (state.getEliminatedCandidates().contains(score.candidateId())) {
                sb.append("（不推荐）");
            }
            sb.append("\n");
            rank++;
        }

        sb.append("\n【详细评分】\n");
        for (HousingScore score : report.scores()) {
            sb.append(score.candidateName()).append("：\n");
            for (DimensionScore dim : score.dimensions()) {
                sb.append("  - ").append(dim.name())
                        .append("：").append(dim.score())
                        .append("分（").append(dim.reason()).append("）\n");
            }
        }

        sb.append("\n【推荐结论】\n").append(report.recommendation()).append("\n");
        sb.append("\n【风险提示】\n").append(report.riskWarning()).append("\n");

        if (!state.getErrors().isEmpty()) {
            sb.append("\n【执行异常】\n");
            for (String error : state.getErrors()) {
                sb.append("- ").append(error).append("\n");
            }
        }

        return sb.toString();
    }
}
