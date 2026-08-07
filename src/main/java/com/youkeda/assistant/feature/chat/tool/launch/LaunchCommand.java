package com.youkeda.assistant.feature.chat.tool.launch;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 一键启动命令表
 *
 * command = 触发词（主键），用户说这个词就会启动对应的应用。
 * 多个 command 可以指向同一个 filePath（别名），例如：
 *   "idea"  → C:\...\idea64.exe
 *   "写代码" → C:\...\idea64.exe  （同一个路径，不同的命令名）
 */
@Entity
@Table(name = "launch_command")
@Data
public class LaunchCommand {

    /** 触发命令（主键），例如 "idea"、"企业微信" */
    @Id
    @Column(length = 100, nullable = false)
    private String command;

    /** 易读的文件名，列表展示用，例如 "IntelliJ IDEA" */
    @Column(length = 200)
    private String fileName;

    /** 可执行文件的完整路径 */
    @Column(length = 500, nullable = false)
    private String filePath;

    /** 注册时间 */
    private LocalDateTime createdAt;
}
