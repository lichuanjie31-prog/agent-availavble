package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 生活健康 Skill
 *
 * 包含：BMI计算、食物热量估算、菜谱推荐
 */
@Component
public class HealthLifestyleSkill implements Skill {

    @Override
    public boolean isEnabled() {
        return false;
    }

    @Override
    public String getName() {
        return "health-lifestyle";
    }

    @Override
    public String getDescription() {
        return "生活健康相关工具的响应规则";
    }

    @Override
    public List<String> getBoundTools() {
        return List.of("calculateBmi", "estimateCalories", "recommendRecipes");
    }

    @Override
    public int getPriority() {
        return 10;
    }

    @Override
    public String getPromptSegment() {
        return """
            ## 生活健康工具响应规则

            ### BMI 响应格式
            - 显示 BMI 值（保留1位小数）
            - 给出体重分类：偏瘦(<18.5)、正常(18.5-24)、偏胖(24-28)、肥胖(>28)
            - 提供个性化健康建议
            - 使用 emoji 增强可读性

            ### 热量查询响应格式
            - 显示食物名称和热量（kcal）
            - 给出热量等级：低热量(<100)、中热量(100-300)、高热量(>300)
            - 提供饮食建议
            - 可对比常见食物热量

            ### 菜谱推荐响应格式
            - 列出菜谱名称（带序号）
            - 显示所需食材清单
            - 提供详细制作步骤（分步骤）
            - 标注烹饪时间和难度
            """;
    }
}
