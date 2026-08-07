package com.youkeda.assistant.platform.skill.builtin;

import com.youkeda.assistant.platform.skill.Skill;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 开发工具 Skill。
 *
 * <p>包含 GitHub 查询、提示词优化、文档生成和桌面启动工具的回复规则。</p>
 */
@Component
public class DevToolsSkill implements Skill {

    @Override
    public boolean isEnabled() {
        return false;
    }

    @Override
    public String getName() {
        return "dev-tools";
    }

    @Override
    public String getDescription() {
        return "开发工具的响应规则";
    }

    @Override
    public List<String> getBoundTools() {
        return List.of(
            "getRepoInfo",
            "optimize",
            "createDocument",
            "register",
            "launch",
            "listCommands",
            "searchFile"
        );
    }

    @Override
    public int getPriority() {
        return 60;
    }

    @Override
    public String getPromptSegment() {
        return """
            ## 开发工具响应规则

            ### GitHub 仓库查询响应格式
            - 显示仓库名称
            - 显示 Star 数、Fork 数
            - 显示描述
            - 显示编程语言
            - 显示最近更新时间
            - 使用 emoji：⭐🍴

            ### 提示词优化响应格式
            - 显示优化后的提示词
            - 说明优化点（可选）
            - 保持简洁明了
            - 使用 emoji：✨

            ### 文档生成响应格式
            - 确认文档已生成
            - 显示文件路径
            - 显示文件格式（Word/PDF/TXT）
            - 提示将发送文件
            - 使用 emoji：📄

            ### 桌面启动响应格式
            - 启动确认：已启动「文件名」，使用 emoji：🚀
            - 注册确认：注册成功，提示用户现在可以说命令名打开
            - 注册失败：直接说明原因（路径不存在、命令已存在、参数为空）和解决建议
            - 列表显示：带序号展示所有已注册命令，使用 emoji：📋
            - 列表为空：引导用户先搜索文件再注册
            - 文件搜索：展示匹配到的路径列表（带序号），引导用户复制路径去注册
            - 搜索无结果：建议精确关键词或手动查找路径
            """;
    }
}
