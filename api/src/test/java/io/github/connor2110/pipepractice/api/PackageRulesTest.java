package io.github.connor2110.pipepractice.api;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * Package rules (builder note 51, D), checked on the compiled code:
 * <ol>
 * <li>The engine uses no Spring, JPA, Hibernate or database code: it stays plain Java.
 * <li>A feature package (account, archive, assistant, fixedset, format, name, plan, session,
 *     settings, tune) doesn't use another feature's entities or repositories; it goes through that
 *     feature's service. The code broke this in {@link #KNOWN} places when the rule came in (11 Dec
 *     2026); they're listed, not rewritten, as the note asked. A new break fails, and so does a
 *     listed one that's gone, so the list stays true: take it off.
 * <li>Only the assistant package uses the Anthropic SDK.
 * </ol>
 */
class PackageRulesTest {

    private static final String API = "io.github.connor2110.pipepractice.api.";

    private static final JavaClasses CODE = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("io.github.connor2110.pipepractice");

    /** Uses of another feature's entities and repositories when the rule came in: user -> used. */
    static final Set<String> KNOWN = Set.of(
            "account.AccountController -> settings.SettingsRepository",
            "archive.Archive -> fixedset.FixedSetEntity",
            "archive.Archive -> fixedset.FixedSetRepository",
            "archive.Archive -> format.FormatEntity",
            "archive.Archive -> format.FormatRepository",
            "archive.Archive -> plan.SessionPlanEntity",
            "archive.Archive -> plan.SessionPlanRepository",
            "archive.Archive -> tune.TuneEntity",
            "archive.Archive -> tune.TuneRepository",
            "assistant.LogChanges -> fixedset.FixedSetEntity",
            "assistant.LogChanges -> fixedset.FixedSetRepository",
            "assistant.LogChanges -> tune.TuneEntity",
            "assistant.LogChanges -> tune.TuneRepository",
            "assistant.PiperChanges -> fixedset.FixedSetEntity",
            "assistant.PiperChanges -> fixedset.FixedSetRepository",
            "assistant.PiperChanges -> format.FormatEntity",
            "assistant.PiperChanges -> format.FormatRepository",
            "assistant.PiperChanges -> plan.SessionPlanEntity",
            "assistant.PiperChanges -> plan.SessionPlanRepository",
            "assistant.PiperChanges -> tune.TuneEntity",
            "assistant.PiperChanges -> tune.TuneRepository",
            "assistant.PlanTools -> fixedset.FixedSetRepository",
            "assistant.PlanTools -> format.FormatRepository",
            "assistant.PlanTools -> settings.SettingsRepository",
            "assistant.PlanTools$2 -> format.FormatEntity",
            "assistant.PlanTools$2 -> format.FormatRepository",
            "assistant.PlanTools$3 -> fixedset.FixedSetEntity",
            "assistant.PlanTools$3 -> fixedset.FixedSetRepository",
            "assistant.PlanTools$4 -> settings.SettingsEntity",
            "assistant.PlanTools$4 -> settings.SettingsRepository",
            "assistant.Proposals -> fixedset.FixedSetRepository",
            "assistant.Proposals -> session.PracticeSessionRepository",
            "assistant.Proposals -> tune.TuneEntity",
            "assistant.Proposals -> tune.TuneRepository",
            "assistant.SetFormatChanges -> fixedset.FixedSetEntity",
            "assistant.SetFormatChanges -> fixedset.FixedSetRepository",
            "assistant.SetFormatChanges -> format.FormatEntity",
            "assistant.SetFormatChanges -> format.FormatRepository",
            "assistant.SetFormatChanges -> plan.SessionPlanRepository",
            "assistant.SetFormatChanges -> tune.TuneEntity",
            "assistant.SetFormatChanges -> tune.TuneRepository",
            "fixedset.FixedSetService -> tune.TuneEntity",
            "fixedset.FixedSetService -> tune.TuneRepository",
            "plan.PlanService -> fixedset.FixedSetEntity",
            "plan.PlanService -> fixedset.FixedSetRepository",
            "plan.PlanService -> format.FormatEntity",
            "plan.PlanService -> format.FormatRepository",
            "session.PracticeData -> fixedset.FixedSetEntity",
            "session.PracticeData -> fixedset.FixedSetRepository",
            "session.PracticeData -> format.FormatEntity",
            "session.PracticeData -> format.FormatRepository",
            "session.PracticeData -> plan.SessionPlanEntity",
            "session.PracticeData -> plan.SessionPlanRepository",
            "session.PracticeData -> settings.SettingsEntity",
            "session.PracticeData -> settings.SettingsRepository",
            "session.PracticeData -> tune.TuneEntity",
            "session.PracticeData -> tune.TuneRepository",
            "session.PracticeData$Snapshot -> settings.SettingsEntity",
            "session.RecommendController -> settings.SettingsEntity",
            "session.SessionLog -> fixedset.FixedSetRepository",
            "session.SessionLog -> tune.TuneEntity",
            "session.SessionLog -> tune.TuneRepository",
            "tune.TuneService -> fixedset.FixedSetEntity",
            "tune.TuneService -> fixedset.FixedSetRepository",
            "tune.TuneService -> session.PracticeSessionRepository");

    @Test
    void theEngineIsPlainJava() {
        noClasses().that().resideInAPackage("io.github.connor2110.pipepractice.engine..")
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta.persistence..",
                        "org.hibernate..", "java.sql..", "javax.sql..")
                .check(CODE);
    }

    @Test
    void onlyTheAssistantUsesTheAnthropicSdk() {
        noClasses().that().resideOutsideOfPackage("io.github.connor2110.pipepractice.api.assistant..")
                .should().dependOnClassesThat().resideInAPackage("com.anthropic..")
                .check(CODE);
    }

    @Test
    void aFeatureGoesThroughAnothersServiceNotItsEntitiesOrRepositories() {
        Set<String> found = new TreeSet<>();
        for (JavaClass user : CODE) {
            String from = feature(user);
            if (from == null) {
                continue;
            }
            for (Dependency dependency : user.getDirectDependenciesFromSelf()) {
                JavaClass used = dependency.getTargetClass();
                String to = feature(used);
                String name = used.getSimpleName();
                if (to != null && !to.equals(from) && (name.endsWith("Entity") || name.endsWith("Repository"))) {
                    found.add(user.getName().substring(API.length()) + " -> " + used.getName().substring(API.length()));
                }
            }
        }
        assertThat(found).as("new uses of another feature's entities or repositories: go through its service")
                .isSubsetOf(KNOWN);
        assertThat(KNOWN).as("listed uses that are gone: take them off KNOWN").isSubsetOf(found);
    }

    /** The feature a class is in (the package under api), or null outside them. */
    private static String feature(JavaClass type) {
        String name = type.getPackageName();
        if (!name.startsWith(API)) {
            return null;
        }
        return name.substring(API.length()).split("[.]")[0];
    }
}
