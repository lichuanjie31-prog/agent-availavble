package com.youkeda.assistant.architecture;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(
        packages = "com.youkeda",
        importOptions = ImportOption.DoNotIncludeTests.class)
class PlatformDependencyRulesTest {

    @ArchTest
    static final ArchRule LEGACY_ROOT_PACKAGE_MUST_STAY_EMPTY = noClasses()
            .should().resideInAPackage("com.youkeda.agent..")
            .allowEmptyShould(true)
            .because("all production code lives under com.youkeda.assistant");

    @ArchTest
    static final ArchRule PLATFORM_MUST_NOT_DEPEND_ON_OUTER_LAYERS = noClasses()
            .that().resideInAPackage("..platform..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..feature..", "..channel..", "..infrastructure..")
            .because("platform must remain independent from business and adapters");
}
