package com.youkeda.assistant.feature.chat.tool.recipe;

import java.util.List;

/**
 * 菜谱推荐结果
 */
public record RecipeResult(
        /**
         * 是否成功
         */
        boolean success,

        /**
         * 提示信息或错误说明
         */
        String message,

        /**
         * 推荐菜谱列表
         */
        List<Recipe> recipes
) {

    //成功
    public static RecipeResult ok(String message, List<Recipe> recipes) {
        return new RecipeResult(true, message, recipes);
    }
    //失败
    public static RecipeResult fail(String message) {
        return new RecipeResult(false, message, List.of());
    }
}
