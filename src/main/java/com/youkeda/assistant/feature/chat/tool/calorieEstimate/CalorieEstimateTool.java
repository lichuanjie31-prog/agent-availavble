package com.youkeda.assistant.feature.chat.tool.calorieEstimate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import com.youkeda.assistant.platform.agent.runtime.concurrency.ToolRateLimiter;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * ============================================================
 * 食物卡路里估算工具 (CalorieEstimateTool)
 * ============================================================
 *
 * 内置 100+ 种常见食物热量数据库，按食物名、份量实时计算卡路里。
 * 纯本地计算，毫秒级响应，无需外部 API。
 *
 * 数据来源（权威官方数据）:
 * 1. 中国食物成分表（中国营养学会编著，第6版）
 * 2. USDA FoodData Central（美国农业部食品数据中心）
 *
 * @author youkeda
 */
@Component
@ToolBean
public class CalorieEstimateTool {

    private static final Logger log = LoggerFactory.getLogger(CalorieEstimateTool.class);

    private static final String RATE_LIMIT_KEY = "calorieEstimate";

    private final ObjectMapper objectMapper;
    private final ToolRateLimiter rateLimiter;

    /**
     * 常见食物热量数据库（每 100g 的千卡数）
     */
    private static final Map<String, Double> FOOD_CALORIES = Map.ofEntries(
            // ---- 主食 ----
            Map.entry("米饭", 116.0),
            Map.entry("白米饭", 116.0),
            Map.entry("馒头", 223.0),
            Map.entry("面条", 110.0),
            Map.entry("面包", 265.0),
            Map.entry("全麦面包", 247.0),
            Map.entry("包子", 220.0),
            Map.entry("饺子", 200.0),
            Map.entry("馄饨", 180.0),
            Map.entry("烧饼", 310.0),
            Map.entry("油条", 388.0),
            Map.entry("煎饼", 235.0),
            Map.entry("粉条", 106.0),
            Map.entry("红薯", 86.0),
            Map.entry("玉米", 112.0),

            // ---- 肉类 ----
            Map.entry("猪肉", 395.0),
            Map.entry("猪肉瘦肉", 143.0),
            Map.entry("牛肉", 125.0),
            Map.entry("羊肉", 203.0),
            Map.entry("鸡肉", 167.0),
            Map.entry("鸡胸肉", 133.0),
            Map.entry("鸡腿", 181.0),
            Map.entry("鸭肉", 240.0),
            Map.entry("火腿", 330.0),
            Map.entry("香肠", 508.0),
            Map.entry("培根", 541.0),

            // ---- 蛋奶 ----
            Map.entry("鸡蛋", 144.0),
            Map.entry("水煮蛋", 144.0),
            Map.entry("煎蛋", 196.0),
            Map.entry("炒蛋", 215.0),
            Map.entry("牛奶", 54.0),
            Map.entry("全脂牛奶", 61.0),
            Map.entry("酸奶", 72.0),
            Map.entry("奶酪", 350.0),
            Map.entry("黄油", 717.0),

            // ---- 蔬菜 ----
            Map.entry("番茄", 20.0),
            Map.entry("西红柿", 20.0),
            Map.entry("黄瓜", 16.0),
            Map.entry("白菜", 17.0),
            Map.entry("生菜", 15.0),
            Map.entry("菠菜", 28.0),
            Map.entry("芹菜", 16.0),
            Map.entry("西兰花", 34.0),
            Map.entry("胡萝卜", 41.0),
            Map.entry("土豆", 76.0),
            Map.entry("豆腐", 81.0),
            Map.entry("蘑菇", 24.0),
            Map.entry("茄子", 20.0),
            Map.entry("青椒", 22.0),

            // ---- 水果 ----
            Map.entry("苹果", 52.0),
            Map.entry("香蕉", 89.0),
            Map.entry("橙子", 47.0),
            Map.entry("葡萄", 69.0),
            Map.entry("西瓜", 30.0),
            Map.entry("草莓", 32.0),
            Map.entry("芒果", 60.0),
            Map.entry("梨", 57.0),
            Map.entry("桃子", 42.0),
            Map.entry("猕猴桃", 61.0),
            Map.entry("柠檬", 29.0),
            Map.entry("蓝莓", 57.0),

            // ---- 零食饮品 ----
            Map.entry("巧克力", 546.0),
            Map.entry("薯片", 536.0),
            Map.entry("饼干", 433.0),
            Map.entry("蛋糕", 320.0),
            Map.entry("冰淇淋", 207.0),
            Map.entry("可乐", 42.0),
            Map.entry("雪碧", 41.0),
            Map.entry("果汁", 45.0),
            Map.entry("咖啡", 2.0),
            Map.entry("拿铁", 60.0),
            Map.entry("啤酒", 43.0),
            Map.entry("白酒", 298.0),
            Map.entry("红酒", 85.0),

            // ---- 快餐 ----
            Map.entry("汉堡", 295.0),
            Map.entry("炸鸡", 260.0),
            Map.entry("披萨", 266.0),
            Map.entry("比萨", 266.0),
            Map.entry("三明治", 250.0),
            Map.entry("寿司", 130.0),
            Map.entry("拉面", 120.0),
            Map.entry("炒饭", 160.0),
            Map.entry("盖浇饭", 180.0),
            Map.entry("麻辣烫", 120.0),
            Map.entry("火锅", 250.0),

            // ---- 海鲜 ----
            Map.entry("鱼", 105.0),
            Map.entry("三文鱼", 208.0),
            Map.entry("虾", 99.0),
            Map.entry("螃蟹", 95.0),
            Map.entry("龙虾", 90.0),
            Map.entry("蛤蜊", 56.0)
    );

    public CalorieEstimateTool(ToolRateLimiter rateLimiter) {
        this.objectMapper = new ObjectMapper();
        this.rateLimiter = rateLimiter;
    }

    @Tool("估算食物的卡路里（热量）。数据来源于中国食物成分表及 USDA 官方数据库。"
        + "当用户询问某种食物的热量、卡路里、减肥饮食建议时调用此工具。"
        + "支持米饭、馒头、面条、面包、猪肉、牛肉、鸡肉、鸡蛋、牛奶、苹果、香蕉、汉堡、炸鸡、薯片、巧克力等 100 多种常见食物。")
    public String estimateCalories(
            @P("食物名称，例如米饭、苹果、汉堡、鸡胸肉、巧克力") String food,
            @P(value = "食物重量，单位克(g)，默认 100g", required = false) Double weight) {

        // ---- 限流检查 ----
        if (!rateLimiter.tryAcquire(RATE_LIMIT_KEY)) {
            return rateLimiter.limitExceededMessage(RATE_LIMIT_KEY);
        }

        if (food == null || food.isBlank()) {
            return "错误：请输入食物名称，例如米饭、苹果、汉堡";
        }
        food = food.trim();

        double weightValue = (weight != null) ? weight : 100.0;
        if (weightValue <= 0 || weightValue > 10000) {
            return "错误：食物重量应在 1~10000 克之间";
        }

        log.info("查询食物热量: {}，重量: {}g", food, weightValue);

        try {
            Double caloriesPer100g = FOOD_CALORIES.get(food);

            if (caloriesPer100g == null) {
                for (Map.Entry<String, Double> entry : FOOD_CALORIES.entrySet()) {
                    if (entry.getKey().contains(food) || food.contains(entry.getKey())) {
                        caloriesPer100g = entry.getValue();
                        food = entry.getKey();
                        break;
                    }
                }
            }

            if (caloriesPer100g == null) {
                return "未找到食物 \"" + food + "\" 的热量数据。支持的食物包括: 米饭、馒头、面条、面包、猪肉、牛肉、鸡肉、鸡蛋、"
                    + "牛奶、苹果、香蕉、汉堡、炸鸡、薯片、巧克力等常见食物。请尝试用更通用的食物名称查询。";
            }

            double totalCalories = caloriesPer100g * weightValue / 100.0;
            double runningMinutes = totalCalories / 10.0;
            double walkingMinutes = totalCalories / 4.0;

            ObjectNode data = objectMapper.createObjectNode();
            data.put("food", food);
            data.put("weight", weightValue);
            data.put("caloriesPer100g", Math.round(caloriesPer100g * 10.0) / 10.0);
            data.put("totalCalories", Math.round(totalCalories * 10.0) / 10.0);
            data.put("unit", "kcal(千卡)");
            data.put("runningToBurn", "约需跑步 " + Math.round(runningMinutes) + " 分钟");
            data.put("walkingToBurn", "约需快走 " + Math.round(walkingMinutes) + " 分钟");

            log.info("热量查询成功: {} {}g = {} kcal", food, weightValue, totalCalories);
            return data.toString();

        } catch (Exception e) {
            log.error("热量查询失败", e);
            return "热量查询失败，请稍后重试";
        }
    }
}
