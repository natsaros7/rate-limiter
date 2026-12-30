package org.poc.ratelimiter.limiter;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@AnalyzeClasses(packages = ArchitectureTest.BASE, importOptions = DoNotIncludeTests.class)
class ArchitectureTest {

    static final String BASE = "org.poc.ratelimiter.limiter";

    private static final JavaClasses CODE =
            new ClassFileImporter(List.of(new DoNotIncludeTests())).importPackages(BASE);

    @ArchTest
    static final ArchRule domain_shouldNotDependOnFrameworks = fromFirstClassIn("..domain..",
            noClasses().that()
            .resideInAPackage("..domain..").should().dependOnClassesThat()
            .resideInAnyPackage("org.springframework..", "jakarta.persistence..",
                    "org.apache.kafka..", "java.sql.."));

    @ArchTest
    static final ArchRule application_shouldNotDependOnAdapters = fromFirstClassIn("..application..",
            noClasses().that()
            .resideInAPackage("..application..").should().dependOnClassesThat()
            .resideInAPackage("..adapter.."));

    @ArchTest
    static final ArchRule adapters_shouldNotDependOnEachOther = fromFirstClassIn("..adapter..",
            slices()
            .matching("..adapter.(*)..").should().notDependOnEachOther());

    @ArchTest
    static final ArchRule domainAndApplication_shouldNotDependOnRedis = fromFirstClassIn("..domain..",
            noClasses().that()
            .resideInAnyPackage("..domain..", "..application..").should().dependOnClassesThat()
            .resideInAnyPackage("org.springframework.data.redis..", "io.lettuce.."));

    @ArchTest
    static final ArchRule outAdapters_shouldNotDependOnEachOther = fromFirstClassIn("..adapter.out..",
            slices()
            .matching("..adapter.out.(*)..").should().notDependOnEachOther());

    @ArchTest
    static final ArchRule noFieldInjection = fromFirstClassIn("..adapter..",
            fields().should()
            .notBeAnnotatedWith(Autowired.class));

    @ArchTest
    static final ArchRule noSystemOut = NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;

    @ArchTest
    static final ArchRule noPackageCycles = fromFirstClassIn("..domain..",
            slices()
            .matching("org.poc.ratelimiter.limiter.(*)..").should().beFreeOfCycles());

    @Test
    void should_failOnNoMatch_when_packageHasClasses() {
        assertThatThrownBy(() -> fromFirstClassIn(BASE, matchesNothing()).check(CODE)).isInstanceOf(AssertionError.class);
    }

    @Test
    void should_passOnNoMatch_when_packageIsEmpty() {
        assertThatCode(() -> fromFirstClassIn("..doesnotexist..", matchesNothing()).check(CODE)).doesNotThrowAnyException();
    }

    private static ArchRule matchesNothing() {
        return noClasses().that().resideInAPackage("..doesnotexist..").should().accessClassesThat().resideInAPackage("..");
    }

    /** A rule that matches no class fails (archunit.properties). This lifts that only while its package has no class yet. */
    private static ArchRule fromFirstClassIn(final String packageIdentifier, final ArchRule rule) {
        return rule.allowEmptyShould(CODE.stream().noneMatch(resideInAPackage(packageIdentifier)));
    }
}
