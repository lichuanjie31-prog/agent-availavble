package com.youkeda.assistant.feature.chat.tool.steam;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
public class SteamHeatmapGenerator {

    private static final Logger log = LoggerFactory.getLogger(SteamHeatmapGenerator.class);
    private static final String OUTPUT_DIR = "steam-heatmaps";
    private static final int MAX_FILES = 10;

    /**
     * 根据热门游戏列表生成在线人数排行热点图 HTML 文件，返回文件保存路径。
     */
    public String generateTopGamesHeatmap(List<GameEntry> entries) {
        if (entries.isEmpty()) return "No data";
        return saveHtml(buildTopGamesHtml(entries), "steam_top" + entries.size());
    }

    /**
     * 根据个人游戏库数据生成游戏时长分布热点图 HTML 文件，返回文件保存路径。
     */
    public String generateMyLibraryHeatmap(List<GameEntry> entries) {
        if (entries.isEmpty()) return "No data";
        return saveHtml(buildMyLibraryHtml(entries), "steam_my_library");
    }

    /**
     * 构建热门游戏排行页面的完整 HTML 内容，包含 Chart.js 条形图和数据标签。
     */
    private String buildTopGamesHtml(List<GameEntry> entries) {
        String labels = buildLabels(entries);
        String data = buildData(entries);
        return "<!DOCTYPE html>\n"
            + "<html lang=\"zh-CN\">\n<head>\n<meta charset=\"UTF-8\">\n"
            + "<title>Steam Hot Games</title>\n"
            + "<script src=\"https://cdn.jsdelivr.net/npm/chart.js\"></script>\n"
            + "<style>\n"
            + "*{margin:0;padding:0;box-sizing:border-box;}\n"
            + "body{background:#1b2838;color:#c6d4df;padding:40px;font-family:-apple-system,'Microsoft YaHei',sans-serif;}\n"
            + "h1{color:#66c0f4;font-size:28px;margin-bottom:8px;}\n"
            + ".subtitle{color:#8f98a0;font-size:14px;margin-bottom:30px;}\n"
            + ".chart-container{background:#2a475e;border-radius:8px;padding:30px;max-width:1000px;margin:0 auto;}\n"
            + ".footer{text-align:center;color:#8f98a0;font-size:12px;margin-top:20px;}\n"
            + "</style>\n</head>\n<body>\n"
            + "<h1>Steam Top Games</h1>\n"
            + "<p class=\"subtitle\">Source: Steam Web API | " + now() + "</p>\n"
            + "<div class=\"chart-container\"><canvas id=\"chart\"></canvas></div>\n"
            + "<div class=\"footer\">Data snapshot - real-time values change continuously</div>\n"
            + "<script>\n"
            + "new Chart(document.getElementById('chart'),{type:'bar',data:{labels:[" + labels + "],datasets:[{"
            + "label:'Current Players',data:[" + data + "],"
            + "backgroundColor:['#66c0f4','#a4d007','#c6e618','#f6c35e','#e65c5c','#8f98a0','#f8a04b','#5aa9d9','#7cba5c','#d97c7c','#b4a0d4','#6fc4b4','#d9c86c','#e88c5c','#7cc4d4','#a0d46c','#d46c9c','#6c9cd4','#9cd46c','#d49c6c'],"
            + "borderRadius:4}]},"
            + "options:{indexAxis:'y',responsive:true,plugins:{legend:{display:false}},"
            + "scales:{x:{grid:{color:'rgba(198,212,223,0.1)'},ticks:{color:'#c6d4df',"
            + "callback:v=>v>=10000?(v/10000).toFixed(1)+'w':v}},"
            + "y:{grid:{display:false},ticks:{color:'#c6d4df',font:{size:12}}}}}}\n"
            + "</script>\n</body>\n</html>";
    }

    /**
     * 构建游戏时长分布页面的完整 HTML 内容，包含 Chart.js 条形图和游戏名称标签。
     */
    private String buildMyLibraryHtml(List<GameEntry> entries) {
        String labels = buildLabels(entries);
        String data = buildData(entries);
        return "<!DOCTYPE html>\n"
            + "<html lang=\"zh-CN\">\n<head>\n<meta charset=\"UTF-8\">\n"
            + "<title>My Steam Library</title>\n"
            + "<script src=\"https://cdn.jsdelivr.net/npm/chart.js\"></script>\n"
            + "<style>\n"
            + "*{margin:0;padding:0;box-sizing:border-box;}\n"
            + "body{background:#1b2838;color:#c6d4df;padding:40px;font-family:-apple-system,'Microsoft YaHei',sans-serif;}\n"
            + "h1{color:#66c0f4;font-size:28px;margin-bottom:8px;}\n"
            + ".subtitle{color:#8f98a0;font-size:14px;margin-bottom:30px;}\n"
            + ".chart-container{background:#2a475e;border-radius:8px;padding:30px;max-width:1000px;margin:0 auto;}\n"
            + ".footer{text-align:center;color:#8f98a0;font-size:12px;margin-top:20px;}\n"
            + "</style>\n</head>\n<body>\n"
            + "<h1>My Steam Library</h1>\n"
            + "<p class=\"subtitle\">Source: Steam Web API | " + now() + "</p>\n"
            + "<div class=\"chart-container\"><canvas id=\"chart\"></canvas></div>\n"
            + "<div class=\"footer\">Top 30 games by playtime</div>\n"
            + "<script>\n"
            + "new Chart(document.getElementById('chart'),{type:'bar',data:{labels:[" + labels + "],datasets:[{"
            + "label:'Hours Played',data:[" + data + "],backgroundColor:'#66c0f4',borderRadius:4}]},"
            + "options:{indexAxis:'y',responsive:true,plugins:{legend:{display:false}},"
            + "scales:{x:{grid:{color:'rgba(198,212,223,0.1)'},ticks:{color:'#c6d4df'},"
            + "title:{display:true,text:'Hours',color:'#8f98a0'}},"
            + "y:{grid:{display:false},ticks:{color:'#c6d4df',font:{size:12}}}}}}\n"
            + "</script>\n</body>\n</html>";
    }

    /**
     * 从 GameEntry 列表中提取所有游戏名称，拼接为 Chart.js 所需的 JSON 字符串标签数组。
     */
    private String buildLabels(List<GameEntry> entries) {
        var sb = new StringBuilder();
        for (int i = 0; i < entries.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(entries.get(i).name().replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
        }
        return sb.toString();
    }

    /**
     * 从 GameEntry 列表中提取所有数值数据，拼接为 Chart.js 所需的逗号分隔数字字符串。
     */
    private String buildData(List<GameEntry> entries) {
        var sb = new StringBuilder();
        for (int i = 0; i < entries.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(entries.get(i).value());
        }
        return sb.toString();
    }

    /**
     * 获取当前时间的格式化字符串（yyyy-MM-dd HH:mm），用于页面时间戳显示。
     */
    private String now() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }

    /**
     * 将 HTML 内容写入文件，文件名添加时间戳前缀，自动创建父目录并返回绝对路径。
     */
    private String saveHtml(String html, String prefix) {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        Path out = Paths.get(OUTPUT_DIR, prefix + "_" + ts + ".html");
        try {
            Files.createDirectories(out.getParent());
            Files.writeString(out, html);
            cleanupOldFiles(out.getParent());
            return out.toAbsolutePath().toString();
        } catch (IOException e) {
            log.error("Save failed", e);
            return "Error: " + e.getMessage();
        }
    }

    /**
     * 清理热点图文件目录，超过 {@link #MAX_FILES} 个时删除最旧的文件（按最后修改时间）。
     * 仅删除通过本工具生成的 .html 文件，不影响其他文件。
     */
    private void cleanupOldFiles(Path dir) {
        try (var stream = Files.newDirectoryStream(dir, "*.html")) {
            var files = new ArrayList<Path>();
            stream.forEach(files::add);
            if (files.size() <= MAX_FILES) return;

            // 按最后修改时间升序（最旧的在前）
            files.sort(Comparator.comparingLong(f -> {
                try { return Files.getLastModifiedTime(f).toMillis(); }
                catch (IOException e) { return 0L; }
            }));

            int toDelete = files.size() - MAX_FILES;
            for (int i = 0; i < toDelete; i++) {
                try {
                    Files.delete(files.get(i));
                    log.info("删除旧热点图文件: {}", files.get(i).getFileName());
                } catch (IOException e) {
                    log.warn("删除旧热点图文件失败: {}", files.get(i).getFileName(), e);
                }
            }
        } catch (IOException e) {
            log.warn("扫描热点图目录失败，跳过清理", e);
        }
    }

    /**
     * 游戏数据条目记录，包含游戏名称、数值（在线人数或游戏时长）和 Steam App ID。
     */
    public record GameEntry(String name, int value, int appid) {}

    // ==================== PNG 图片生成 ====================

    /** 图片宽度 */
    private static final int IMG_W = 750;
    /** 每行高度 */
    private static final int ROW_H = 34;
    /** 左侧留白（游戏名称） */
    private static final int LEFT_M = 10;
    /** 名称区宽度 */
    private static final int NAME_W = 190;
    /** 右侧留白（数值） */
    private static final int RIGHT_M = 10;
    /** 数值区宽度 */
    private static final int VAL_W = 70;

    /**
     * 生成 Steam 热点图 PNG 字节，使用 Java2D 绘制水平条形图。
     */
    public byte[] generateChartPngBytes(List<GameEntry> entries, String title, String valueLabel) {
        int n = Math.min(entries.size(), 30);
        int h = 80 + n * ROW_H + 30;
        BufferedImage img = new BufferedImage(IMG_W, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            // 抗锯齿
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // 背景
            g.setColor(new Color(0x1b, 0x28, 0x38));
            g.fillRect(0, 0, IMG_W, h);

            // 标题
            g.setColor(new Color(0x66, 0xc0, 0xf4));
            g.setFont(new Font("Microsoft YaHei", Font.BOLD, 20));
            g.drawString(title, LEFT_M, 35);

            // 副标题
            g.setColor(new Color(0x8f, 0x98, 0xa0));
            g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 11));
            g.drawString(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")), LEFT_M, 55);

            // 画分隔线
            g.setColor(new Color(0x2a, 0x47, 0x5e));
            g.drawLine(LEFT_M, 68, IMG_W - RIGHT_M, 68);

            // 计算最大值
            int maxVal = 1;
            for (int i = 0; i < n; i++) {
                if (entries.get(i).value() > maxVal) maxVal = entries.get(i).value();
            }
            int barMaxW = IMG_W - LEFT_M - NAME_W - VAL_W - 20;

            int barY = 85;
            for (int i = 0; i < n; i++) {
                GameEntry entry = entries.get(i);
                int val = entry.value();
                int barW = (int) ((double) val / maxVal * barMaxW);

                // 游戏名（截断）
                g.setColor(new Color(0xc6, 0xd4, 0xdf));
                g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 12));
                String name = entry.name();
                if (name.length() > 14) name = name.substring(0, 13) + "…";
                g.drawString(name, LEFT_M, barY + 12);

                // 条形
                Color barColor = getBarColor(i);
                g.setColor(barColor);
                g.fillRoundRect(LEFT_M + NAME_W + 5, barY, Math.max(barW, 2), 22, 4, 4);

                // 数值
                g.setColor(new Color(0xc6, 0xd4, 0xdf));
                g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 11));
                String valStr = formatChartValue(val, valueLabel);
                g.drawString(valStr, LEFT_M + NAME_W + 10 + Math.max(barW, 2) + 5, barY + 15);

                barY += ROW_H;
            }
        } finally {
            g.dispose();
        }

        // 转 PNG 字节
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(img, "PNG", baos);
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("热点图 PNG 编码失败", e);
        }
    }

    /**
     * 各行条形的颜色（Steam 风格配色循环）。
     */
    private Color getBarColor(int index) {
        return switch (index % 20) {
            case 0 -> new Color(0x66, 0xc0, 0xf4);
            case 1 -> new Color(0xa4, 0xd0, 0x07);
            case 2 -> new Color(0xc6, 0xe6, 0x18);
            case 3 -> new Color(0xf6, 0xc3, 0x5e);
            case 4 -> new Color(0xe6, 0x5c, 0x5c);
            case 5 -> new Color(0x8f, 0x98, 0xa0);
            case 6 -> new Color(0xf8, 0xa0, 0x4b);
            case 7 -> new Color(0x5a, 0xa9, 0xd9);
            case 8 -> new Color(0x7c, 0xba, 0x5c);
            case 9 -> new Color(0xd9, 0x7c, 0x7c);
            case 10 -> new Color(0xb4, 0xa0, 0xd4);
            case 11 -> new Color(0x6f, 0xc4, 0xb4);
            case 12 -> new Color(0xd9, 0xc8, 0x6c);
            case 13 -> new Color(0xe8, 0x8c, 0x5c);
            case 14 -> new Color(0x7c, 0xc4, 0xd4);
            case 15 -> new Color(0xa0, 0xd4, 0x6c);
            case 16 -> new Color(0xd4, 0x6c, 0x9c);
            case 17 -> new Color(0x6c, 0x9c, 0xd4);
            case 18 -> new Color(0x9c, 0xd4, 0x6c);
            default -> new Color(0xd4, 0x9c, 0x6c);
        };
    }

    /**
     * 格式化数值，超过一万显示"万"单位。
     */
    private String formatChartValue(int val, String label) {
        String num;
        if (val >= 1_000_000) num = String.format("%.1fw", val / 10000.0);
        else if (val >= 10_000) num = (val / 10000) + "w";
        else if (val >= 1000) num = (val / 1000) + "k";
        else num = String.valueOf(val);
        return label != null ? num + label : num;
    }
}
