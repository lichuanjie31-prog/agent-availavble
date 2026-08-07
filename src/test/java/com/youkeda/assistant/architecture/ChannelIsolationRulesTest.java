package com.youkeda.assistant.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "com.youkeda", importOptions = ImportOption.DoNotIncludeTests.class)
class ChannelIsolationRulesTest {

    @ArchTest
    static final ArchRule PLATFORM_MUST_NOT_DEPEND_ON_WECHAT = noClasses()
            .that().resideInAPackage("com.youkeda.assistant.platform..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.youkeda.assistant.channel.wechat..",
                    "com.youkeda.assistant.channel.wechat.message.model..",
                    "com.github.wechat..")
            .because("platform code uses channel-neutral request and result models");

    @ArchTest
    static final ArchRule AGENT_CORE_MUST_NOT_DEPEND_ON_WECHAT = noClasses()
            .that().resideInAPackage("com.youkeda.assistant.infrastructure.qwen.langgraph..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.youkeda.assistant.channel.wechat..",
                    "com.youkeda.assistant.channel.wechat.message.model..",
                    "com.github.wechat..")
            .because("the Agent core is invoked through AgentGateway");

    @ArchTest
    static final ArchRule AGENT_LOOPS_MUST_NOT_DEPEND_ON_WECHAT_SDK = noClasses()
            .that().resideInAPackage("..agentloop..")
            .should().dependOnClassesThat().resideInAPackage("com.github.wechat..")
            .allowEmptyShould(true)
            .because("Agent loops cannot interpret SDK objects");

    @ArchTest
    static final ArchRule TOOLS_AND_SKILLS_MUST_NOT_DEPEND_ON_WECHAT_SDK = noClasses()
            .that().resideInAnyPackage("..tool..", "..skill..")
            .should().dependOnClassesThat().resideInAPackage("com.github.wechat..")
            .because("tools and skills remain channel-neutral");

    @ArchTest
    static final ArchRule NEUTRAL_MODELS_MUST_NOT_REFERENCE_WECHAT_TYPES = noClasses()
            .that().areAssignableTo(com.youkeda.assistant.platform.agent.model.AgentRequest.class)
            .or().areAssignableTo(com.youkeda.assistant.platform.agent.model.AgentResult.class)
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.youkeda.assistant.channel.wechat..",
                    "com.youkeda.assistant.channel.wechat.message.model..",
                    "com.github.wechat..")
            .because("neutral models cross every channel boundary");

    @ArchTest
    static final ArchRule RUNTIME_STATE_MUST_NOT_REFERENCE_FRAMEWORK_TYPES = noClasses()
            .that().areAssignableTo(
                    com.youkeda.assistant.platform.agent.runtime.AgentState.class)
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.github.wechat..", "org.springframework..")
            .because("runtime state must remain serializable and channel-neutral");

    @ArchTest
    static final ArchRule WECHAT_HANDLERS_MUST_NOT_INSTANTIATE_BUSINESS_AGENTS = noClasses()
            .that().resideInAPackage("..wechat.handler..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..feature.briefing..", "..feature.learning..",
                    "..feature.housing..", "..feature.travel..")
            .because("handlers delegate through the inbound application boundary");
}
