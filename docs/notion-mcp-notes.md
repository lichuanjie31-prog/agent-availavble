# 微信对话保存到 Notion

## 工作方式

每个微信用户通过自己的 OAuth 授权连接 Notion。程序不会要求用户复制 Notion Token，也不会共用其他用户的授权。

- 首次保存：总结当前时间向前 24 小时的已完成对话。
- 后续保存：总结上次成功保存之后的全部对话。
- 当前“保存笔记”命令所在轮次不会进入总结。
- 只保存结构化总结，不保存逐字聊天记录。
- MCP 写入成功后才推进保存游标；失败后重试不会漏掉对话。

默认自动创建数据库“微信对话笔记”，字段为：标题、分类、标签、对话开始时间、对话结束时间、保存时间。总结正文写入数据库页面内容。

## 本地配置

至少配置以下环境变量：

```powershell
$env:NOTE_TOKEN_SECRET="请替换为至少16字符的本机随机密钥"
$env:NOTION_REDIRECT_URI="https://你的公网域名/api/note-connections/notion/callback"
```

如果电脑访问 Notion 依赖本地 HTTP 代理，还需要配置代理监听地址，例如：

```powershell
$env:NOTION_PROXY_HOST="127.0.0.1"
$env:NOTION_PROXY_PORT="10090"
```

`NOTE_TOKEN_SECRET` 用于 AES-GCM 加密数据库中的 OAuth 令牌，生产使用后不要随意更换，否则旧令牌无法解密。

如果授权链接只在运行程序的同一台电脑打开，可以临时使用默认的 `http://127.0.0.1:8080` 回调。若从手机微信打开，必须把本机 8080 端口通过 HTTPS 隧道公开，并将隧道域名写入 `NOTION_REDIRECT_URI`，然后重启应用。OAuth 注册的回调地址必须与运行时地址完全一致。

## 微信命令

1. 发送“连接 Notion”，打开机器人返回的授权链接并完成授权。
2. 发送“查看 Notion 连接”检查状态。
3. 发送“保存笔记”或“保存到 Notion”立即总结并写入。
4. 如需指定已有数据库，在保存命令中附上完整 Notion 数据库 URL。
5. 发送“断开 Notion”清除当前用户的访问令牌。

Notion 官方 MCP 地址已经内置为 `https://mcp.notion.com/mcp`。该地址直接在浏览器中打开会显示 `invalid_token`，这是正常现象；MCP 客户端必须先完成 OAuth，再携带访问令牌调用。
