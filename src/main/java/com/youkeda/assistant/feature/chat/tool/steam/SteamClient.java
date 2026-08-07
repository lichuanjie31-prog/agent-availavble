package com.youkeda.assistant.feature.chat.tool.steam;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.ClientHttpRequestFactorySettings;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import org.springframework.http.client.JdkClientHttpRequestFactory;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.net.http.HttpClient;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;

/**
 * Steam API 客户端。
 * <p>
 * 封装对 Steam Web API 的 HTTP 调用，包括公开接口和需认证的接口。
 * 配置通过环境变量提供：
 * <ul>
 *   <li>STEAM_API_KEY — Steam Web API Key（https://steamcommunity.com/dev/apikey）</li>
 *   <li>STEAM_STEAM_ID — Steam 64 位用户 ID（https://steamid.io/ 查询）</li>
 * </ul>
 */
@Component
public class SteamClient {

    private static final Logger log = LoggerFactory.getLogger(SteamClient.class);

    private static final String STEAM_API_BASE = "https://api.steampowered.com";
    private static final String STEAM_STORE_BASE = "https://store.steampowered.com/api";

    private final RestClient steamApiClient;
    private final RestClient storeClient;
    private final ObjectMapper objectMapper;

    /** 从环境变量读取 */
    private final String apiKey;
    private final String steamId;

    /** 缓存：游戏名(小写) → appid */
    private Map<String, Integer> appIdCache;
    /** 反向缓存：appid → 游戏名 */
    private Map<Integer, String> appNameCache;

    /**
     * 构造 SteamClient，初始化三个 RestClient 实例（API、商店、合作伙伴），均配置 10 秒超时。
     */
    public SteamClient(RestClient.Builder restClientBuilder,
                       ObjectMapper objectMapper,
                       @Value("${steam.api-key:}") String apiKey,
                       @Value("${steam.steam-id:}") String steamId) {
        var timeout = ClientHttpRequestFactorySettings.DEFAULTS
                .withConnectTimeout(Duration.ofSeconds(10))
                .withReadTimeout(Duration.ofSeconds(10));

        this.steamApiClient = createPermissiveRestClient(restClientBuilder, STEAM_API_BASE, timeout);
        this.storeClient = createPermissiveRestClient(restClientBuilder, STEAM_STORE_BASE, timeout);
        this.objectMapper = objectMapper;
        // 优先从配置文件读取，fallback 到环境变量
        this.apiKey = (apiKey != null && !apiKey.isBlank()) ? apiKey : System.getenv("STEAM_API_KEY");
        this.steamId = (steamId != null && !steamId.isBlank()) ? steamId : System.getenv("STEAM_STEAM_ID");
    }

    // ==================== 公开接口（无需 Key）====================

    /**
     * 根据游戏英文名查询 appId（模糊匹配，第一次调用会加载完整 AppList）。
     */
    public Optional<Integer> findAppId(String gameName) {
        loadAppListIfNeeded();
        String lower = gameName.toLowerCase().trim();
        Integer exact = appIdCache.get(lower);
        if (exact != null) return Optional.of(exact);
        // 模糊匹配：包含关系
        for (var entry : appIdCache.entrySet()) {
            if (entry.getKey().contains(lower) || lower.contains(entry.getKey())) {
                return Optional.of(entry.getValue());
            }
        }
        return Optional.empty();
    }

    /**
     * 根据 appId 获取游戏名。
     * <p>
     * 优先从 AppList 缓存查找，未命中时实时调用 Store API 获取并缓存结果。
     */
    public String getAppName(int appId) {
        loadAppListIfNeeded();
        String name = appNameCache.get(appId);
        if (name != null) return name;
        // 缓存未命中，实时查 Store API
        return fetchAppNameFromStore(appId);
    }

    /**
     * 兜底：实时调用 Steam Store API 查询单个游戏的名称，查询成功则加入缓存。
     */
    private String fetchAppNameFromStore(int appId) {
        try {
            JsonNode res = storeClient.get()
                    .uri(ub -> ub
                            .path("/appdetails")
                            .queryParam("appids", appId)
                            .build())
                    .retrieve()
                    .body(JsonNode.class);
            if (res == null) return null;
            JsonNode game = res.path(String.valueOf(appId));
            if (!game.path("success").asBoolean()) return null;
            String name = game.path("data").path("name").asText(null);
            if (name != null && !name.isEmpty()) {
                // 加入缓存，后续不再走 Store API
                appNameCache.put(appId, name);
                appIdCache.put(name.toLowerCase(), appId);
                return name;
            }
        } catch (Exception e) {
            log.debug("Store API 查游戏名失败, appId={}", appId, e);
        }
        return null;
    }

    /**
     * 获取游戏当前在线人数。
     */
    public Optional<JsonNode> getCurrentPlayers(int appId) {
        try {
            JsonNode res = steamApiClient.get()
                    .uri(ub -> ub
                            .path("/ISteamUserStats/GetNumberOfCurrentPlayers/v1/")
                            .queryParam("appid", appId)
                            .build())
                    .retrieve()
                    .body(JsonNode.class);
            if (res == null) return Optional.empty();
            JsonNode response = res.path("response");
            if (response.path("result").asInt() != 1) return Optional.empty();
            return Optional.of(response);
        } catch (Exception e) {
            log.warn("获取在线人数失败, appId={}", appId, e);
            return Optional.empty();
        }
    }

    /**
     * 获取游戏商店详情（简介、价格、评分等，中文数据）。
     */
    public Optional<JsonNode> getGameDetails(int appId) {
        try {
            JsonNode res = storeClient.get()
                    .uri(ub -> ub
                            .path("/appdetails")
                            .queryParam("appids", appId)
                            .queryParam("cc", "cn")
                            .queryParam("l", "zh")
                            .build())
                    .retrieve()
                    .body(JsonNode.class);
            if (res == null) return Optional.empty();
            JsonNode game = res.path(String.valueOf(appId));
            if (!game.path("success").asBoolean()) return Optional.empty();
            return Optional.of(game.path("data"));
        } catch (Exception e) {
            log.warn("获取游戏详情失败, appId={}", appId, e);
            return Optional.empty();
        }
    }

    // ==================== 需认证接口（需要 API Key）====================

    /**
     * 获取自己的 Steam 游戏库（含游戏名和游戏时长）。
     */
    public Optional<JsonNode> getOwnedGames() {
        return doGetOwnedGames(steamId);
    }

    /**
     * 根据指定的 Steam ID 获取该用户的游戏库，用于查询其他公开用户的游戏列表。
     */
    public Optional<JsonNode> getOwnedGames(String steamId) {
        return doGetOwnedGames(steamId);
    }

    /**
     * 内部方法：调用 Steam API 获取指定用户的游戏库列表，包含游戏名和游戏时长。
     */
    private Optional<JsonNode> doGetOwnedGames(String steamId) {
        try {
            JsonNode res = callAuthenticated("/IPlayerService/GetOwnedGames/v1/",
                    ub -> ub
                            .queryParam("steamid", steamId)
                            .queryParam("include_appinfo", true)
                            .queryParam("include_played_free_games", true));
            if (res == null) return Optional.empty();
            JsonNode games = res.path("response").path("games");
            if (games.isMissingNode() || !games.isArray()) return Optional.empty();
            return Optional.of(games);
        } catch (Exception e) {
            log.warn("获取游戏库失败", e);
            return Optional.empty();
        }
    }

    /**
     * 获取最近玩过的游戏。
     */
    public Optional<JsonNode> getRecentlyPlayedGames() {
        return doGetRecentlyPlayedGames(steamId);
    }

    /**
     * 根据指定的 Steam ID 获取该用户最近玩过的游戏，支持查询其他用户近期游戏记录。
     */
    public Optional<JsonNode> getRecentlyPlayedGames(String steamId) {
        return doGetRecentlyPlayedGames(steamId);
    }

    /**
     * 内部方法：调用 Steam API 获取指定用户最近玩过的游戏列表（近两周）。
     */
    private Optional<JsonNode> doGetRecentlyPlayedGames(String steamId) {
        try {
            JsonNode res = callAuthenticated("/IPlayerService/GetRecentlyPlayedGames/v1/",
                    ub -> ub
                            .queryParam("steamid", steamId)
                            .queryParam("count", 10));
            if (res == null) return Optional.empty();
            JsonNode games = res.path("response").path("games");
            if (games.isMissingNode() || !games.isArray()) return Optional.empty();
            return Optional.of(games);
        } catch (Exception e) {
            log.warn("获取最近游戏失败", e);
            return Optional.empty();
        }
    }

    /**
     * 获取当前在线人数最多的游戏排行。
     */
    public Optional<JsonNode> getTopGamesByPlayers() {
        try {
            JsonNode res = callAuthenticated("/ISteamChartsService/GetGamesByConcurrentPlayers/v1/",
                    ub -> {});
            if (res == null) return Optional.empty();
            JsonNode rank = res.path("response").path("ranks");
            if (rank.isMissingNode() || !rank.isArray()) return Optional.empty();
            return Optional.of(rank);
        } catch (Exception e) {
            log.warn("获取热门排行失败", e);
            return Optional.empty();
        }
    }

    // ==================== 内部方法 ====================

    /**
     * 延迟加载 Steam 全部游戏列表（AppList），通过 IStoreService/GetAppList/v1 分页拉取。
     * <p>
     * 此接口需要 API Key，但走 api.steampowered.com 域名（非 partner.steam-api.com）。
     * 不走 Key 的 ISteamApps/GetAppList/v2 已废弃（返回 404）。
     */
    private void loadAppListIfNeeded() {
        if (appIdCache != null) return;
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("STEAM_API_KEY 未配置，无法加载 AppList");
            appIdCache = new HashMap<>();
            appNameCache = new HashMap<>();
            return;
        }
        appIdCache = new HashMap<>();
        appNameCache = new HashMap<>();
        int lastAppId = 0;
        int totalLoaded = 0;
        try {
            do {
                final int pageLast = lastAppId;
                JsonNode res = steamApiClient.get()
                        .uri(ub -> ub
                                .path("/IStoreService/GetAppList/v1/")
                                .queryParam("key", apiKey)
                                .queryParam("last_appid", pageLast)
                                .queryParam("max_results", 50000)
                                .queryParam("include_games", true)
                                .queryParam("include_dlc", false)
                                .queryParam("include_software", false)
                                .queryParam("include_videos", false)
                                .queryParam("include_hardware", false)
                                .build())
                        .retrieve()
                        .body(JsonNode.class);
                if (res == null) break;
                JsonNode response = res.path("response");
                JsonNode apps = response.path("apps");
                if (!apps.isArray() || apps.isEmpty()) break;
                for (JsonNode app : apps) {
                    String name = app.path("name").asText("");
                    int id = app.path("appid").asInt(0);
                    if (!name.isEmpty() && id > 0) {
                        appIdCache.put(name.toLowerCase(), id);
                        appNameCache.put(id, name);
                        lastAppId = id;
                    }
                }
                totalLoaded += apps.size();
            } while (totalLoaded > 0 && totalLoaded % 50000 == 0);
            log.info("Steam AppList 加载完成，共 {} 个应用", appIdCache.size());
        } catch (Exception e) {
            log.warn("Steam AppList 加载失败（已加载 {} 条）", totalLoaded, e);
        }
    }

    /**
     * 调用需要 API Key 认证的 Steam 接口，自动拼接 key 参数并执行 HTTP GET 请求。
     */
    private JsonNode callAuthenticated(String path,
                                       Consumer<org.springframework.web.util.UriBuilder> customizer) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Steam API Key 未配置，请在环境变量中设置 STEAM_API_KEY");
        }
        return steamApiClient.get()
                .uri(ub -> {
                    ub.path(path).queryParam("key", apiKey);
                    customizer.accept(ub);
                    return ub.build();
                })
                .retrieve()
                .body(JsonNode.class);
    }

    /**
     * 创建一个跳过 SSL 证书验证的 RestClient，用于解决 api.steampowered.com 的 PKIX 证书验证失败问题。
     * <p>
     * 使用 Java 内置 HttpClient（非弃用的 OkHttp3ClientHttpRequestFactory），信任所有证书和主机名。
     * 仅用于开发/个人 Bot 场景，不适用于生产环境。
     */
    private static RestClient createPermissiveRestClient(RestClient.Builder builder,
                                                         String baseUrl,
                                                         ClientHttpRequestFactorySettings timeout) {
        try {
            TrustManager[] trustAll = new TrustManager[]{
                    new X509TrustManager() {
                        public void checkClientTrusted(X509Certificate[] chain, String authType) {}
                        public void checkServerTrusted(X509Certificate[] chain, String authType) {}
                        public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                    }
            };
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, trustAll, new SecureRandom());

            var sslParams = new SSLParameters();
            sslParams.setEndpointIdentificationAlgorithm("");

            HttpClient httpClient = HttpClient.newBuilder()
                    .sslContext(sslContext)
                    .sslParameters(sslParams)
                    .connectTimeout(timeout.connectTimeout())
                    .build();

            var factory = new JdkClientHttpRequestFactory(httpClient);
            factory.setReadTimeout(timeout.readTimeout());

            return builder
                    .baseUrl(baseUrl)
                    .requestFactory(factory)
                    .build();
        } catch (Exception e) {
            throw new RuntimeException("创建跳过 SSL 验证的 RestClient 失败", e);
        }
    }
}
