package com.youkeda.assistant.feature.chat.tool.recipe;

import java.util.List;

/**
 * 单道菜谱
 */
public record Recipe(
        /**
         * 菜谱名称
         */
        String name,

        /**
         * 用户已提供的食材（本道菜会用到的）
         */
        List<String> mainIngredients,

        /**
         * 需要额外准备的食材（尽量少）
         */
        List<String> extraIngredients,

        /**
         * 详细制作步骤
         */
        List<String> steps
) {
}
