# 团队技术提升诊断报告与行动计划

> 评审人：Senior Developer（高级开发工程师）  
> 评审日期：2026-08-04  
> 评审范围：D:\wechatBot2 全量代码库（492 个 Java 文件 / 107 个测试文件）  
> 依据规范：AGENTS.md（阿里巴巴开发手册 / Azure Architecture Center / OpenAI Agent 指南 / Google Engineering Practices）

---

## 一、项目健康度总览

| 维度    | 现状                                                        | 评价                             |
| ----- | --------------------------------------------------------- | ------------------------------ |
| 代码规模  | 492 个 Java 文件，约 1.6 万行                                    | 中型项目，规模可控                      |
| 测试规模  | 107 个测试文件，336 个用例                                         | 覆盖率约 21.7%（文件数口径），**有测试意识，很好** |
| 测试状态  | **336 用例：330 通过 / 6 失败**                                  | ⚠️ **CI 门禁未生效**，失败被带进分支        |
| 架构分层  | bootstrap / channel / feature / infrastructure / platform | ✅ 分层清晰，符合规范基线                  |
| 架构守护  | 4 个 ArchUnit 测试类，含依赖隔离规则                                  | ✅ 有自动化架构约束，团队水平高于平均            |
| 技术债标记 | 0 个 TODO/FIXME                                            | ✅ 好习惯（注意：也可能是清理不彻底，见 4.3）      |
| 提交规范  | feat/fix/docs/chore/test 前缀清晰                             | ✅ 符合约定式提交                      |
| 分支管理  | 多 feature 分支 + master 主干                                  | ⚠️ 分支数量偏多（9+），需注意收敛            |

**总体判断**：这是一个**基础很好的团队**——分层、ArchUnit、测试、提交规范都已建立。当前主要矛盾不是"从零建设"，而是 **"规范已立、执行漂移"**：6 个失败测试被带进分支、超长文件突破 300 行限制、已知安全漏洞被注释"遗留"。这正是技术提升的关键窗口期。

---

## 二、关键问题诊断（6 个失败测试逐个根因分析）

### 2.1 ChannelIsolationRulesTest.AGENT_CORE_MUST_NOT_DEPEND_ON_WECHAT —— 过时架构规则

- **失败信息**：`Rule ... failed to check any classes`（0 匹配）
- **根因**：规则指向 `infrastructure.qwen.chat..` 包，但该包**已不存在**（qwen 下现只有 embedding/langgraph/learning/service）。规则没有被删除或更新，触发了 ArchUnit 的 `failOnEmptyShould` 保护。
- **定性**：架构演进后**规则未同步**。这是最常见的技术债——"规则守护了一个已经消失的边界"。
- **修复建议**：确认 `infrastructure.qwen.chat` 的职责已迁移到何处（platform.agent 还是 feature），将规则指向新边界；若无对应职责，直接删除该规则，并为新边界补充规则。

### 2.2 WeChatRequestMapperTest.mapsRawChannelIdentifiersToStableInternalValues —— 数据稳定化约束被破坏

- **失败信息**：`expected: <false> but was: <true>`（第 47 行 `assertFalse(request.attributes().containsValue("wechat-user"))`）
- **根因**：测试断言"原始微信标识（`wechat-user`）不得泄露进内部 attributes"，但实现中 attributes 包含了原始值。这是一个**安全/一致性设计约束的回归**——可能是某次改动直接透传了原始值。
- **定性**：**稳定化协议（raw identifier → stable internal value）被静默破坏**，且没有测试拦截。这类问题比普通 bug 更危险，因为它影响多账号路由的正确性。
- **修复建议**：检查 `WeChatRequestMapper.map()` 实现，恢复原始 ID 的清洗逻辑（不允许 raw 值进入 attributes），而不是修改测试。**此类失败永远以修实现为准，测试是对的。**

### 2.3 AuthSecurityTest 3 个失败 —— 行为变更后测试未同步

- **失败信息**：`expected:<REDIRECTION> but was:<CLIENT_ERROR>`（期望 3xx，实际 401）
- **根因**：`SecurityConfig` 第 34-37 行**有意**为 `/api/**` 配置了 `HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)`——这是**正确的 API 语义**（API 不应重定向到 HTML 登录页）。但 `AuthSecurityTest` 仍断言旧行为（重定向到自定义登录页）。
- **定性**：安全策略演进后**测试预期未同步**。这里要强调：**代码是对的，错的是测试**——但团队需要建立机制防止这类"红着合并"。
- **修复建议**：更新测试断言为 401（`isUnauthorized()`），并补充对 `/api/auth/**` 匿名可访问路径的回归断言。同步在 SecurityConfig 上方注释说明设计意图（401 for API / redirect for page）。

### 2.4 SkillLifecycleTest.skillToolsIntersectAgentAllowlistAndEmptySetDoesNotOpenTools —— 边界条件回归

- **失败信息**：`expected: <true> but was: <false>`（第 118 行 `assertTrue(empty.isEmpty())`）
- **根因**：技能上下文为空集（`Set.of()`）时，`DefaultToolSelector` 未返回空工具列表，破坏了"空集合不得打开任何工具"的安全边界。
- **定性**：**空集/边界条件处理回归**。这类问题通常源于"新加了一个过滤条件，忘了空集合短路"。
- **修复建议**：审查 `DefaultToolSelector.select()` 对空 skill 集合的处理，增加空集短路逻辑。修复后跑全量测试确认。

---

## 三、深层问题（测试之外的代码质量隐患）

### 3.1 已知安全漏洞被"注释遗留"（P1，建议尽快修）

`WebChatController.history()` 第 70-71 行注释明确承认：

```java
// 注意：匿名用户通过 userId 参数自证身份，无法阻止跨用户访问。
// 真正的隔离依赖 Task 2 引入的会话级 token 或后续的用户认证。
```

- **定性**：这是一个**未授权访问漏洞**（IDOR 类），任何人传别人的 `userId` 就能读别人的聊天历史。注释承认了它，但没有对应的 Task 跟踪、没有 `@Disabled` 测试标记、没有风险登记。
- **修复建议**：将"会话级 token"提到 P1 排期；在修复前，为 `/history` 增加可验证的防护（如 HMAC 签名参数），并新增 `WebSecurityIsolationTest` 类补充"跨用户访问必须 403"的回归测试（现有 `WebSecurityIsolationTest` 已存在，可扩展）。

### 3.2 超长文件突破 AGENTS.md 300 行约束（P1）

AGENTS.md 规定"生产 Java 文件最多 300 行"，当前有 **14 个文件 ≥300 行**：

| 文件                                                                     | 行数  | 主要职责              | 拆分建议                                    |
| ---------------------------------------------------------------------- | --- | ----------------- | --------------------------------------- |
| `channel/wechat/client/WeChatClientManager.java`                       | 658 | 账号生命周期管理中枢        | 按"生命周期编排 / 会话恢复 / 状态同步 / 检查点防抖"拆 3-4 个类 |
| `feature/learning/application/StudyCoachService.java`                  | 654 | 学习督学业务编排          | 按"意图理解 / 计划管理 / 打卡 / 周报"拆               |
| `feature/travel/guide/graph/TravelGuideGraphNodes.java`                | 410 | Travel Graph 节点集合 | 每个节点一个类（工厂模式）                           |
| `infrastructure/persistence/memory/AgentMemoryManager.java`            | 394 | 记忆管理              | 按"存储/检索/清理"拆                            |
| `feature/chat/tool/steam/SteamClient.java`                             | 383 | Steam API 客户端     | 按 API 域拆                                |
| `infrastructure/qwen/langgraph/LangGraphAgentWorkflow.java`            | 378 | LangGraph 工作流     | 节点注册与执行分离                               |
| `feature/learning/application/runtime/CourseLearningDataStore.java`    | 376 | 学习数据存取            | 按实体拆                                    |
| `feature/housing/HousingDecisionState.java`                            | 373 | 决策状态机             | 状态定义与状态迁移分离                             |
| `feature/chat/tool/weather/OpenMeteoClient.java`                       | 373 | 天气 API 客户端        | 按 API 域拆                                |
| `infrastructure/persistence/rag/service/KnowledgeDocumentService.java` | 345 | 知识文档服务            | 按"写入/检索/解析"拆                            |
| `feature/chat/tool/steam/SteamHeatmapGenerator.java`                   | 324 | 热力图生成             | 渲染逻辑独立                                  |
| `feature/chat/tool/datetime/NaturalDateParser.java`                    | 324 | 自然语言日期解析          | 按语法规则拆                                  |
| `platform/agent/runtime/task/AgentTaskService.java`                    | 313 | 任务服务              | 任务调度与执行分离                               |
| `feature/chat/tool/launch/LaunchTool.java`                             | 300 | 启动工具              | 恰好达标，关注后续增长                             |

**核心观点**：行数限制不是目的，**职责内聚**才是。300 行约束的本质是倒逼单一职责。拆分时保持行为兼容，并补充测试（AGENTS.md 已规定）。

### 3.3 其他值得关注的点

- **`StudyCoachService` 使用 `@Autowired` 字段/构造混合**：第 42 行用了 `@Autowired` 构造器 + 包级私有构造器（测试用 Clock 注入），可接受，但建议统一为 Lombok `@RequiredArgsConstructor` 风格，减少样板。
- **`ChannelIsolationRulesTest` 存在 0 匹配风险**：说明团队对 ArchUnit 的 `failOnEmptyShould` 语义不熟悉——这正是 2.1 失败的同类问题，建议在团队内做一次 30 分钟 ArchUnit 分享。
- **测试数量分布**：channel/web 测试密度最高（工作台新功能），wechat 客户端层测试密度偏低——`WeChatClientManager`（658 行核心中枢）竟无直接测试，这是**风险最高的盲区**。

---

## 四、提升计划（分层推进）

### P0 止血（本周内完成）—— 恢复 master 绿

1. 修复 6 个失败测试（按 2.1-2.4 方案；2.2 修实现、2.3 修测试预期、2.1 更新/删除规则、2.4 修实现）。
2. **建立 CI 门禁**：`mvn test` 不通过禁止合并。最小实现：GitHub Actions / 本地 pre-merge 脚本 + AGENTS.md 明确"红着不得合并"。
3. 失败测试归因复盘：每个失败写一行"根因类别"（规则过时 / 测试未同步 / 实现回归），统计高频类别。

### P1 固化（2-4 周）—— 把规范变成自动化

1. **ArchUnit 规则治理**：
   - 全局配置 `failOnEmptyShould = true`（已默认），所有规则保证有匹配类；
   - 新增规则：**300 行限制自动检查**（对每个顶层类型源码行数断言，把 AGENTS.md 文档约束变成机器约束）；
   - 新增规则：`feature` 不得直接依赖 `infrastructure` 之外的第三方 SDK（已有 DashScope 先例，扩展至 OkHttp 等）。
2. **安全漏洞修复**：`/history` 会话级 token（P1 排期），并补 IDOR 回归测试。
3. **超长文件拆分**：优先拆 `WeChatClientManager`（658 行）与 `StudyCoachService`（654 行）——两者都是"核心中枢"，风险最高。拆分示范见下文。
4. **补测试盲区**：为 `WeChatClientManager` 写生命周期测试（登录/恢复/断线重连/防重复登录）。

### P2 提升（持续）—— 工程文化

1. **代码评审清单**（见第六节）落地为 PR 模板，强制勾选。
2. **评审文化**：每周 1 次"架构走查"（30 分钟，轮流主讲，用 ArchUnit 跑全量约束 + 评审 1 个关键类）。
3. **测试金字塔**：目标——领域层（feature/domain）单测覆盖 ≥80%，通道层（channel）用接口契约测试，基础设施层（infrastructure）用集成测试。
4. **可观测性**：统一日志切面（已见 `log.info` 手动埋点，可升级为结构化日志）。
5. **知识固化**：把本次诊断的 4 类失败根因写成团队 wiki《测试为什么会红——根因手册》，让每次红测试都有据可查。

---

## 五、示范：WeChatClientManager 拆分方案（658 行 → 4 类）

这是 P1 中最有价值的拆分示范，供团队参考（保持行为兼容，拆分后跑全量测试）：

| 新类                          | 职责                             | 行数预估 |
| --------------------------- | ------------------------------ | ---- |
| `WeChatClientManager`（保留门面） | 编排：创建/恢复/关闭，防重复登录              | ~150 |
| `WeChatSessionLifecycle`    | 单个会话的登录、二维码过期、连接生命周期           | ~180 |
| `WeChatSessionRecovery`     | 重启后从 MySQL 恢复、ResumeContext 解密 | ~120 |
| `WeChatSessionCheckpoint`   | 防抖检查点保存（ScheduledFuture 调度）    | ~100 |

拆分要点：

1. 对外 API 不变（`WeChatAccountAdminService` 等调用方零改动）；
2. 内部状态（`sessions` Map）只由 Manager 持有，子组件通过方法回调协作；
3. 每个新类配独立测试。

---

## 六、代码评审清单（PR 模板，强制勾选）

**功能与设计**

- [ ] 是否满足需求规格，有无实现规格之外的功能？
- [ ] 是否遵守分层约束（feature 不依赖 channel、不直接依赖第三方 SDK）？
- [ ] 文件行数 ≤300？超过是否已拆分并说明原因？
- [ ] 类是否单一职责？依赖注入是否构造器注入？

**正确性与健壮性**

- [ ] 边界条件是否处理（空输入、null、超长、并发）？
- [ ] 异常是否按类型处理（业务异常 vs 系统异常），有无吞异常？
- [ ] 线程安全：共享可变状态是否在并发路径被安全访问？

**安全**

- [ ] 接口是否有越权访问风险（IDOR）？身份是否经过服务端验证？
- [ ] 用户输入是否校验（参数校验注解 / 手动校验）？

**测试**

- [ ] 是否带测试？行为变更时旧测试是否同步更新？
- [ ] 测试是否验证行为而非实现细节？
- [ ] `mvn test` 全量通过？

**可维护性**

- [ ] 命名是否自解释？魔法数字是否提取常量？
- [ ] 日志是否包含足够上下文（业务标识符）？
- [ ] 是否引入重复代码（可抽取复用）？

---

## 七、总结

这个团队的技术底座值得肯定：分层架构、ArchUnit 守护、测试意识和提交规范都已经建立。**当前最紧迫的不是引入更多"先进实践"，而是让已有规范重新被强制执行**——6 个失败测试是最佳切入点。

本次诊断的 4 类失败根因（规则过时 / 测试未同步 / 实现回归 / 边界疏漏）恰好构成一套内部培训素材。建议以"修复 6 个失败 + 建立 CI 门禁"作为第一个里程碑，预计 1 周内恢复 master 绿；随后按 P1 计划固化规范为自动化约束。

> 如需我直接动手，我可以依次：①修复 6 个失败测试（含根因注释）→ ②新增 300 行 ArchUnit 规则 → ③拆分 WeChatClientManager。每步都以 `mvn test` 全绿验证。
