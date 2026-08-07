package com.youkeda.assistant.feature.chat.tool.launch;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 文件搜索工具
 *
 * 在电脑磁盘的常用安装目录下搜索可执行文件（.exe），返回匹配的路径列表。
 * 搜索结果可供 LaunchTool.register() 使用。
 *
 * 搜索范围：
 *   - C:\Program Files\
 *   - C:\Program Files (x86)\
 *   - C:\Users\<当前用户>\AppData\Local\Programs\
 *   - D:\Program Files\
 *   - D:\（一级子目录）
 */
@Component
@ToolBean
public final class FileSearchTool {

    private static final Logger log = LoggerFactory.getLogger(FileSearchTool.class);

    /** 搜索结果上限 */
    private static final int MAX_RESULTS = 20;

    /** 单次搜索超时（秒） */
    private static final int SEARCH_TIMEOUT_SECONDS = 15;

    /** 要搜索的根目录列表 */
    private static final List<Path> SEARCH_ROOTS = List.of(
            Paths.get("C:\\Program Files"),
            Paths.get("C:\\Program Files (x86)"),
            Paths.get(System.getProperty("user.home") + "\\AppData\\Local\\Programs"),
            Paths.get("D:\\Program Files"),
            Paths.get("D:\\")
    );

    /** 默认搜索深度 */
    private static final int DEFAULT_DEPTH = 3;

    // ================================================================
    //  @Tool 方法
    // ================================================================

    @Tool("在电脑上搜索可执行文件(.exe)或程序的位置。"
        + "当用户想注册一键启动但不知道 exe 的完整路径时使用此工具先搜索。"
        + "返回匹配的路径列表，用户可以选择其中一个路径去注册。")
    public String searchFile(
            @P("要搜索的文件名或关键词，例如：idea64、chrome、notepad、WeChat。"
               + "可以不输入完整文件名，工具会自动模糊匹配。"
               + "示例：\"idea64\"、\"chrome\"、\"notepad\"")
            String keyword) {

        // ---- 输入校验 ----
        if (keyword == null || keyword.isBlank()) {
            log.warn("searchFile 被调用但关键词为空");
            return "请输入要搜索的文件名或关键词，例如：idea64、chrome、notepad";
        }

        String trimmed = keyword.trim();
        if (trimmed.length() > 100) {
            return "关键词过长，请缩短到 100 字符以内";
        }

        log.info("开始搜索文件: keyword={}", trimmed);

        // ---- 后台线程执行搜索，带超时 ----
        var executor = Executors.newSingleThreadExecutor(r -> {
            var t = new Thread(r, "file-search-" + trimmed);
            t.setDaemon(true);
            return t;
        });

        try {
            Future<List<String>> future = executor.submit(
                    new FileSearchTask(trimmed, MAX_RESULTS));

            List<String> results = future.get(SEARCH_TIMEOUT_SECONDS, TimeUnit.SECONDS);

            // ---- 格式化结果 ----
            if (results.isEmpty()) {
                log.info("搜索文件未找到: keyword={}", trimmed);
                return "未在常用安装目录下找到包含「" + trimmed + "」的可执行文件。\n"
                        + "建议：\n"
                        + "1. 到软件的安装目录手动复制完整路径\n"
                        + "2. 或者在桌面/开始菜单找到软件图标，右键→属性→查看目标路径\n"
                        + "3. 如果软件未安装，请先安装";
            }

            var sb = new StringBuilder();
            sb.append("找到 ").append(results.size()).append(" 个匹配文件：\n\n");
            for (int i = 0; i < results.size(); i++) {
                sb.append(i + 1).append(". ").append(results.get(i)).append("\n");
            }
            sb.append("\n");
            sb.append("复制上面的完整路径，然后说：\n");
            sb.append("「注册打开xxx，路径是第N个」或「register，文件名=xxx，路径=xxx，命令=xxx」");

            log.info("搜索文件完成: keyword={}, 找到{}个", trimmed, results.size());
            return sb.toString();

        } catch (TimeoutException e) {
            log.warn("搜索文件超时: keyword={}", trimmed);
            return "搜索超时（" + SEARCH_TIMEOUT_SECONDS + "秒），请尝试更精确的关键词，"
                    + "例如输入完整的 exe 文件名：\"" + trimmed + ".exe\"";
        } catch (ExecutionException e) {
            log.error("搜索文件异常: keyword=" + trimmed, e.getCause());
            return "搜索过程中出现错误，请稍后重试";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "搜索被中断，请稍后重试";
        } finally {
            executor.shutdownNow();
        }
    }

    // ================================================================
    //  内部搜索任务
    // ================================================================

    /**
     * 可取消的搜索任务，在后台线程中执行。
     */
    private static class FileSearchTask implements Callable<List<String>> {

        private final String keyword;
        private final int maxResults;

        FileSearchTask(String keyword, int maxResults) {
            this.keyword = keyword.toLowerCase();
            this.maxResults = maxResults;
        }

        @Override
        public List<String> call() {
            var results = new ArrayList<String>();

            for (Path root : SEARCH_ROOTS) {
                if (!Files.exists(root)) {
                    continue; // 目录不存在就跳过（比如 D:\Program Files 可能没有）
                }

                // 对 D:\ 只用深度 1（只扫一级子目录），其他目录深度 3
                int depth = "D:\\".equals(root.toString()) ? 1 : DEFAULT_DEPTH;

                try {
                    Files.walkFileTree(root, EnumSet.noneOf(FileVisitOption.class), depth,
                            new SimpleFileVisitor<>() {
                                @Override
                                public FileVisitResult visitFile(
                                        Path file, BasicFileAttributes attributes) {
                                    String normalized = file.toString().toLowerCase();
                                    if (attributes.isRegularFile() && normalized.contains(keyword)
                                            && normalized.endsWith(".exe")) {
                                        results.add(file.normalize().toString());
                                    }
                                    return results.size() >= maxResults
                                            ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
                                }

                                @Override
                                public FileVisitResult visitFileFailed(Path file, IOException error) {
                                    log.debug("搜索跳过目录: {} (原因: {})", file, error.getMessage());
                                    return FileVisitResult.SKIP_SUBTREE;
                                }
                            });
                } catch (IOException e) {
                    log.debug("搜索跳过目录: {} (原因: {})", root, e.getMessage());
                }

                if (results.size() >= maxResults) {
                    break;
                }
            }

            return results;
        }
    }
}
