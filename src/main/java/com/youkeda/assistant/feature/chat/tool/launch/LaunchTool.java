package com.youkeda.assistant.feature.chat.tool.launch;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 桌面应用一键启动工具
 *
 * 用户可以通过微信输入指令，在电脑上启动已注册的桌面应用程序。
 * 启动项由用户自行注册，不再硬编码。
 *
 * 三个核心功能（对应三个 @Tool 方法）：
 *   1. register  — 注册新启动命令（用户提供文件名、路径、触发词）
 *   2. launch    — 按命令启动应用
 *   3. listCommands — 列出所有已注册的命令
 *
 * 配合 FileSearchTool 使用：不知道路径时先搜索，搜到后复制路径来注册。
 */
@Component
@ToolBean
public final class LaunchTool {

    private static final Logger log = LoggerFactory.getLogger(LaunchTool.class);

    private final LaunchCommandRepository repository;

    public LaunchTool(LaunchCommandRepository repository) {
        this.repository = repository;
        long count = repository.count();
        log.info("LaunchTool 已加载，数据库中共 {} 条启动命令", count);
    }

    // ================================================================
    //  1. register — 注册新命令
    // ================================================================

    @Tool("注册一个桌面应用的一键启动命令。"
        + "注册之后，只需要在微信里说出「命令名」，AI 就会自动在电脑上启动该软件。"
        + "\n\n使用场景："
        + "\n- 用户说「注册打开IDEA」或类似语义时调用"
        + "\n- 如果用户不知道 exe 路径，先调用 searchFile 搜索，再拿结果来注册"
        + "\n\n注意：同一个文件路径可以注册多个不同的命令名（别名）")
    public String register(
            @P("易读的文件名（用于列表展示），例如："
               + "IntelliJ IDEA、Google Chrome、企业微信。"
               + "可以不输完整文件名。"
               + "示例值：\"IntelliJ IDEA\"")
            String fileName,

            @P("可执行文件的完整路径，例如："
               + "C:\\Program Files\\JetBrains\\IntelliJ IDEA 2026.1.4\\bin\\idea64.exe"
               + "\n如果不知道路径，先调用 searchFile 搜索。"
               + "示例值：\"C:\\Program Files\\JetBrains\\IntelliJ IDEA 2026.1.4\\bin\\idea64.exe\"")
            String filePath,

            @P("触发命令名，说这个词就会启动该软件。"
               + "建议用简短、好记的词，例如：idea、微信、写代码、浏览器。"
               + "同一个文件路径可以注册多个不同的命令名。"
               + "示例值：\"idea\"")
            String command) {

        // ---- 校验：参数不能为空 ----
        String error = validateParams(fileName, filePath, command);
        if (error != null) {
            return error;
        }

        // ---- 校验：文件路径是否存在 ----
        if (!Files.exists(Paths.get(filePath))) {
            log.warn("注册失败，路径不存在: command={}, filePath={}", command, filePath);
            return "❌ 文件路径不存在，请检查：\n" + filePath
                    + "\n\n建议用 searchFile 搜索正确的路径，或者手动确认文件位置";
        }

        // ---- 校验：命令名是否已存在 ----
        if (repository.existsById(command)) {
            log.warn("注册失败，命令已存在: command={}", command);
            return "❌ 命令名「" + command + "」已被注册。\n"
                    + "你可以：\n"
                    + "1. 换一个命令名（例如 idea2、my-idea）\n"
                    + "2. 或者用 listCommands 查看已注册的命令\n"
                    + "3. 如果需要更改路径，先删除再重新注册";
        }

        // ---- 保存到数据库 ----
        var entity = new LaunchCommand();
        entity.setCommand(command);
        entity.setFileName(fileName);
        entity.setFilePath(filePath);
        entity.setCreatedAt(LocalDateTime.now());

        try {
            repository.save(entity);
            log.info("注册成功: command={}, filePath={}", command, filePath);
            return "✅ 注册成功！\n"
                    + "文件名：" + fileName + "\n"
                    + "命令名：" + command + "\n"
                    + "路径：" + filePath + "\n\n"
                    + "现在在微信里说「" + command + "」就能一键打开了 🚀";

        } catch (Exception e) {
            log.error("注册保存失败: command=" + command, e);
            return "❌ 注册失败，数据库异常，请稍后重试";
        }
    }

    // ================================================================
    //  2. launch — 按命令启动
    // ================================================================

    @Tool("按已注册的命令启动桌面应用程序。"
        + "仅用于已经注册的本机桌面软件命令。打开网站或网页时不得调用。"
        + "用户明确要求启动本机软件，或直接说已注册命令名时调用此工具。"
        + "\n\n如果用户不知道有哪些可用命令，不传参数即可查看全部可启动的列表。")
    public String launch(
            @P(value = "要启动的命令名，例如：idea、企业微信、语雀、qoderwork。"
               + "不传或为空时返回所有已注册命令的列表。"
               + "示例值：\"idea\"",
               required = false)
            String command) {

        // ---- 兜底 1：没传命令名 → 返回列表 ----
        if (command == null || command.isBlank()) {
            return listCommandsInternal();
        }

        // ---- 兜底 2：数据库没有任何命令 ----
        if (repository.count() == 0) {
            log.warn("启动失败，命令表为空");
            return "还没有注册任何启动命令。\n"
                    + "请先注册：说「注册打开xxx，路径是...，命令名是...」\n"
                    + "如果不知道路径，可以先说「搜索xxx」找到路径";
        }

        // ---- 查找命令（精确 → 模糊匹配） ----
        Optional<LaunchCommand> opt = repository.findById(command);
        if (opt.isEmpty()) {
            // 模糊匹配
            LaunchCommand fuzzy = fuzzyMatch(command);
            if (fuzzy == null) {
                log.warn("启动失败，未找到命令: command={}", command);
                return "未找到命令「" + command + "」。\n"
                        + "已注册的命令有：\n" + listCommandsInternal()
                        + "\n试试这些命令名，或者说「搜索xxx」找到 exe 路径后注册";
            }
            opt = Optional.of(fuzzy);
            log.info("模糊匹配: \"{}\" → \"{}\"", command, fuzzy.getCommand());
        }

        LaunchCommand entry = opt.get();

        // ---- 兜底 3：文件已被删除或移动 ----
        if (!Files.exists(Paths.get(entry.getFilePath()))) {
            log.warn("启动失败，文件已不存在: command={}, filePath={}",
                    entry.getCommand(), entry.getFilePath());
            return "❌ 「" + entry.getCommand() + "」对应的文件已不存在：\n"
                    + entry.getFilePath() + "\n\n"
                    + "请重新注册（先用 searchFile 搜索新的路径）";
        }

        // ---- 执行启动 ----
        try {
            ProcessBuilder pb = new ProcessBuilder(entry.getFilePath());
            pb.inheritIO();
            pb.start();

            log.info("启动成功: command={}, filePath={}", entry.getCommand(), entry.getFilePath());
            return "✅ 已启动「" + entry.getFileName() + "」";

        } catch (IOException e) {
            log.error("启动失败: command=" + entry.getCommand(), e);
            return "❌ 启动失败：" + e.getMessage()
                    + "\n\n路径：" + entry.getFilePath()
                    + "\n请检查路径是否正确，或重新注册";
        }
    }

    // ================================================================
    //  3. listCommands — 列出所有命令
    // ================================================================

    @Tool("列出所有已注册的一键启动命令，包含文件名和对应的触发命令名。"
        + "当用户想查看「有哪些可以一键打开的软件」时调用此工具。")
    public String listCommands() {
        String list = listCommandsInternal();

        if (list.startsWith("还没有")) {
            log.info("查询命令列表，数据库为空");
        } else {
            log.info("查询命令列表成功");
        }

        return list;
    }

    // ================================================================
    //  内部方法
    // ================================================================

    /**
     * 列出所有命令的内部实现，供 launch() 和 listCommands() 共用。
     */
    private String listCommandsInternal() {
        List<LaunchCommand> all = new ArrayList<>(repository.findAll());
        if (all.isEmpty()) {
            return "还没有注册任何启动命令。\n"
                    + "请先注册：说「注册打开xxx，路径是...，命令名是...」";
        }

        // 按注册时间排序
        all.sort(Comparator.comparing(LaunchCommand::getCreatedAt));

        var sb = new StringBuilder();
        sb.append("已注册的启动命令（共 ").append(all.size()).append(" 个）：\n\n");
        for (int i = 0; i < all.size(); i++) {
            LaunchCommand cmd = all.get(i);
            sb.append(i + 1).append(". ");
            sb.append("【").append(cmd.getCommand()).append("】");
            if (cmd.getFileName() != null && !cmd.getFileName().isBlank()) {
                sb.append(" — ").append(cmd.getFileName());
            }
            sb.append("\n");
        }
        sb.append("\n说命令名就能打开，例如「").append(all.get(0).getCommand()).append("」");

        return sb.toString();
    }

    /**
     * 模糊匹配：忽略大小写 + 包含关系。
     * 例如输入 "IDEA" → 匹配 "idea"，输入 "微信" → 匹配 "企业微信"。
     */
    private LaunchCommand fuzzyMatch(String input) {
        String lower = input.toLowerCase().trim();
        List<LaunchCommand> all = repository.findAll();

        // 第一轮：忽略大小写精确匹配
        for (LaunchCommand cmd : all) {
            if (cmd.getCommand().equalsIgnoreCase(lower)) {
                return cmd;
            }
        }

        // 第二轮：包含匹配
        for (LaunchCommand cmd : all) {
            String cmdLower = cmd.getCommand().toLowerCase();
            if (cmdLower.contains(lower) || lower.contains(cmdLower)) {
                return cmd;
            }
        }

        return null;
    }

    /**
     * 校验 register 的三个参数。
     *
     * @return 如果参数有误返回错误消息，全部合法返回 null
     */
    private String validateParams(String fileName, String filePath, String command) {
        if (fileName == null || fileName.isBlank()) {
            log.warn("register 参数校验失败: fileName 为空");
            return "❌ 文件名为空。请提供易读的文件名，例如「IntelliJ IDEA」";
        }
        if (filePath == null || filePath.isBlank()) {
            log.warn("register 参数校验失败: filePath 为空");
            return "❌ 文件路径为空。请提供可执行文件的完整路径，\n"
                    + "例如「C:\\Program Files\\...\\idea64.exe」";
        }
        if (command == null || command.isBlank()) {
            log.warn("register 参数校验失败: command 为空");
            return "❌ 命令名为空。请提供一个简短的触发词，例如「idea」";
        }

        if (fileName.length() > 200) {
            return "❌ 文件名过长，请控制在 200 字符以内";
        }
        if (filePath.length() > 500) {
            return "❌ 路径过长，请控制在 500 字符以内";
        }
        if (command.length() > 100) {
            return "❌ 命令名过长，请控制在 100 字符以内";
        }

        return null;
    }
}
