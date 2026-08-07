package com.youkeda.assistant.feature.chat.tool.launch;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * 启动命令的数据库操作层。
 *
 * command 是主键，Spring Data JPA 自动提供：
 * - findById(command)
 * - findAll()
 * - save(entity)
 * - deleteById(command)
 * - existsById(command)
 */
@Repository
public interface LaunchCommandRepository extends JpaRepository<LaunchCommand, String> {
}
