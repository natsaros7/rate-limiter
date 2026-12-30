package org.poc.ratelimiter.limiter;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchIgnore;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@AnalyzeClasses(packages = "org.poc.ratelimiter.limiter", importOptions = DoNotIncludeTests.class)
class ArchitectureTest {

    // A rule that matches no class fails (archunit.properties), so these wait for the first domain class.
    // should_haveNoIgnoredRules_when_domainExists then fails until every @ArchIgnore here is deleted.
    private static final String NO_CODE_YET = "the skeleton has no domain, application or adapter class";

    @ArchTest
    @ArchIgnore(reason = NO_CODE_YET)
    static final ArchRule domain_shouldNotDependOnFrameworks = noClasses().that()
            .resideInAPackage("..domain..").should().dependOnClassesThat()
            .resideInAnyPackage("org.springframework..", "jakarta.persistence..",
                    "org.apache.kafka..", "java.sql..");

    @ArchTest
    @ArchIgnore(reason = NO_CODE_YET)
    static final ArchRule application_shouldNotDependOnAdapters = noClasses().that()
            .resideInAPackage("..application..").should().dependOnClassesThat()
            .resideInAPackage("..adapter..");

    @ArchTest
    @ArchIgnore(reason = NO_CODE_YET)
    static final ArchRule adapters_shouldNotDependOnEachOther = slices()
            .matching("..adapter.(*)..").should().notDependOnEachOther();

    @ArchTest
    @ArchIgnore(reason = NO_CODE_YET)
    static final ArchRule domainAndApplication_shouldNotDependOnRedis = noClasses().that()
            .resideInAnyPackage("..domain..", "..application..").should().dependOnClassesThat()
            .resideInAnyPackage("org.springframework.data.redis..", "io.lettuce..");

    @ArchTest
    @ArchIgnore(reason = NO_CODE_YET)
    static final ArchRule outAdapters_shouldNotDependOnEachOther = slices()
            .matching("..adapter.out.(*)..").should().notDependOnEachOther();

    @ArchTest
    @ArchIgnore(reason = NO_CODE_YET)
    static final ArchRule noFieldInjection = fields().should()
            .notBeAnnotatedWith(Autowired.class);

    @ArchTest
    static final ArchRule noSystemOut = NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;

    @ArchTest
    @ArchIgnore(reason = NO_CODE_YET)
    static final ArchRule noPackageCycles = slices()
            .matching("org.poc.ratelimiter.limiter.(*)..").should().beFreeOfCycles();

    @Test
    void should_failRule_when_ruleMatchesNoClasses() {
        final var classes = new ClassFileImporter().importPackages("org.poc.ratelimiter.limiter");
        final var vacuous = noClasses().that().resideInAPackage("..doesnotexist..")
                .should().accessClassesThat().resideInAPackage("..");

        assertThatThrownBy(() -> vacuous.check(classes)).isInstanceOf(AssertionError.class);
    }

    @Test
    void should_haveNoIgnoredRules_when_domainExists() {
        final var domainExists = new ClassFileImporter(List.of(new DoNotIncludeTests()))
                .importPackages("org.poc.ratelimiter.limiter").stream()
                .anyMatch(c -> c.getPackageName().contains(".domain"));
        final var ignored = Arrays.stream(ArchitectureTest.class.getDeclaredFields())
                .filter(f -> f.isAnnotationPresent(ArchIgnore.class)).map(Field::getName).toList();

        if (domainExists) {
            assertThat(ignored).isEmpty();
        }
    }
}
