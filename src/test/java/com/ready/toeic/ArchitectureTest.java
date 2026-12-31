package com.ready.toeic;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * 부를 수 있는 영역의 표는 docs 레포의 코드컨벤션_BE 1장이 원본이고, 검사하는 코드는 이 파일이 원본이다.
 */
@AnalyzeClasses(packages = "com.ready.toeic", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    static final String ROOT = "com.ready.toeic.";

    /** 영역 → 부를 수 있는 곳. 위의 표와 같다 */
    static final Map<String, List<String>> ALLOWED = Map.of(
            "account", List.of(),
            "content", List.of("ai"),
            "ai", List.of(),
            "learning.shared", List.of(),
            "learning.practice", List.of("content", "learning.shared"),
            "learning.progress", List.of("learning.practice", "content", "learning.shared"),
            "learning.planning", List.of("learning.progress", "learning.practice", "account", "content", "ai", "learning.shared"));

    /** 영역 → 그 영역이 대신 구현하는 Port의 주인 */
    static final Map<String, List<String>> IMPLEMENTED_BY = Map.of(
            "content", List.of("account"),
            "ai", List.of("account"),
            "learning.practice", List.of("account", "content"),
            "learning.planning", List.of("account", "ai"));

    @ArchTest
    static void 영역은_표에_있는_곳의_공개_폴더만_쓴다(JavaClasses classes) {
        ALLOWED.forEach((area, allowed) -> {
            String[] others = ALLOWED.keySet().stream().filter(a -> !a.equals(area)).map(a -> ROOT + a + "..").toArray(String[]::new);
            String[] open = Stream.concat(
                    IMPLEMENTED_BY.getOrDefault(area, List.of()).stream().map(a -> ROOT + a + ".application.port.."),
                    allowed.stream().flatMap(a -> a.equals("learning.shared") ? Stream.of(ROOT + a + "..")
                            : Stream.of("application.usecase", "domain.event").map(p -> ROOT + a + "." + p + "..")))
                    .toArray(String[]::new);
            noClasses().that().resideInAPackage(ROOT + area + "..")
                    .should().dependOnClassesThat(resideInAnyPackage(others).and(not(resideInAnyPackage(open))))
                    .allowEmptyShould(true).check(classes);
        });
    }

    @ArchTest
    static void 다른_도메인은_Adapter로만_부른다(JavaClasses classes) {
        List<String> domains = List.of("account", "content", "learning", "ai");
        domains.forEach(domain -> noClasses()
                .that().resideInAPackage(ROOT + domain + "..").and().resideOutsideOfPackage("..infrastructure..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        domains.stream().filter(d -> !d.equals(domain)).map(d -> ROOT + d + "..").toArray(String[]::new))
                .allowEmptyShould(true).check(classes));
    }

    @ArchTest
    static final ArchRule global은_도메인을_모른다 = noClasses().that().resideInAPackage(ROOT + "global..")
            .should().dependOnClassesThat().resideInAnyPackage(ROOT + "account..", ROOT + "content..", ROOT + "learning..", ROOT + "ai..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule 도메인_사이에_순환이_없다 = slices().matching(ROOT + "(*)..").should().beFreeOfCycles();

    @ArchTest
    static final ArchRule domain은_바깥_계층을_모른다 = noClasses().that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage("..application..", "..infrastructure..", "..presentation..");

    @ArchTest
    static final ArchRule 나눈_모델은_Spring과_JPA를_모른다 = noClasses()
            .that().resideInAPackage("..domain..").and().resideOutsideOfPackage("..domain.entity..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta.persistence..");

    @ArchTest
    static final ArchRule application은_infrastructure를_모른다 = noClasses().that().resideInAPackage("..application..")
            .should().dependOnClassesThat().resideInAPackage("..infrastructure..");

    @ArchTest
    static final ArchRule 지금은_Clock에서만_얻는다 = noClasses().should().callMethodWhere(DescribedPredicate.describe(
            "Clock 없이 지금 시각을 얻음", (JavaCall<?> call) ->
                    call.getTargetOwner().getPackageName().equals("java.time") && call.getName().equals("now")
                            && call.getTarget().getRawParameterTypes().stream().noneMatch(p -> p.isEquivalentTo(Clock.class))
                    || call.getTargetOwner().isEquivalentTo(System.class) && call.getName().equals("currentTimeMillis")));
}
