# Web 端图片上传与多模态处理 — 开发总结

> 开发：Senior Developer | 日期：2026-08-04 | 分支：feature/web-assistant-workbench

## 一、需求回顾（用户确认的决策）

| 决策点 | 结论 |
|---|---|
| 图片处理方式 | **有文字 → 两阶段**（先 qwen-vision 解析图片描述，再合并文字走 Agent）；**无文字 → 一阶段**（qwen-vision 直接看图回答） |
| 存储策略 | 复用 `WebAttachment`（本地目录），永久保存 |
| 上传时机 | 粘贴即上传 |
| 限制 | 最多 4 张 / 10MB / jpg + png + webp |

## 二、实现方案总览

```
前端粘贴(Ctrl+V) → 上传 WebAttachment → 预览条(可删) → 发送(attachmentIds)
    → 后端路由：有文字?两阶段:一阶段
        ├─ 两阶段: qwen-vl understand() 解析 → "图片解析结果：\n{desc}\n\n用户请求：\n{text}" → AgentGateway
        └─ 一阶段: qwen-vl answer() 直接看图回答 → SSE 流式返回
```

关键洞察：`AgentRequest` 早已支持 `ImageContent`/`CompositeContent`，`LangGraphAgentWorkflow.userMessage()` 已支持多模态——**Web 通道此前只是没接通图片附件**，本次补上了最后一环。

## 三、改动清单

### 后端（3 个文件 + 测试）

1. **`ImageUnderstandingService`**（接口）+ **`QwenVlPlusImageUnderstandingService`**（实现）
   - 新增 `answer(dataUri, userText)`：一阶段直答，prompt 面向"直接回答问题/描述图片"，temperature 0.2

2. **`WebAttachmentService`**
   - `ALLOWED_EXTENSIONS` / `ALLOWED_TYPES` 增加 png/jpg/jpeg/webp + image/* MIME
   - `parse()` 分支：图片走 `imageUnderstanding.understand()`（存 extractedText=图片描述），文档仍走 `DocumentParserPort`
   - 新增 `imageDataUris()`：返回图片 data URI 列表（一阶段用）
   - 新增 `nonImageAttachmentIds()`：过滤文档附件 id（图片不重复注入文本上下文）
   - 新增静态 `isImage(contentType)`

3. **`WebAgentStreamService`**（核心路由）
   - 新增 `handleImages()`：两阶段/一阶段路由
   - `validate()` 放宽：允许"空消息 + 有附件"（纯图片场景）
   - `reserveContent()`：纯图片消息历史存 `[图片]`
   - `toAgentRequest()` 重构：文档走 CompositeContent，图片已合并进 userText 不重复注入

### 前端（3 个文件）

4. **`web-chat.html`**：`#fileInput` accept 增加图片类型；composer 内新增 `#imagePreviewBar` 预览条容器
5. **`web-chat.css`**：`.image-preview`（64px 缩略图）/ `.image-remove`（删除角标）/ `.image-status`（解析中）/ `.composer-with-images`（换行）
6. **`web-chat.js`**：
   - `handlePasteImage`：paste 事件提取剪贴板图片
   - `ensureConversation` / `uploadFile`：无会话先创建、复用上传
   - `addPendingImage` / `renderImagePreview` / `removePendingImage`：预览条管理（objectURL 本地预览）
   - `waitForImagesReady`：发送前轮询图片解析完成（≤30s）
   - `markImagesSent`：已发送图片移出上下文，避免后续消息重复携带
   - `updateSendButton`：纯图片也可发送；`MAX_PENDING_IMAGES = 4`

## 四、验证结果

- `node --check`：web-chat.js / web-chat-state.js 语法通过
- `mvnw compile`：BUILD SUCCESS
- 受影响测试全绿：`WebAttachmentServiceTest`（6）/ `WebAgentStreamServiceTest`（6，含 2 个新增多模态用例）/ `WebAttachmentControllerTest`（1）
- 全量 326 tests：仅剩 3 个**预存失败**（ChannelIsolation 过时规则 / WeChatRequestMapper 回归 / SkillLifecycle 边界疏漏，详见 `docs/team-engineering-upgrade-plan.md`），**本次改动零新增失败**

## 五、遗留事项与建议

1. **历史消息图片回放**：本次用户消息以 `[图片]` 占位展示；如需在历史消息中回看图片缩略图，需扩展 `ChatMessage` 持久化结构（P1 增强项）。
2. **孤儿附件清理**：粘贴上传但未发送的图片会留在存储目录，建议增加定时清理任务（如 24h 未关联消息的附件）。
3. **图片下载接口**：当前附件无下载端点，如需历史回放/分享需补充（受 ownership 保护）。
4. **prefers-reduced-motion**：预览条动画应遵循现有 `@media (prefers-reduced-motion: reduce)` 约束。

## 六、如何测试

1. 启动应用（`mvnw spring-boot:run`），登录账号
2. 打开 `/web-chat`，Ctrl+V 粘贴任意 png/jpg 截图 → 输入框上方出现缩略图
3. 点击缩略图 × 可删除；再粘贴一张，输入文字，点发送
4. 观察：有文字时先显示"正在理解问题"，回复结合图片内容；纯图片时直接给出图片描述
5. 侧边栏"当前文件"面板可见已上传附件，已发送图片不再重复注入后续上下文
