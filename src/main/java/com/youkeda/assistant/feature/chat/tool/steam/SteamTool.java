package com.youkeda.assistant.feature.chat.tool.steam;

import com.fasterxml.jackson.databind.JsonNode;
import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Optional;

@Component
@ToolBean
public class SteamTool {

    private static final Logger log = LoggerFactory.getLogger(SteamTool.class);

    private final SteamClient steamClient;
    private final SteamHeatmapGenerator heatmapGenerator;

    /**
     * 构造 SteamTool，注入 SteamClient 数据层和 SteamHeatmapGenerator 图表生成器。
     */
    public SteamTool(SteamClient steamClient, SteamHeatmapGenerator heatmapGenerator) {
        this.steamClient = steamClient;
        this.heatmapGenerator = heatmapGenerator;
    }

    /**
     * 根据游戏英文名查询 Steam 商店详情，包括简介、价格、评分、类型和当前在线人数。
     */
    @Tool("查询 Steam 游戏的详细信息，包括简介、价格、评分、类型、当前在线人数等。输入游戏英文名即可。")
    public String getGameInfo(
            @P("游戏英文名称，例如 Dota 2、Counter-Strike 2、PUBG: BATTLEGROUNDS、Elden Ring 等") String gameName) {

        if (gameName == null || gameName.isBlank()) {
            return "错误：请输入游戏名称";
        }
        if (gameName.length() > 100) {
            return "错误：游戏名称过长";
        }

        Optional<Integer> appIdOpt = steamClient.findAppId(gameName);
        if (appIdOpt.isEmpty()) {
            return "未找到游戏 \"" + gameName + "\"，请检查游戏英文名是否正确";
        }
        int appId = appIdOpt.get();

        var sb = new StringBuilder();

        Optional<JsonNode> details = steamClient.getGameDetails(appId);
        if (details.isPresent()) {
            JsonNode d = details.get();
            String name = d.path("name").asText(gameName);
            String desc = d.path("short_description").asText("暂无简介");
            String price = extractPrice(d);
            String rating = extractRating(d);
            String genres = extractGenres(d);
            String releaseDate = d.path("release_date").path("date").asText("未知");
            String developers = extractDevelopers(d);

            sb.append("游戏：").append(name).append("\n");
            sb.append("发行日期：").append(releaseDate).append("\n");
            sb.append("开发商：").append(developers).append("\n");
            sb.append("类型：").append(genres).append("\n");
            sb.append("价格：").append(price).append("\n");
            sb.append("好评率：").append(rating).append("\n");
            sb.append("简介：").append(desc).append("\n\n");
        } else {
            sb.append("游戏：").append(gameName).append("\n（商店详情暂未获取到）\n\n");
        }

        Optional<JsonNode> players = steamClient.getCurrentPlayers(appId);
        if (players.isPresent()) {
            int count = players.get().path("player_count").asInt(0);
            sb.append("当前在线人数：").append(formatNumber(count)).append("\n");
        }

        sb.append("Steam 页面：https://store.steampowered.com/app/").append(appId);
        return sb.toString();
    }

    /**
     * 查询当前用户的 Steam 游戏库，按总游戏时长降序排列，支持 limit 参数限制返回数量。
     */
    @Tool("查询自己 Steam 库中的游戏列表，包含游戏名和总游戏时长（按时长降序排列）")
    public String getMyLibrary(
            @P(value = "返回前多少款游戏，默认 20", required = false) Integer limit) {

        if (limit == null || limit < 1) limit = 20;

        Optional<JsonNode> games = steamClient.getOwnedGames();
        if (games.isEmpty()) {
            return "获取游戏库失败，请检查 STEAM_API_KEY 和 STEAM_STEAM_ID 环境变量是否配置正确";
        }

        JsonNode gameList = games.get();
        if (!gameList.isArray() || gameList.isEmpty()) {
            return "游戏库为空";
        }

        var list = new ArrayList<JsonNode>();
        gameList.forEach(list::add);
        list.sort((a, b) -> Integer.compare(
                b.path("playtime_forever").asInt(0),
                a.path("playtime_forever").asInt(0)));

        int total = list.size();
        if (list.size() > limit) list = new ArrayList<>(list.subList(0, limit));

        var sb = new StringBuilder();
        sb.append("我的 Steam 游戏库（共 ").append(total).append(" 款，展示前 ").append(list.size()).append("）\n\n");
        int rank = 1;
        for (JsonNode game : list) {
            String name = game.path("name").asText("未知");
            int minutes = game.path("playtime_forever").asInt(0);
            int hours = minutes / 60;
            sb.append(rank).append(". ").append(name).append(" — ");
            if (hours > 0) sb.append(hours).append(" 小时");
            else sb.append(minutes).append(" 分钟");
            sb.append("\n");
            rank++;
        }
        return sb.toString();
    }

    /**
     * 查询当前用户最近两周在 Steam 上游玩的游戏记录，包含游戏名和游戏时长。
     */
    @Tool("查询最近在 Steam 上玩过的游戏（近两周）")
    public String getRecentlyPlayed() {
        Optional<JsonNode> games = steamClient.getRecentlyPlayedGames();
        if (games.isEmpty()) {
            return "获取最近游戏失败，或近期没有玩过游戏";
        }
        JsonNode gameList = games.get();
        var sb = new StringBuilder();
        sb.append("最近玩过的游戏\n\n");
        for (JsonNode game : gameList) {
            String name = game.path("name").asText("未知");
            int minutes = game.path("playtime_2weeks").asInt(0);
            int hours = minutes / 60;
            int mins = minutes % 60;
            sb.append("• ").append(name);
            if (hours > 0) sb.append(" — ").append(hours).append(" 小时 ").append(mins).append(" 分钟");
            else sb.append(" — ").append(mins).append(" 分钟");
            sb.append("（近两周）\n");
        }
        return sb.toString();
    }

    /**
     * 根据 Steam 在线人数排行生成热门游戏热点图（HTML/Chart.js），可控制展示前 N 名。
     */
    @Tool("生成 Steam 热门游戏在线人数排行热点图（HTML 格式），可指定展示前几名")
    public String generateHeatmap(
            @P(value = "展示前多少名，默认 20，范围 1-100", required = false) Integer topN) {

        if (topN == null || topN < 1) topN = 1;
        if (topN > 100) topN = 100;

        Optional<JsonNode> ranks = steamClient.getTopGamesByPlayers();
        if (ranks.isEmpty()) {
            return "获取热门排行失败，请检查 STEAM_API_KEY 环境变量";
        }

        var entries = new ArrayList<SteamHeatmapGenerator.GameEntry>();
        for (JsonNode rank : ranks.get()) {
            int appid = rank.path("appid").asInt(0);
            int players = rank.path("concurrent_in_game").asInt(0);
            if (appid > 0 && players > 0) {
                String name = steamClient.getAppName(appid);
                if (name == null) name = "App " + appid;
                entries.add(new SteamHeatmapGenerator.GameEntry(name, players, appid));
            }
        }
        entries.sort((a, b) -> Integer.compare(b.value(), a.value()));
        if (entries.size() > topN) entries = new ArrayList<>(entries.subList(0, topN));

        String filePath = heatmapGenerator.generateTopGamesHeatmap(entries);

        // 生成 PNG 图片用于聊天框发送
        try {
            byte[] pngBytes = heatmapGenerator.generateChartPngBytes(entries, "Steam Top Games", "人在线");
            ImageBytesHolder.set(pngBytes);
        } catch (Exception e) {
            log.warn("热点图 PNG 生成失败，仅返回 HTML", e);
        }

        return "热点图已生成，共 " + entries.size() + " 款游戏。HTML 文件：" + filePath;
    }

    /**
     * 根据当前用户的 Steam 游戏库数据生成游戏时长分布热点图（HTML/Chart.js），取前 30 名。
     */
    @Tool("生成自己 Steam 游戏时长的分布热点图（HTML 格式），展示游戏时长排名")
    public String generateMyLibraryHeatmap() {
        Optional<JsonNode> games = steamClient.getOwnedGames();
        if (games.isEmpty()) {
            return "获取游戏库失败，请检查环境变量配置";
        }

        JsonNode gameList = games.get();
        var entries = new ArrayList<SteamHeatmapGenerator.GameEntry>();
        for (JsonNode game : gameList) {
            String name = game.path("name").asText("未知");
            int minutes = game.path("playtime_forever").asInt(0);
            int hours = minutes / 60;
            int appid = game.path("appid").asInt(0);
            if (hours > 0) {
                entries.add(new SteamHeatmapGenerator.GameEntry(name, hours, appid));
            }
        }
        entries.sort((a, b) -> Integer.compare(b.value(), a.value()));
        if (entries.size() > 30) entries = new ArrayList<>(entries.subList(0, 30));

        String filePath = heatmapGenerator.generateMyLibraryHeatmap(entries);

        // 生成 PNG 图片用于聊天框发送
        try {
            byte[] pngBytes = heatmapGenerator.generateChartPngBytes(entries, "My Steam Library", "小时");
            ImageBytesHolder.set(pngBytes);
        } catch (Exception e) {
            log.warn("游戏库热点图 PNG 生成失败，仅返回 HTML", e);
        }

        return "游戏时长热点图已生成，共 " + entries.size() + " 款游戏。HTML 文件：" + filePath;
    }

    // ==================== 辅助方法 ====================

    /**
     * 格式化数字为中文友好显示：超过一万显示"万"单位，超过百万显示小数。
     */
    private String formatNumber(int n) {
        if (n >= 1_000_000) return String.format("%.1f 万", n / 10_000.0);
        if (n >= 10_000) return (n / 10_000) + " 万";
        return String.format("%,d", n);
    }

    /**
     * 从游戏详情 JSON 中提取价格信息，免费游戏或缺失时返回"免费"或"未知"。
     */
    private String extractPrice(JsonNode d) {
        JsonNode price = d.path("price_overview");
        if (price.isMissingNode()) return "免费";
        if (price.path("initial").asInt(0) == 0) return "免费";
        return price.path("final_formatted").asText("未知");
    }

    /**
     * 从游戏详情 JSON 中提取评测/评分数据，返回评测总数或"暂无评分"。
     */
    private String extractRating(JsonNode d) {
        JsonNode ratings = d.path("recommendations");
        if (ratings.isMissingNode()) return "暂无评分";
        int total = ratings.path("total").asInt(0);
        return total > 0 ? total + " 条评测" : "暂无评分";
    }

    /**
     * 从游戏详情 JSON 中提取游戏类型/标签列表，用中文顿号连接多个类型名称。
     */
    private String extractGenres(JsonNode d) {
        JsonNode genres = d.path("genres");
        if (!genres.isArray()) return "未知";
        var names = new ArrayList<String>();
        genres.forEach(g -> names.add(g.path("description").asText()));
        return String.join("、", names);
    }

    /**
     * 从游戏详情 JSON 中提取开发商信息，返回第一个开发商名称或"未知"。
     */
    private String extractDevelopers(JsonNode d) {
        JsonNode devs = d.path("developers");
        if (!devs.isArray() || devs.isEmpty()) return "未知";
        return devs.get(0).asText();
    }
}
