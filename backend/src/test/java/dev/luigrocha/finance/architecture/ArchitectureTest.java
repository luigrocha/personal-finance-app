package dev.luigrocha.finance.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.persistence.Entity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.repository.Repository;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

/**
 * Module rules, checked on every build. A module is a top-level package under {@code dev.luigrocha.finance}; see
 * {@code docs/architecture.md} and ADR 0005.
 */
@AnalyzeClasses(packages = "dev.luigrocha.finance", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String ROOT = "dev.luigrocha.finance";

    @ArchTest
    static final ArchRule modulesHaveNoCycles = slices().matching(ROOT + ".(*)..")
            .should().beFreeOfCycles()
            .because("a module that needs to be told about another one's changes listens to an event or "
                    + "defines a port (see ScheduledPaymentDeleted, PaymentStatusLookup)");

    @ArchTest
    static final ArchRule repositoriesStayInsideTheirModule = classes().that().areAssignableTo(Repository.class)
            .should(onlyBeUsedInsideTheirModule())
            .because("other modules go through the module's *Queries/*Service API; only the demo seeder may "
                    + "write test data directly");

    @ArchTest
    static final ArchRule commonDependsOnNoFeature = noClasses().that().resideInAPackage(ROOT + ".common..")
            .should().dependOnClassesThat(resideInAPackage(ROOT + "..")
                    .and(not(resideInAPackage(ROOT + ".common.."))));

    @ArchTest
    static final ArchRule nothingDependsOnTheDemoSeeder = noClasses().that()
            .resideOutsideOfPackages(ROOT + ".demo..")
            .should().dependOnClassesThat().resideInAPackage(ROOT + ".demo..");

    @ArchTest
    static final ArchRule controllersOnlyTalkToServices = noClasses().that().areAnnotatedWith(RestController.class)
            .should().dependOnClassesThat().areAssignableTo(Repository.class)
            .because("controllers are thin: validation and HTTP mapping, the use case lives in a service");

    @ArchTest
    static final ArchRule controllersNeverExposeEntities = methods().that().areDeclaredInClassesThat()
            .areAnnotatedWith(RestController.class).and().arePublic()
            .should().notHaveRawReturnType(annotatedWithEntity())
            .because("the API contract is made of DTO records, never JPA entities");

    @ArchTest
    static final ArchRule noFieldInjection = fields().should().notBeAnnotatedWith(Autowired.class)
            .because("constructor injection keeps dependencies explicit and classes testable without Spring");

    @ArchTest
    static final ArchRule servicesAreNotControllers = classes().that().areAnnotatedWith(Service.class)
            .should().notBeAnnotatedWith(RestController.class);

    private static com.tngtech.archunit.base.DescribedPredicate<JavaClass> annotatedWithEntity() {
        return com.tngtech.archunit.base.DescribedPredicate.describe("a JPA entity",
                c -> c.isAnnotatedWith(Entity.class));
    }

    private static ArchCondition<JavaClass> onlyBeUsedInsideTheirModule() {
        return new ArchCondition<>("only be used inside their module (or by the demo seeder)") {
            @Override
            public void check(JavaClass repository, ConditionEvents events) {
                String module = module(repository);
                repository.getDirectDependenciesToSelf().forEach(dependency -> {
                    String user = module(dependency.getOriginClass());
                    if (!module.equals(user) && !"demo".equals(user)) {
                        events.add(SimpleConditionEvent.violated(dependency, dependency.getDescription()));
                    }
                });
            }
        };
    }

    private static String module(JavaClass type) {
        String rest = type.getPackageName().substring(Math.min(type.getPackageName().length(), ROOT.length() + 1));
        int dot = rest.indexOf('.');
        return dot < 0 ? rest : rest.substring(0, dot);
    }
}
