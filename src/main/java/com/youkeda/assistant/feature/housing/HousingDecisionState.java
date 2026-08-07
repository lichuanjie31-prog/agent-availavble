package com.youkeda.assistant.feature.housing;

import com.youkeda.assistant.platform.agent.workflow.contract.AgentLoopStatus;
import com.youkeda.assistant.feature.housing.tool.HousingCandidate;
import com.youkeda.assistant.feature.housing.tool.HousingCriterion;
import com.youkeda.assistant.feature.housing.tool.HousingDecisionReport;
import com.youkeda.assistant.feature.housing.tool.HousingScore;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租房/购房决策 Loop 执行状态
 */
public class HousingDecisionState implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 原始用户输入
     */
    private String input;

    /**
     * 扩展属性
     */
    private Map<String, Object> attributes = new LinkedHashMap<>();

    /**
     * 当前执行步骤名称
     */
    private String currentStep;

    /**
     * 当前 Loop 状态
     */
    private AgentLoopStatus status = AgentLoopStatus.COMPLETED;

    /**
     * 房源候选列表
     */
    private List<HousingCandidate> candidates = new ArrayList<>();

    /**
     * 目标地址（公司/学校等）
     */
    private String targetAddress;

    /**
     * 预算上限
     */
    private BigDecimal budget;

    /**
     * 评分维度及权重
     */
    private List<HousingCriterion> criteria = new ArrayList<>();

    /**
     * 周边配套查询结果
     * key: 房源 id, value: {类别: 工具返回文本}
     */
    private Map<String, Map<String, String>> surroundingResults = new LinkedHashMap<>();

    /**
     * 通勤查询结果
     * key: 房源 id
     */
    private Map<String, TransitInfo> transitResults = new LinkedHashMap<>();

    /**
     * 各房源评分结果
     */
    private List<HousingScore> scores = new ArrayList<>();

    /**
     * 决策报告
     */
    private HousingDecisionReport report;

    /**
     * 被剔除的房源 id
     */
    private List<String> eliminatedCandidates = new ArrayList<>();

    /**
     * 最终输出文本
     */
    private String output;

    /**
     * 生成的文档路径
     */
    private String documentPath;

    /**
     * 执行错误记录
     */
    private List<String> errors = new ArrayList<>();

    /**
     * 步骤计数
     */
    private int stepCount = 0;

    /**
     * 等待用户输入时的提示信息
     */
    private String pendingQuestion;

    /**
     * 城市（用于自动搜索房源）
     */
    private String city;

    public static HousingDecisionState create(String input, Map<String, Object> attributes) {
        HousingDecisionState state = new HousingDecisionState();
        state.input = input;
        if (attributes != null) {
            state.attributes.putAll(attributes);
        }
        return state;
    }

    public String getInput() {
        return input;
    }

    public void setInput(String input) {
        this.input = input;
    }

    public Map<String, Object> getAttributes() {
        return attributes;
    }

    public void setAttributes(Map<String, Object> attributes) {
        this.attributes = attributes;
    }

    public String getCurrentStep() {
        return currentStep;
    }

    public void setCurrentStep(String currentStep) {
        this.currentStep = currentStep;
    }

    public AgentLoopStatus getStatus() {
        return status;
    }

    public void setStatus(AgentLoopStatus status) {
        this.status = status;
    }

    public List<HousingCandidate> getCandidates() {
        return candidates;
    }

    public void setCandidates(List<HousingCandidate> candidates) {
        this.candidates = candidates;
    }

    public String getTargetAddress() {
        return targetAddress;
    }

    public void setTargetAddress(String targetAddress) {
        this.targetAddress = targetAddress;
    }

    public BigDecimal getBudget() {
        return budget;
    }

    public void setBudget(BigDecimal budget) {
        this.budget = budget;
    }

    public List<HousingCriterion> getCriteria() {
        return criteria;
    }

    public void setCriteria(List<HousingCriterion> criteria) {
        this.criteria = criteria;
    }

    public Map<String, Map<String, String>> getSurroundingResults() {
        return surroundingResults;
    }

    public void setSurroundingResults(Map<String, Map<String, String>> surroundingResults) {
        this.surroundingResults = surroundingResults;
    }

    public Map<String, TransitInfo> getTransitResults() {
        return transitResults;
    }

    public void setTransitResults(Map<String, TransitInfo> transitResults) {
        this.transitResults = transitResults;
    }

    public List<HousingScore> getScores() {
        return scores;
    }

    public void setScores(List<HousingScore> scores) {
        this.scores = scores;
    }

    public HousingDecisionReport getReport() {
        return report;
    }

    public void setReport(HousingDecisionReport report) {
        this.report = report;
    }

    public List<String> getEliminatedCandidates() {
        return eliminatedCandidates;
    }

    public void setEliminatedCandidates(List<String> eliminatedCandidates) {
        this.eliminatedCandidates = eliminatedCandidates;
    }

    public String getOutput() {
        return output;
    }

    public void setOutput(String output) {
        this.output = output;
    }

    public String getDocumentPath() {
        return documentPath;
    }

    public void setDocumentPath(String documentPath) {
        this.documentPath = documentPath;
    }

    public List<String> getErrors() {
        return errors;
    }

    public void setErrors(List<String> errors) {
        this.errors = errors;
    }

    public int getStepCount() {
        return stepCount;
    }

    public void setStepCount(int stepCount) {
        this.stepCount = stepCount;
    }

    public String getPendingQuestion() {
        return pendingQuestion;
    }

    public void setPendingQuestion(String pendingQuestion) {
        this.pendingQuestion = pendingQuestion;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    /**
     * 增加步骤计数
     */
    public void incrementStep() {
        this.stepCount++;
    }

    /**
     * 记录错误
     */
    public void addError(String error) {
        if (this.errors == null) {
            this.errors = new ArrayList<>();
        }
        this.errors.add(error);
    }

    /**
     * 转换为可用于恢复的 Map 快照
     */
    public Map<String, Object> toSnapshot() {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("currentStep", currentStep);
        snapshot.put("status", status);
        snapshot.put("candidates", candidates);
        snapshot.put("targetAddress", targetAddress);
        snapshot.put("budget", budget);
        snapshot.put("criteria", criteria);
        snapshot.put("scores", scores);
        snapshot.put("report", report);
        snapshot.put("eliminatedCandidates", eliminatedCandidates);
        snapshot.put("output", output);
        snapshot.put("documentPath", documentPath);
        snapshot.put("errors", errors);
        snapshot.put("stepCount", stepCount);
        snapshot.put("pendingQuestion", pendingQuestion);
        return snapshot;
    }

    /**
     * 通勤信息内部类
     */
    public static class TransitInfo implements Serializable {

        private static final long serialVersionUID = 1L;

        private int durationMinutes;
        private int transferCount;
        private double cost;
        private String rawResult;
        private boolean exceedsLimit;

        public int getDurationMinutes() {
            return durationMinutes;
        }

        public void setDurationMinutes(int durationMinutes) {
            this.durationMinutes = durationMinutes;
        }

        public int getTransferCount() {
            return transferCount;
        }

        public void setTransferCount(int transferCount) {
            this.transferCount = transferCount;
        }

        public double getCost() {
            return cost;
        }

        public void setCost(double cost) {
            this.cost = cost;
        }

        public String getRawResult() {
            return rawResult;
        }

        public void setRawResult(String rawResult) {
            this.rawResult = rawResult;
        }

        public boolean isExceedsLimit() {
            return exceedsLimit;
        }

        public void setExceedsLimit(boolean exceedsLimit) {
            this.exceedsLimit = exceedsLimit;
        }
    }
}
