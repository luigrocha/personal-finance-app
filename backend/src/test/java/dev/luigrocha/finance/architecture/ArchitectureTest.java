package dev.luigrocha.finance.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import dev.luigrocha.finance.space.RequiresMembership;
import dev.luigrocha.finance.space.RequiresPermission;
import dev.luigrocha.finance.space.SpaceWebConfig;
import jakarta.persistence.Entity;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Example;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.repository.Repository;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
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

    /** Modules whose rows belong to a space (ADR 0010). */
    private static final String[] DATA_MODULES = {
        ROOT + ".account..", ROOT + ".asset..", ROOT + ".budget..", ROOT + ".category..", ROOT + ".goal..",
        ROOT + ".payment..", ROOT + ".recurring..", ROOT + ".schedule..", ROOT + ".statement..",
        ROOT + ".transaction..", ROOT + ".trip..", ROOT + ".invitation..", ROOT + ".audit.."
    };

    /**
     * Deliberate exceptions to the space-scoping rules, each justified (ADR 0013). The invitee of an invitation is
     * not a member yet, so its link cannot live under {@code /api/v1/spaces/{spaceId}}: the token is the
     * capability (a 256-bit secret naming one invitation of one space) and the service only works on that
     * invitation's space afterwards. Before the login, the invitation page stores the token's hash in the session
     * ({@code /api/v1/auth/pending-invitation}, no lookup). The daily cap per inviting user counts the caller's own
     * invitations in every space (a number about the caller only).
     */
    private static final Set<String> UNSCOPED_BY_DESIGN = Set.of(
            ROOT + ".invitation.InvitationRepository.findByTokenHash",
            ROOT + ".invitation.InvitationRepository.countByCreatedByAndCreatedAtAfter",
            ROOT + ".invitation.InvitationController",
            ROOT + ".invitation.PendingInvitationController");

    /**
     * A query either names the space or the id of a space-scoped parent that the service has already loaded through
     * a space-scoped lookup (transactions and statements hang from an account, expenses from a trip...).
     */
    private static final List<String> SCOPE_TOKENS =
            List.of("SpaceId", "AccountId", "StatementId", "TripId", "ScheduledPaymentId");

    private static final Set<String> UNSCOPED_CRUD = Set.of("findAll", "findById", "findAllById", "existsById",
            "count", "deleteAll", "deleteById", "deleteAllById", "getReferenceById", "getById", "getOne");

    @ArchTest
    static final ArchRule dataRepositoryQueriesAreSpaceScoped = methods().that()
            .areDeclaredInClassesThat().areAssignableTo(Repository.class)
            .and().areDeclaredInClassesThat().resideInAnyPackage(DATA_MODULES)
            .and().haveNameMatching("(find|exists|count|delete|remove|get|read|query|search|stream)[A-Z].*")
            .and(com.tngtech.archunit.base.DescribedPredicate.describe("are not unscoped by design",
                    (JavaMethod m) -> !UNSCOPED_BY_DESIGN.contains(m.getOwner().getName() + "." + m.getName())))
            .should(nameTheSpaceOrAScopedParent())
            .because("every row of a data module belongs to a space: a query without the space (or a parent that is "
                    + "itself space-scoped) could leak another space's data (ADR 0010)");

    @ArchTest
    static final ArchRule dataModulesNeverUseUnscopedCrudFinders = noClasses().that()
            .resideInAnyPackage(DATA_MODULES)
            .should().callMethodWhere(com.tngtech.archunit.base.DescribedPredicate.describe(
                    "an inherited finder that ignores the space (findById, findAll(), count()...)",
                    ArchitectureTest::isUnscopedCrudCall))
            .because("findById & co. return rows of any space; use a findBy...SpaceId query (ADR 0010)");

    @ArchTest
    static final ArchRule dataControllersLiveUnderASpace = classes().that().areAnnotatedWith(RestController.class)
            .and().resideInAnyPackage(concat(DATA_MODULES, ROOT + ".dashboard.."))
            .and(com.tngtech.archunit.base.DescribedPredicate.describe("are not unscoped by design",
                    (JavaClass c) -> !UNSCOPED_BY_DESIGN.contains(c.getName())))
            .should(beMappedUnder(SpaceWebConfig.SPACE_ROUTES))
            .because("the space interceptor checks membership only on /api/v1/spaces/{spaceId}/** (ADR 0010)");

    @ArchTest
    static final ArchRule spaceHandlersDeclareTheirPermission = methods().that().areDeclaredInClassesThat()
            .areAnnotatedWith(RestController.class).and().arePublic()
            .and(mappedUnder(SpaceWebConfig.SPACE_ROUTES))
            .should().beAnnotatedWith(RequiresPermission.class).orShould().beAnnotatedWith(RequiresMembership.class)
            .because("the permission interceptor checks the section and level a handler declares; a space-scoped "
                    + "handler without one is refused at runtime (ADR 0011)");

    /** Handler methods whose full path (class mapping + method mapping) starts with {@code prefix}. */
    private static com.tngtech.archunit.base.DescribedPredicate<JavaMethod> mappedUnder(String prefix) {
        return com.tngtech.archunit.base.DescribedPredicate.describe("are mapped under " + prefix,
                method -> handlerPaths(method).stream().anyMatch(p -> p.startsWith(prefix)));
    }

    private static List<String> handlerPaths(JavaMethod method) {
        List<String> own = methodMappingPaths(method);
        if (own == null) {
            return List.of(); // not a handler
        }
        List<String> base = method.getOwner().tryGetAnnotationOfType(RequestMapping.class)
                .map(m -> paths(m.value(), m.path())).orElse(List.of(""));
        List<String> result = new java.util.ArrayList<>();
        for (String b : base.isEmpty() ? List.of("") : base) {
            for (String o : own.isEmpty() ? List.of("") : own) {
                result.add(b + o);
            }
        }
        return result;
    }

    /** The paths of the method's mapping annotation, or null when it has none. */
    private static List<String> methodMappingPaths(JavaMethod m) {
        var get = m.tryGetAnnotationOfType(GetMapping.class);
        if (get.isPresent()) {
            return paths(get.get().value(), get.get().path());
        }
        var post = m.tryGetAnnotationOfType(PostMapping.class);
        if (post.isPresent()) {
            return paths(post.get().value(), post.get().path());
        }
        var put = m.tryGetAnnotationOfType(PutMapping.class);
        if (put.isPresent()) {
            return paths(put.get().value(), put.get().path());
        }
        var patch = m.tryGetAnnotationOfType(PatchMapping.class);
        if (patch.isPresent()) {
            return paths(patch.get().value(), patch.get().path());
        }
        var delete = m.tryGetAnnotationOfType(DeleteMapping.class);
        if (delete.isPresent()) {
            return paths(delete.get().value(), delete.get().path());
        }
        return m.tryGetAnnotationOfType(RequestMapping.class).map(r -> paths(r.value(), r.path())).orElse(null);
    }

    private static List<String> paths(String[] value, String[] path) {
        return List.of(value.length > 0 ? value : path);
    }

    private static String[] concat(String[] a, String b) {
        String[] out = java.util.Arrays.copyOf(a, a.length + 1);
        out[a.length] = b;
        return out;
    }

    private static ArchCondition<JavaClass> beMappedUnder(String prefix) {
        return new ArchCondition<>("be mapped under " + prefix) {
            @Override
            public void check(JavaClass controller, ConditionEvents events) {
                boolean ok = controller.tryGetAnnotationOfType(RequestMapping.class)
                        .map(m -> java.util.Arrays.stream(m.value()).allMatch(v -> v.startsWith(prefix))
                                && m.value().length > 0)
                        .orElse(false);
                if (!ok) {
                    events.add(SimpleConditionEvent.violated(controller, controller.getName()
                            + " is not mapped under " + prefix));
                }
            }
        };
    }

    private static boolean isUnscopedCrudCall(JavaCall<?> call) {
        if (!call.getTargetOwner().isAssignableTo(Repository.class)
                || !UNSCOPED_CRUD.contains(call.getName())) {
            return false;
        }
        // JpaSpecificationExecutor.findAll(spec)/count(spec): the specification carries the scope.
        return call.getTarget().getRawParameterTypes().stream()
                .noneMatch(t -> t.isAssignableTo(Specification.class) || t.isAssignableTo(Example.class));
    }

    private static ArchCondition<JavaMethod> nameTheSpaceOrAScopedParent() {
        return new ArchCondition<>("name the space or a space-scoped parent (" + SCOPE_TOKENS + ")") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                if (SCOPE_TOKENS.stream().noneMatch(method.getName()::contains)) {
                    events.add(SimpleConditionEvent.violated(method, method.getFullName()
                            + " is not scoped to a space"));
                }
            }
        };
    }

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
