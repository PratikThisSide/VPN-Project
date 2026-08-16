package com.openmesh.vpn;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

class ArchitectureTest {

    private static final String ROOT = "com.openmesh.vpn";

    private final JavaClasses classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(ROOT + ".api", ROOT + ".application", ROOT + ".domain", ROOT + ".infrastructure");

    @Test
    void layersDependOnlyOnLowerLayers() {
        ArchRule rule = layeredArchitecture()
                .consideringAllDependencies()
                .layer("api").definedBy(ROOT + ".api..")
                .optionalLayer("application").definedBy(ROOT + ".application..")
                .layer("domain").definedBy(ROOT + ".domain..")
                .layer("infrastructure").definedBy(ROOT + ".infrastructure..")
                .whereLayer("api").mayOnlyBeAccessedByLayers("infrastructure")
                .whereLayer("application").mayOnlyBeAccessedByLayers("api", "infrastructure")
                .whereLayer("domain").mayOnlyBeAccessedByLayers("api", "application", "infrastructure")
                .whereLayer("infrastructure").mayNotBeAccessedByAnyLayer();
        rule.check(classes);
    }

    @Test
    void domainDoesNotDependOnSpringOrJakarta() {
        ArchRule rule = classes().that().resideInAPackage(ROOT + ".domain..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage(
                        "java..",
                        ROOT + ".domain..",
                        "org.springframework.util..",
                        "org.slf4j..",
                        "jakarta.validation.."
                );
        rule.check(classes);
    }

    @Test
    void controllersOnlyLiveInApiLayer() {
        ArchRule rule = classes().that().areAnnotatedWith(org.springframework.web.bind.annotation.RestController.class)
                .should().resideInAPackage(ROOT + ".api..")
                .allowEmptyShould(true);
        rule.check(classes);
    }
}