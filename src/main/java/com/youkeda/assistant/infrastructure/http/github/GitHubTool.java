package com.youkeda.assistant.infrastructure.http.github;

import com.fasterxml.jackson.databind.JsonNode;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;

import java.util.regex.Pattern;

/**
 * GitHub 仓库信息查询工具
 *
 * <p>查询指定 GitHub 仓库的详细信息，包括仓库描述、Star 数、Fork 数、
 * 主要编程语言、Issue 数量以及最后更新时间等。</p>
 *
 * <p>使用示例：
 * <pre>
 *   用户输入："https://github.com/facebook/react 这个项目怎么样？"
 *   LLM 提取参数：{"repo": "facebook/react"}
 *   工具返回：仓库描述、220000 Star、JavaScript 语言、800 Open Issues 等信息
 * </pre>
 * </p>
 *
 * <p>作为 Spring 组件，本类会被 {@link com.youkeda.assistant.platform.tool.provider.SmartToolProvider}
 * 自动扫描并注册为可用工具，无需手动配置。</p>
 */
@Component
@ToolBean
public final class GitHubTool {

    private static final Logger log = LoggerFactory.getLogger(GitHubTool.class);

    /**
     * 仓库名称格式校验正则表达式
     *
     * <p>匹配 {@code owner/repo} 格式，其中 owner 和 repo 只能包含：
     * 字母、数字、下划线、点号和连字符。</p>
     *
     * <p>示例：{@code facebook/react}、{@code microsoft/vscode-copilot}、{@code vuejs/vue}</p>
     */
    private static final Pattern REPO_PATTERN = Pattern.compile("^[a-zA-Z0-9_.-]+/[a-zA-Z0-9_.-]+$");

    private final GitHubClient gitHubClient;

    public GitHubTool(GitHubClient gitHubClient) {
        this.gitHubClient = gitHubClient;
    }

    /**
     * 查询 GitHub 仓库信息
     *
     * <p>当用户询问某个 GitHub 仓库的星标数、Fork 数、描述、编程语言等信息时调用此工具。</p>
     *
     * @param repo 仓库名称，格式为 owner/repo，例如 facebook/react
     * @return 仓库详细信息 JSON 字符串；参数错误或仓库不存在时返回错误提示
     */
    @Tool("查询 GitHub 仓库信息。当用户询问某个 GitHub 仓库的星标数、Fork 数、描述、编程语言等信息时调用此工具。参数格式为 owner/repo。")
    public String getRepoInfo(
            @P("需要查询的 GitHub 仓库名称，格式为 owner/repo，例如 facebook/react") String repo) {

        // 校验参数非空
        if (repo == null || repo.isBlank()) {
            return "错误：仓库名称不能为空，请使用 owner/repo 格式";
        }

        repo = repo.trim();

        // 校验 owner/repo 格式
        if (!REPO_PATTERN.matcher(repo).matches()) {
            return "错误：仓库格式无效，请使用 owner/repo 格式，例如 facebook/react";
        }

        // 解析 owner 和 repo
        String[] parts = repo.split("/", 2);
        String owner = parts[0];
        String repository = parts[1];

        // 调用 GitHub API
        try {
            var result = gitHubClient.getRepositoryInfo(owner, repository);

            if (result.isEmpty()) {
                return "未找到仓库 \"" + repo + "\" 的信息，请检查仓库名称";
            }

            JsonNode data = result.get();
            log.info("GitHub 仓库查询成功：{}", repo);
            return data.toString();

        } catch (HttpClientErrorException.NotFound e) {
            return "仓库 " + repo + " 不存在或无法访问";
        } catch (HttpClientErrorException.Forbidden e) {
            log.warn("GitHub API 请求被拒绝: {}", repo);
            return "GitHub API 请求被拒绝，请稍后重试";
        } catch (HttpClientErrorException.TooManyRequests e) {
            log.warn("GitHub API 请求过于频繁: {}", repo);
            return "GitHub API 请求过于频繁，请稍后重试";
        } catch (HttpClientErrorException e) {
            log.warn("GitHub API 请求失败: {} - {}", e.getStatusCode(), e.getMessage());
            return "GitHub API 请求失败: " + e.getStatusCode();
        } catch (Exception e) {
            log.error("GitHub 工具执行异常: {}", repo, e);
            return "内部错误: " + e.getMessage();
        }
    }
}
