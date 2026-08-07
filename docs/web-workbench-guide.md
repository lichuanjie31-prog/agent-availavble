# Web AI 助手工作台指南

## 新增接口

### 会话管理
| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/web/conversations?page=0&size=20&keyword=` | 分页列出当前用户会话 |
| POST | `/api/web/conversations` | 创建新会话 |
| PATCH | `/api/web/conversations/{id}` | 重命名会话 |
| DELETE | `/api/web/conversations/{id}` | 软删除会话 |

### 消息
| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/web/conversations/{id}/messages?cursor=&limit=50` | 游标分页获取消息 |
| POST | `/api/web/chat` (JSON) | 同步发送消息 |
| POST | `/api/web/chat` (SSE) | 流式发送消息，返回 `text/event-stream` |

### 附件
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/web/conversations/{id}/attachments` | 上传文件（multipart） |
| GET | `/api/web/conversations/{id}/attachments` | 列出当前会话附件 |
| DELETE | `/api/web/conversations/{id}/attachments/{attachmentId}` | 删除附件 |

### 额度与快捷任务
| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/web/usage` | 返回当前用户额度信息 |
| GET | `/api/web/quick-tasks` | 返回全部快捷任务 |
| GET | `/api/web/quick-tasks/featured` | 返回首屏高频任务 |

## SSE 事件类型

| 事件 | 数据 | 说明 |
|------|------|------|
| `message.started` | `{messageId}` | 消息开始 |
| `agent.status` | `{status, label}` | Agent 状态变更 |
| `message.delta` | `{content}` | 文本增量 |
| `tool.completed` | `{toolName, summary}` | 工具调用完成 |
| `message.completed` | `{messageId, conversationId, duplicate}` | 消息完成 |
| `message.failed` | `{code, message}` | 消息失败 |

## 新增配置项

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `web.anonymous.max-messages` | `20` | 匿名用户消息额度 |
| `web.attachment.storage-directory` | `.data/web-attachments` | 附件存储目录 |
| `web.attachment.max-size` | `20MB` | 单文件大小上限 |
| `web.attachment.allowed-types` | PDF, Word, TXT, Markdown | 允许的文件类型 |
| `web.sse.timeout-seconds` | `120` | SSE 连接超时（秒） |

## 部署影响

1. **数据库**: JPA `ddl-auto=update` 自动创建 `web_conversation`、`web_attachment` 表
2. **文件存储**: 附件存储在 `web.attachment.storage-directory`，需确保目录可写
3. **内存**: 匿名额度使用 `ConcurrentHashMap` 存储，重启后重置
4. **兼容性**: 旧的 `/api/web/chat` 和 `/api/web/chat/history` 接口保持可用

## 回滚方式

1. 恢复旧版 `web-chat.html` 聊天页面
2. 保留新增数据库字段，不做破坏性删除
3. SSE 异常时降级为一次性 JSON 响应
4. 文件异常时关闭上传入口，保留文本聊天
5. 匿名迁移异常时停止迁移并保留匿名数据

## 测试覆盖

- 63 个 web 相关单元/集成测试全部通过
- 覆盖: 资源归属、会话 CRUD、消息历史、SSE 流式、附件上传、安全隔离、额度扣减、迁移幂等
