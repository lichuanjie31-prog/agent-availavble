package com.youkeda.assistant.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 验证旧 AgentLoop 架构已迁移完成，防止回归。
 */
@AnalyzeClasses(
        packages = "com.youkeda.assistant",
        importOptions = ImportOption.DoNotIncludeTests.class)
class AgentLoopMigrationRulesTest {

    /**
     * 领域 feature 包不得直接依赖 AgentLoopRuntimeAdapter（已迁移到统一 Handler）。
     * UnifiedAgentRuntime 本身仍可使用它作为未迁移 Loop 的兜底。
     */
    @ArchTest
    static final ArchRule FEATURE_MUST_NOT_DEPEND_ON_AGENT_LOOP_ADAPTER = noClasses()
            .that().resideInAPackage("..feature..")
            .should().dependOnClassesThat()
            .areAssignableTo(
                    com.youkeda.assistant.platform.agent.runtime.internal.AgentLoopRuntimeAdapter.class)
            .because("领域模块必须通过 AgentRuntimeHandler 进入统一 Runtime，"
                    + "不得直接依赖 AgentLoopRuntimeAdapter");

    /**
     * 领域 feature 包不得直接依赖已废弃的 TravelGuideAgentLoop。
     */
    @ArchTest
    static final ArchRule FEATURE_TRAVEL_MUST_NOT_DEPEND_ON_OLD_LOOP = noClasses()
            .that().resideInAPackage("..feature.travel..")
            .should().dependOnClassesThat()
            .areAssignableTo(
                    com.youkeda.assistant.feature.travel.guide.TravelGuideAgentLoop.class)
            .because("Travel 已迁移到 TravelGuideHandler → TravelGuideWorkflow");

    /**
     * 领域 feature 包不得直接依赖已废弃的 HousingDecisionAgentLoop。
     */
    @ArchTest
    static final ArchRule FEATURE_HOUSING_MUST_NOT_DEPEND_ON_OLD_LOOP = noClasses()
            .that().resideInAPackage("..feature.housing..")
            .should().dependOnClassesThat()
            .areAssignableTo(
                    com.youkeda.assistant.feature.housing.HousingDecisionAgentLoop.class)
            .because("Housing 已迁移到 HousingDecisionHandler");

    /**
     * 领域 AgentRuntimeHandler 应在 feature 或 platform 包中。
     * LangGraphChatRuntimeHandler 在 infrastructure 中是现有例外。
     */
    @ArchTest
    static final ArchRule HANDLERS_MUST_RESIDE_IN_FEATURE_OR_PLATFORM = classes()
            .that().implement(
                    com.youkeda.assistant.platform.agent.runtime.internal.AgentRuntimeHandler.class)
            .and().resideOutsideOfPackage("..infrastructure..")
            .should().resideInAnyPackage("..feature..", "..platform..")
            .because("新领域 AgentRuntimeHandler 应位于 feature 业务包或 platform 平台包");

    /**
     * DomainRuntimeConfiguration 已被删除，infrastructure.qwen.chat.runtime 下
     * 不得再创建新的 DomainWorkflowRuntimeHandler。
     */
    @ArchTest
    static final ArchRule NO_DOMAIN_WORKFLOW_HANDLER_IN_QWEN = noClasses()
            .should().resideInAPackage(
                    "com.youkeda.assistant.infrastructure.qwen.chat.runtime")
            .andShould().haveSimpleName("DomainWorkflowRuntimeHandler")
            .because("DomainWorkflowRuntimeHandler 已删除，由领域 Handler 直接替代");

    /**
     * 领域 feature.travel 不得直接依赖阿里 DashScope/Qwen 原生 SDK。
     * dev.langchain4j 作为框架层允许使用。
     */
    @ArchTest
    static final ArchRule TRAVEL_MUST_NOT_DEPEND_ON_DASHSCOPE_SDK = noClasses()
            .that().resideInAPackage("..feature.travel..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.alibaba.dashscope..")
            .because("Travel 领域应通过 platform 门面调用模型，不得直接依赖阿里云 SDK");

    /**
     * Housing 领域不得直接依赖阿里 DashScope/Qwen 原生 SDK。
     */
    @ArchTest
    static final ArchRule HOUSING_MUST_NOT_DEPEND_ON_DASHSCOPE_SDK = noClasses()
            .that().resideInAPackage("..feature.housing..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.alibaba.dashscope..")
            .because("Housing 领域应通过 platform 门面调用模型，不得直接依赖阿里云 SDK");
}
