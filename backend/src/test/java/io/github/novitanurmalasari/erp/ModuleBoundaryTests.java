package io.github.novitanurmalasari.erp;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.springframework.data.repository.Repository;
import org.springframework.web.bind.annotation.RestController;

/**
 * The modular monolith's boundaries, checked on every build. A module may only use the
 * modules listed for it here; anything else fails the build, so the boundaries that would
 * allow splitting a module out later cannot erode unnoticed.
 */
class ModuleBoundaryTests {

    private static final String BASE = "io.github.novitanurmalasari.erp";
    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(BASE);

    /** Module -> the modules it may depend on. "demo" only seeds sample data and may use all. */
    private static final Map<String, Set<String>> ALLOWED = new LinkedHashMap<>();

    static {
        ALLOWED.put("common", Set.of());
        ALLOWED.put("tenant", Set.of("common"));
        ALLOWED.put("mail", Set.of("common"));
        ALLOWED.put("observability", Set.of("common"));
        ALLOWED.put("audit", Set.of("common", "tenant"));
        ALLOWED.put("auth", Set.of("common", "tenant", "audit", "mail"));
        ALLOWED.put("user", Set.of("common", "tenant", "audit", "auth"));
        ALLOWED.put("platform", Set.of("common", "tenant", "audit", "auth"));
        ALLOWED.put("config", Set.of("common", "tenant", "auth"));
        // Business modules know their company only through the tenant module: never users,
        // sign-in or platform administration.
        ALLOWED.put("customer", Set.of("common", "tenant", "audit"));
        ALLOWED.put("product", Set.of("common", "tenant", "audit"));
        ALLOWED.put("invoice", Set.of("common", "tenant", "audit", "customer", "product"));
        ALLOWED.put("dashboard", Set.of("common", "tenant", "customer", "product", "invoice"));
    }

    @Test
    void everyPackageIsAKnownModule() {
        Set<String> found = new HashSet<>();
        CLASSES.forEach(c -> {
            String rest = c.getPackageName().substring(BASE.length());
            if (!rest.isEmpty()) {
                found.add(rest.substring(1).split("\\.")[0]);
            }
        });
        found.remove("demo");
        org.assertj.core.api.Assertions.assertThat(ALLOWED.keySet()).containsAll(found);
    }

    @Test
    void modulesHaveNoCycles() {
        slices().matching(BASE + ".(*)..").should().beFreeOfCycles().check(CLASSES);
    }

    @TestFactory
    Stream<DynamicTest> modulesOnlyUseTheModulesTheyMay() {
        return ALLOWED.entrySet().stream().map(module -> DynamicTest.dynamicTest(module.getKey(), () -> {
            String[] forbidden = Stream.concat(ALLOWED.keySet().stream(), Stream.of("demo"))
                    .filter(other -> !other.equals(module.getKey()) && !module.getValue().contains(other))
                    .map(other -> BASE + "." + other + "..")
                    .toArray(String[]::new);
            noClasses().that().resideInAPackage(BASE + "." + module.getKey() + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(forbidden)
                    .check(CLASSES);
        }));
    }

    /**
     * A module's tables are its own. The exceptions are explicit: the dashboard reads totals
     * (a read model), and issuing an invoice locks the product rows it takes stock from.
     */
    @Test
    void repositoriesAreOnlyUsedByTheirModule() {
        Map<String, List<String>> readers = Map.of(
                "customer", List.of("dashboard"),
                "product", List.of("dashboard", "invoice"),
                "invoice", List.of("dashboard"),
                "auth", List.of("user", "platform"));
        readers.forEach((module, others) -> {
            String[] allowed = Stream.concat(Stream.of(module, "demo"), others.stream())
                    .map(name -> BASE + "." + name + "..").toArray(String[]::new);
            classes().that().resideInAPackage(BASE + "." + module + "..").and().areAssignableTo(Repository.class)
                    .should().onlyBeAccessed().byClassesThat().resideInAnyPackage(allowed)
                    .check(CLASSES);
        });
    }

    /** Controllers are entry points from the outside; no other code may call them. */
    @Test
    void nothingDependsOnAController() {
        noClasses().should().dependOnClassesThat().areAnnotatedWith(RestController.class)
                .allowEmptyShould(true).check(CLASSES);
    }

    /** Schema changes happen in one place, the tenant module, which runs every company's migrations. */
    @Test
    void onlyTheTenantModuleRunsMigrations() {
        noClasses().that().resideOutsideOfPackage(BASE + ".tenant..")
                .should().dependOnClassesThat().resideInAPackage("org.flywaydb..")
                .check(CLASSES);
    }

    /** Only the platform and the provisioning of new companies create or drop schemas. */
    @Test
    void schemasAreOnlyCreatedOrDroppedByAuthAndPlatform() {
        noClasses().that().resideOutsideOfPackages(BASE + ".tenant..", BASE + ".auth..", BASE + ".platform..")
                .should().dependOnClassesThat().haveFullyQualifiedName(BASE + ".tenant.TenantSchemas")
                .check(CLASSES);
    }
}
