package com.youkeda.assistant.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(
        packages = "com.youkeda.assistant",
        importOptions = ImportOption.DoNotIncludeTests.class)
class FeatureDependencyRulesTest {

    @ArchTest
    static final ArchRule FEATURES_MUST_NOT_DEPEND_ON_CHANNELS = noClasses()
            .that().resideInAPackage("..feature..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..channel..", "..infrastructure..")
            .allowEmptyShould(true)
            .because("features use platform ports and stay independent from adapters");

    @ArchTest
    static final ArchRule LEARNING_MUST_NOT_DEPEND_ON_PROVIDER_OR_RAG_IMPLEMENTATIONS = noClasses()
            .that().resideInAPackage("..feature.learning..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..channel.wechat..", "..infrastructure.persistence.rag..",
                    "..infrastructure.qwen..",
                    "dev.langchain4j..", "com.alibaba.dashscope..")
            .because("learning reaches channels, models and RAG through its ports");

    @ArchTest
    static final ArchRule LEARNING_DOMAIN_MUST_NOT_DEPEND_ON_SPRING = noClasses()
            .that().resideInAPackage("..feature.learning.domain..")
            .should().dependOnClassesThat().resideInAPackage("org.springframework..")
            .because("learning domain models contain business data and rules only");
}
