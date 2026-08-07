package com.youkeda.assistant.feature.chat.tool.recipe;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 菜谱推荐工具
 * 根据用户现有食材推荐可制作的菜谱，并给出详细做法
 */
@Component
@ToolBean
public final class RecipeTool {

    private static final Logger log = LoggerFactory.getLogger(RecipeTool.class);

    private static final int MAX_INGREDIENTS = 20; //最多20种食材
    private static final int MAX_RECIPES = 5; //最多返回5道菜
    private static final int DEFAULT_RECIPES = 3; //默认返回3道菜

    // 提示词层面的输出约束，由大模型自行遵守，代码不做截断
    private static final int MAX_STEPS_PER_RECIPE = 6; //建议每道菜不超过6个步骤
    private static final int MAX_STEP_LENGTH = 80; //建议单个步骤不超过80个字符

    private final ChatLanguageModel chatLanguageModel;
    private final ObjectMapper objectMapper;

    public RecipeTool(ChatLanguageModel chatLanguageModel, ObjectMapper objectMapper) {
        this.chatLanguageModel = chatLanguageModel;
        this.objectMapper = objectMapper;
    }

    @Tool("根据用户现有食材推荐菜谱。当用户问'有什么菜可以做'、'用这些食材能做什么'、'推荐几个菜谱'时调用。"
            + "会优先使用用户已有食材，尽量减少额外食材，并返回详细制作步骤。")
    public RecipeResult recommendRecipes(
            @P("用户已有的食材列表") List<String> ingredients,
            @P(value = "希望返回的菜谱数量，默认 3，最大 5", required = false) Integer count,
            @P(value = "口味或烹饪偏好，例如：清淡、辣、快速、减脂。可选", required = false) String preference) {

        // 参数校验
        if (ingredients == null || ingredients.isEmpty()) {
            return RecipeResult.fail("请至少提供一种食材");
        }
        if (ingredients.size() > MAX_INGREDIENTS) {
            return RecipeResult.fail("食材数量过多，请控制在 " + MAX_INGREDIENTS + " 种以内");
        }

        // 清理食材名称，过滤空值
        List<String> cleanIngredients = ingredients.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .distinct()
                .collect(Collectors.toList());

        if (cleanIngredients.isEmpty()) {
            return RecipeResult.fail("请至少提供一种有效食材");
        }

        //默认 3 道,用户传入大于 5：强制上限 5,用户传入负数 / 0,重置为默认 3 道。
        int recipeCount = (count == null) ? DEFAULT_RECIPES : Math.min(count, MAX_RECIPES);
        if (recipeCount <= 0) {
            recipeCount = DEFAULT_RECIPES;
        }

        String pref = (preference == null || preference.isBlank()) ? "无特殊偏好" : preference.trim();

        long startTime = System.currentTimeMillis();
        try {
            List<ChatMessage> messages = new ArrayList<>();
            messages.add(SystemMessage.from(
                    "你是一位擅长家常菜的营养师。请根据用户提供的食材推荐菜谱。"
                            + "要求：1）优先使用用户已有食材，额外食材尽量控制在 3 种以内；"
                            + "2）每道菜步骤控制在 " + MAX_STEPS_PER_RECIPE + " 步以内，每步不超过 " + MAX_STEP_LENGTH + " 字；"
                            + "3）只返回 JSON 数组，不要任何解释文字。"));
            //拼接食材、数量、口味偏好
            messages.add(UserMessage.from(buildPrompt(cleanIngredients, recipeCount, pref)));
            //调用大模型生成文本
            String response = chatLanguageModel.generate(messages).content().text();

            log.info("菜谱推荐成功，ingredients={}, count={}, cost={}ms",
                    cleanIngredients, recipeCount, System.currentTimeMillis() - startTime);

            List<Recipe> recipes = parseRecipes(response);
            if (recipes.isEmpty()) {
                return RecipeResult.fail("未能生成有效菜谱，请换一种食材组合试试");
            }

            return RecipeResult.ok("根据您的食材推荐以下 " + recipes.size() + " 道菜", recipes);

        } catch (Exception e) {
            log.error("菜谱推荐失败，ingredients={}", cleanIngredients, e);
            return RecipeResult.fail("菜谱推荐失败：" + e.getMessage());
        }
    }

    //拼接用户传入的食材、菜谱数量、口味偏好
    private String buildPrompt(List<String> ingredients, int count, String preference) {
        return """
                请根据以下食材推荐 %d 道家常菜。
                食材：%s
                偏好：%s
                要求：
                1. 优先使用上述食材，尽量减少额外食材（最多 3 种）；
                2. 每道菜给出菜名、使用到的用户食材、需要额外准备的食材、详细制作步骤；
                3. 每道菜步骤控制在 %d 步以内，每步不超过 %d 字，保持简洁可操作；
                4. 返回 JSON 数组格式，每个元素包含字段：name（菜名）、mainIngredients（用到的用户食材数组）、extraIngredients（额外食材数组）、steps（步骤数组）；
                5. 不要输出任何解释文字或 markdown 代码块，只返回纯 JSON 数组。
                """.formatted(count, String.join("、", ingredients), preference,
                        MAX_STEPS_PER_RECIPE, MAX_STEP_LENGTH);
    }

    private List<Recipe> parseRecipes(String response) throws Exception {
        String json = response.trim();
        // 去掉可能的 markdown 代码块标记 ```json ```
        if (json.startsWith("```")) {
            json = json.replaceAll("^```(?:json)?\\s*", "").replaceAll("\\s*```$", "").trim();
        }

        // 反序列化为内部临时记录类RawRecipe
        List<RawRecipe> rawRecipes = objectMapper.readValue(json, new TypeReference<>() {});

        List<Recipe> recipes = new ArrayList<>();
        for (RawRecipe raw : rawRecipes) {
            recipes.add(new Recipe(
                    raw.name,
                    defaultList(raw.mainIngredients),
                    defaultList(raw.extraIngredients),
                    defaultList(raw.steps)
            ));
        }
        return recipes;
    }

    private List<String> defaultList(List<String> list) {
        return list == null ? List.of() : list;
    }

    // 用于 JSON 反序列化的临时结构
    private record RawRecipe(
            String name,
            List<String> mainIngredients,
            List<String> extraIngredients,
            List<String> steps
    ) {
    }
}
