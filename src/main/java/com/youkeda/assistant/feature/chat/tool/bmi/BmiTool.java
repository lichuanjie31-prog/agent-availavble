package com.youkeda.assistant.feature.chat.tool.bmi;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * BMI 身体质量指数计算工具
 * 根据身高体重计算 BMI，并给出体重分类和健康建议
 */
@Component
@ToolBean
public final class BmiTool {

    @Tool("BMI 身体质量指数计算工具。当用户询问 BMI、体重是否标准、胖瘦、健康体重范围时调用。"
            + "用户只需提供身高（厘米）和体重（公斤）。")
    public String calculateBmi(
            @P("身高，单位厘米") double heightCm,
            @P("体重，单位公斤") double weightKg) {

        if (heightCm <= 0 || weightKg <= 0) {
            return "错误：身高和体重必须大于 0";
        }

        double heightM = heightCm / 100.0;
        double bmi = weightKg / (heightM * heightM);

        String category;
        String advice;
        if (bmi < 18.5) {
            category = "偏瘦";
            advice = "建议适当增加营养摄入，配合力量训练增肌。";
        } else if (bmi < 24.0) {
            category = "正常";
            advice = "体重在健康范围内，继续保持良好的饮食和运动习惯。";
        } else if (bmi < 28.0) {
            category = "超重";
            advice = "建议控制饮食，增加有氧运动，保持健康体重。";
        } else {
            category = "肥胖";
            advice = "建议咨询专业医生或营养师，制定科学的减重计划。";
        }

        // 健康体重范围（基于 BMI 18.5 ~ 23.9）
        double idealLow = 18.5 * heightM * heightM;
        double idealHigh = 23.9 * heightM * heightM;

        return String.format(
                "您的 BMI 为 %.1f，属于【%s】。%s\n健康体重范围约为 %.1f - %.1f kg。",
                round(bmi, 1), category, advice, round(idealLow, 1), round(idealHigh, 1));
    }

    //结果四舍五入
    private double round(double value, int scale) {
        return new BigDecimal(value).setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }
}
