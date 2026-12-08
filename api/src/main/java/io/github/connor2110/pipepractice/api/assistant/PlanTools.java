package io.github.connor2110.pipepractice.api.assistant;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetRepository;
import io.github.connor2110.pipepractice.api.format.FormatRepository;
import io.github.connor2110.pipepractice.api.plan.PlanService;
import io.github.connor2110.pipepractice.api.plan.PlanService.SessionPlanRequest;
import io.github.connor2110.pipepractice.api.settings.SettingsEntity;
import io.github.connor2110.pipepractice.api.settings.SettingsRepository;
import io.github.connor2110.pipepractice.api.settings.UsualLengths;
import io.github.connor2110.pipepractice.engine.model.Format;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * The assistant's tools for plans (PLAN.md release 6, "plans on request": "a 45-minute plan with an
 * MSR focus"): look-ups of what a plan is made from, and proposals to add or change a plan. A
 * proposed plan is checked exactly as the Plans screen's is (Bean Validation, then PlanService),
 * and saved only on the piper's yes.
 */
@Configuration
class PlanTools {

    /** What a block is, for Claude: the same fields and rules as the Plans screen's. */
    static final Map<String, Object> BLOCK = Map.of(
            "type", "object",
            "description", "One block of a plan, played in order. FORMAT: a format's id (\"msr\", \"hornpipe-and-jig\", "
                    + "or an own format's id from list_formats), count = how many. TYPE: a tune type's code, and size = "
                    + "how many tunes of it, played as one item (a piobaireachd: count = how many, each its own item). "
                    + "ANY_FIXED_SET: the fixed set most needing a play, count = how many. FIXED_SET: one set's id. "
                    + "TIMED: a label (\"Warm-up\") and minutes, 1 to 60, not logged. Leave out what a kind doesn't take.",
            "properties", Map.of(
                    "kind", Map.of("type", "string", "enum", List.of("FORMAT", "TYPE", "ANY_FIXED_SET", "FIXED_SET", "TIMED")),
                    "format", Map.of("type", "string"),
                    "type", Map.of("type", "string"),
                    "size", Map.of("type", "integer", "minimum", 1, "maximum", 20),
                    "fixedSetId", Map.of("type", "integer"),
                    "count", Map.of("type", "integer", "minimum", 1, "maximum", 20),
                    "label", Map.of("type", "string"),
                    "minutes", Map.of("type", "integer", "minimum", 1, "maximum", 60)),
            "required", List.of("kind"),
            "additionalProperties", false);

    private static Tool planTool(String name, String description, boolean withId) {
        Tool.InputSchema.Properties.Builder properties = Tool.InputSchema.Properties.builder();
        List<String> required = new ArrayList<>();
        if (withId) {
            properties.putAdditionalProperty("planId", JsonValue.from(Map.of("type", "integer",
                    "description", "The plan's id, from list_plans")));
            required.add("planId");
        }
        properties.putAdditionalProperty("name", JsonValue.from(Map.of("type", "string",
                "description", "The plan's name, at most 100 characters")));
        properties.putAdditionalProperty("blocks", JsonValue.from(Map.of("type", "array", "items", BLOCK,
                "description", "The blocks in playing order, 1 to 30")));
        required.addAll(List.of("name", "blocks"));
        return Tool.builder()
                .name(name)
                .description(description)
                .inputSchema(Tool.InputSchema.builder()
                        .properties(properties.build())
                        .required(required)
                        .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                        .build())
                .build();
    }

    /** Claude's plan as the Plans screen would send it, checked as the API checks that. */
    private static SessionPlanRequest plan(Map<String, Object> input, ObjectMapper json, Validator validator) {
        SessionPlanRequest plan;
        try {
            plan = json.convertValue(Map.of("name", input.getOrDefault("name", ""), "blocks", input.getOrDefault("blocks", List.of())),
                    SessionPlanRequest.class);
        } catch (RuntimeException unreadable) {
            throw new IllegalArgumentException("That plan isn't in the right shape: check each block's kind and fields");
        }
        Set<ConstraintViolation<SessionPlanRequest>> wrong = validator.validate(plan);
        if (!wrong.isEmpty()) {
            throw new IllegalArgumentException(wrong.stream()
                    .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; ")));
        }
        return plan;
    }

    @Bean
    AssistantTool listPlans(PlanService plans) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.tool("list_plans", "The piper's session plans in rotation order, each with its id, name, "
                        + "place in the rotation and blocks.", Map.of());
            }

            @Override
            public Object run(Map<String, Object> input) {
                return plans.list();
            }
        };
    }

    /**
     * A read-only transaction for a tool that reads an entity's collections (a set's tunes, a
     * format's slots). The tools run outside any transaction, and those collections load lazily, so
     * without one they fail (LazyInitializationException; the model test, 6 Dec 2026).
     */
    private static TransactionTemplate reading(PlatformTransactionManager transactions) {
        TransactionTemplate template = new TransactionTemplate(transactions);
        template.setReadOnly(true);
        return template;
    }

    @Bean
    AssistantTool listFormats(FormatRepository formats, PlatformTransactionManager transactions) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.tool("list_formats", "The formats a FORMAT block can use: the built-in ones (an MSR is a 2/4 "
                        + "march, a strathspey and a reel) and the piper's own, each with its id and its tune types in order.",
                        Map.of());
            }

            @Override
            public Object run(Map<String, Object> input) {
                List<Object> all = new ArrayList<>();
                Format.BUILT_IN.forEach(format -> all.add(Map.of("id", format.id(), "name", format.name(), "slots",
                        format.slots().stream().map(Enum::name).toList())));
                reading(transactions).executeWithoutResult(status -> formats.findAllByArchivedFalseOrderById().forEach(format -> all.add(Map.of(
                        "id", String.valueOf(format.getId()), "name", format.getName(),
                        "slots", format.getSlots().stream().map(Enum::name).toList()))));
                return all;
            }
        };
    }

    @Bean
    AssistantTool listFixedSets(FixedSetRepository sets, PlatformTransactionManager transactions) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.tool("list_fixed_sets", "The piper's fixed sets (tunes always played together, in order), "
                        + "each with its id, name, tune ids and whether it's in rotation.", Map.of());
            }

            @Override
            public Object run(Map<String, Object> input) {
                return reading(transactions).execute(status -> sets.findAllByArchivedFalseOrderById().stream().map(set -> Map.of("id", set.getId(),
                        "name", set.getName(), "tuneIds", List.copyOf(set.getTuneIds()), "inRotation", set.isInRotation()))
                        .toList());
            }
        };
    }

    @Bean
    AssistantTool getSettings(SettingsRepository settings, UsualLengths lengths) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.tool("get_settings", "What sizes a plan: the piper's usual session length in minutes, the "
                        + "rest between items in seconds (it counts towards the time), each tune type's usual length "
                        + "in seconds, and a short, medium and long piobaireachd's.", Map.of());
            }

            @Override
            public Object run(Map<String, Object> input) {
                SettingsEntity row = settings.current();
                return Map.of("usualMinutes", row.getUsualMinutes(), "restSeconds", row.getRestSeconds(),
                        "usualLengths", lengths.all(), "piobaireachdLengths", lengths.piobaireachd());
            }
        };
    }

    @Bean
    AssistantTool proposePlan(Proposals proposals, ObjectMapper json, Validator validator) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return planTool("propose_plan", "Proposes a new session plan. Saves nothing: the piper sees it and "
                        + "confirms. Birl checks it as the Plans screen would and says what's wrong if it wouldn't save. "
                        + "Size it to the time asked for, rests included (get_settings). For two plans, propose each.",
                        false);
            }

            @Override
            public Object run(Map<String, Object> input) {
                return proposals.proposePlan(plan(input, json, validator));
            }
        };
    }

    @Bean
    AssistantTool proposePlanChange(Proposals proposals, ObjectMapper json, Validator validator) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return planTool("propose_plan_change", "Proposes changing one of the piper's plans: its name and all its "
                        + "blocks, as they should be afterwards. Saves nothing: the piper sees it and confirms, and can "
                        + "undo it. Checked as the Plans screen would check it.", true);
            }

            @Override
            public Object run(Map<String, Object> input) {
                if (!(input.get("planId") instanceof Number planId)) {
                    throw new IllegalArgumentException("Give the plan's id, from list_plans");
                }
                return proposals.proposePlanChange(planId.longValue(), plan(input, json, validator));
            }
        };
    }
}
