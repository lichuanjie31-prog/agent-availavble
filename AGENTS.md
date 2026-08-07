# 项目开发约束

## 规范基线

1. Spring Boot 与 Java 代码遵循《阿里巴巴 Java 开发手册》。
2. 工程架构遵循 Microsoft Azure Architecture Center 的设计原则。
3. Agent 设计遵循 OpenAI《A practical guide to building agents》。
4. Git 协作遵循 Google Engineering Practices 与 Microsoft Git branching guidance。

## Agent Loop 文件限制

1. `agentloop` 下的生产 Java 文件最多 300 行，包含注释和空行。
2. 文件达到 250 行时，开发者应评估职责拆分，避免继续堆积。
3. 超过 300 行必须在同一次变更中拆分。
4. 优先按编排、输入解析、资料采集、模型生成、状态存储和外部发送拆分。
5. 每个业务子包放置 2 到 4 个顶层类型，每个 Java 文件只声明一个顶层类型。
6. 一个类只承担一个主要职责，仅跨子包协作的类型使用 `public`。
7. 拆分需要保持行为兼容，并补充或更新相关测试。

## 提交要求

1. 每次提交只解决一个完整问题，并带上相关测试。
2. 功能开发使用 `feature/<name>`，修复使用 `bugfix/<name>`。
3. 合并前执行 `mvn test`。
4. `master` 保持可编译、测试通过和可发布。
5. 公共框架、依赖、配置与数据库迁移的修改需要在合并前说明影响范围。
