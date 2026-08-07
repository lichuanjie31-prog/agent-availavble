# Web 前端 DeepSeek 式极简重设计 · 完成总结

## 改动文件

| 文件                                        | 改动                                |
| ----------------------------------------- | --------------------------------- |
| `src/main/resources/static/web-chat.css`  | 全量重写为极简设计系统                       |
| `src/main/resources/static/web-chat.html` | 品牌 logo、欢迎页标记、纸夹图标、placeholder 微调 |
| `src/main/resources/static/login.html`    | 内联样式重写，移除右下角 robot 装饰             |
| `src/main/resources/static/register.html` | 内联样式重写                            |

## 设计要点

- **色彩**：纯白画布 + `#f9fafb` 浅灰侧栏，单一主蓝 `#4d6bfe` 作为唯一焦点色，选中态用浅蓝 `#eef2ff`。
- **线条**：全部 1px 细边框（`#eeeeef` / `#e5e7eb`），移除重阴影，仅保留输入卡片的轻柔投影。
- **侧栏**：「开启新对话」白底药丸按钮；会话条目改为无边框文字行，悬停浅灰、选中浅蓝；分组标题 12px 浅灰。
- **欢迎页**：居中蓝色 spark 标记 + 大标题 + 引导问题列表，大量留白。
- **输入区**：26px 大圆角居中卡片，左侧纸夹附件按钮，右侧圆形蓝色发送按钮，聚焦时蓝色描边 + 淡蓝光晕。
- **登录/注册**：白底居中 400px 窄卡片，统一 10px 圆角、44px 输入框，与同套 token 对齐。

## 兼容性保证

- `web-chat.js` 依赖的所有 id、class（`conversation-item`、`message`、`rich-text`、`typing`、`trace-list`、`code-header`、`login-modal-*` 等）全部保留，功能零改动。
- `connectionBadge` 的 `<i></i> 文本` 结构未动（JS 直接写 lastChild）。
- 响应式断点（1040px / 760px）与 `prefers-reduced-motion` 均保留。

## 预览

静态服务器已启动：`http://127.0.0.1:8899/web-chat.html`（登录/注册页分别为 `/login.html`、`/register.html`）。  
正式环境需重启 Spring Boot 应用后 Ctrl+F5 强制刷新。

## 后续可选项

- `knowledge-manager.html`、`wechat-account-manager.html` 两个管理页仍为旧风格，如需要可套用同一套 token 继续统一。
