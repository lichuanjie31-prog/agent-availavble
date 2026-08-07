package com.youkeda.assistant.infrastructure.http.github;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.Optional;

/**
 * GitHub REST API 客户端
 *
 * <p>负责调用 GitHub 公开 API 查询仓库信息，无需认证即可访问公开仓库。</p>
 *
 * @see <a href="https://docs.github.com/en/rest">GitHub REST API 文档</a>
 */
@Component
public class GitHubClient {

    private static final String GITHUB_API_BASE = "https://api.github.com/repos/";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public GitHubClient(RestClient.Builder restClientBuilder, ObjectMapper objectMapper) {
        this.restClient = restClientBuilder
                .baseUrl(GITHUB_API_BASE)
                .defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .build();
        this.objectMapper = objectMapper;
    }

    /**
     * 查询指定仓库的详细信息
     *
     * @param owner 仓库所有者，如 "facebook"
     * @param repo  仓库名称，如 "react"
     * @return 仓库信息 JSON 节点；仓库不存在时返回 Optional.empty()
     * @throws HttpClientErrorException API 返回客户端错误（403/429 等）
     */
    public Optional<JsonNode> getRepositoryInfo(String owner, String repo) {
        String path = owner + "/" + repo;

        JsonNode response = restClient.get()
                .uri(path)
                .retrieve()
                .body(JsonNode.class);

        if (response == null) {
            return Optional.empty();
        }

        var data = objectMapper.createObjectNode()
                .put("full_name", response.path("full_name").asText(""))
                .put("description", response.path("description").asText(""))
                .put("html_url", response.path("html_url").asText(""))
                .put("stargazers_count", response.path("stargazers_count").asInt(0))
                .put("forks_count", response.path("forks_count").asInt(0))
                .put("watchers_count", response.path("watchers_count").asInt(0))
                .put("open_issues_count", response.path("open_issues_count").asInt(0))
                .put("language", response.path("language").asText(""))
                .put("license", response.path("license").path("name").asText(""))
                .put("created_at", response.path("created_at").asText(""))
                .put("updated_at", response.path("updated_at").asText(""))
                .put("is_private", response.path("private").asBoolean(false))
                .put("is_fork", response.path("fork").asBoolean(false));

        return Optional.of(data);
    }
}
