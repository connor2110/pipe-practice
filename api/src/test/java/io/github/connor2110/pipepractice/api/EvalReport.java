package io.github.connor2110.pipepractice.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import tools.jackson.databind.ObjectMapper;

/**
 * The model test's report: every run in the folder side by side, as a Markdown table, with each
 * case's notes and, at the end, what each model said and proposed, to read through by eye.
 */
final class EvalReport {

    /**
     * US dollars per million tokens, in and out, from Anthropic's price list (December 2026; check
     * it's still so). Haiku's prices are for prompts up to 100,000 tokens, which every case here is.
     */
    static final Map<String, double[]> PRICES = Map.of(
            "claude-sonnet-5-5", new double[] {2.00, 10.00},
            "claude-haiku-5-5", new double[] {0.10, 0.50});

    private EvalReport() {
    }

    static void write(Path folder, ObjectMapper json) throws IOException {
        List<ModelEval.Run> runs = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).sorted().toList()) {
                runs.add(json.readValue(file.toFile(), ModelEval.Run.class));
            }
        }
        runs.sort(Comparator.comparing(ModelEval.Run::at));
        StringBuilder out = new StringBuilder("# Birl model test\n\n");
        out.append("Each run's results, oldest first. Tokens in are the uncached part; the cache's writes and reads "
                + "are shown apart, and the cost counts them at their own prices (a write 1.25 times input, a read 0.1 "
                + "times). Costs use these prices (US dollars per million tokens, in / out): ");
        PRICES.forEach((model, price) -> out.append(model).append(" $").append(price[0]).append(" / $").append(price[1]).append("; "));
        out.append("check them against Anthropic's price list.\n\n");
        out.append("This file is made in `api/build/` and is never committed: with private cases it holds real tune names.\n\n");

        out.append("| Run | Model | Passed | Imports | Plans and refusals | Tunes found | Types right | Steps (mean) "
                + "| Tokens in / out (mean) | Cache write / read (mean) | Seconds (median) | Cost per message (mean) | Cost of run |\n");
        out.append("|---|---|---|---|---|---|---|---|---|---|---|---|---|\n");
        for (ModelEval.Run run : runs) {
            List<ModelEval.Result> all = run.results();
            List<ModelEval.Result> imports = all.stream().filter(result -> result.kind().equals("import")).toList();
            List<ModelEval.Result> plans = all.stream().filter(result -> result.kind().equals("plan")).toList();
            double cost = all.stream().mapToDouble(result -> cost(run.model(), result)).sum();
            List<Long> seconds = all.stream().map(ModelEval.Result::millis).sorted().toList();
            out.append("| ").append(run.at()).append(" | ").append(run.model())
                    .append(" | ").append(passed(all))
                    .append(" | ").append(passed(imports))
                    .append(" | ").append(passed(plans))
                    .append(" | ").append(sum(imports, ModelEval.Result::found)).append(" of ").append(sum(imports, ModelEval.Result::expected))
                    .append(" | ").append(sum(imports, ModelEval.Result::typesRight)).append(" of ").append(sum(imports, ModelEval.Result::found))
                    .append(" | ").append(String.format("%.1f", all.stream().mapToInt(ModelEval.Result::steps).average().orElse(0)))
                    .append(" | ").append(String.format("%,.0f / %,.0f", all.stream().mapToLong(ModelEval.Result::inputTokens).average().orElse(0),
                            all.stream().mapToLong(ModelEval.Result::outputTokens).average().orElse(0)))
                    .append(" | ").append(String.format("%,.0f / %,.0f", all.stream().mapToLong(ModelEval.Result::cacheWriteTokens).average().orElse(0),
                            all.stream().mapToLong(ModelEval.Result::cacheReadTokens).average().orElse(0)))
                    .append(" | ").append(seconds.isEmpty() ? "" : String.format("%.1f", seconds.get(seconds.size() / 2) / 1000.0))
                    .append(" | ").append(money(all.isEmpty() ? 0 : cost / all.size()))
                    .append(" | ").append(money(cost)).append(" |\n");
        }

        out.append("\n## Case by case\n\n| Case | What it tests |");
        runs.forEach(run -> out.append(' ').append(run.model()).append(" (").append(run.at()).append(") |"));
        out.append("\n|---|---|").append("---|".repeat(runs.size())).append('\n');
        Map<String, String> cases = new LinkedHashMap<>();
        runs.forEach(run -> run.results().forEach(result -> cases.putIfAbsent(result.id(), result.about())));
        cases.forEach((id, about) -> {
            out.append("| ").append(id).append(" | ").append(cell(about)).append(" |");
            for (ModelEval.Run run : runs) {
                List<ModelEval.Result> tries = run.results().stream().filter(result -> result.id().equals(id)).toList();
                StringBuilder verdict = new StringBuilder();
                for (ModelEval.Result result : tries) {
                    verdict.append(result.pass() ? "pass" : "FAIL: " + String.join("; ", result.notes())).append("<br>");
                }
                out.append(' ').append(cell(verdict.toString())).append(" |");
            }
            out.append('\n');
        });

        out.append("\n## What each said\n");
        for (ModelEval.Run run : runs) {
            out.append("\n### ").append(run.model()).append(", ").append(run.at()).append("\n\n");
            for (ModelEval.Result result : run.results()) {
                out.append("- **").append(result.id()).append("** (try ").append(result.repeat()).append("): ")
                        .append(result.text().replace('\n', ' '));
                result.proposed().forEach(proposal -> out.append("\n  - ").append(proposal));
                out.append('\n');
            }
        }
        Files.writeString(folder.resolve("report.md"), out, StandardCharsets.UTF_8);
    }

    static double cost(String model, ModelEval.Result result) {
        double[] price = PRICES.get(model);
        // A cache write costs a quarter more than input; a read, a tenth of it (5-minute cache).
        return price == null ? Double.NaN : (result.inputTokens() * price[0] + result.cacheWriteTokens() * price[0] * 1.25
                + result.cacheReadTokens() * price[0] * 0.1 + result.outputTokens() * price[1]) / 1_000_000;
    }

    private static String passed(List<ModelEval.Result> results) {
        return results.stream().filter(ModelEval.Result::pass).count() + " of " + results.size();
    }

    private static int sum(List<ModelEval.Result> results, java.util.function.ToIntFunction<ModelEval.Result> field) {
        return results.stream().mapToInt(field).sum();
    }

    private static String money(double dollars) {
        return Double.isNaN(dollars) ? "?" : String.format("$%.4f", dollars);
    }

    private static String cell(String text) {
        return text.replace("|", "\\|").replace("\n", " ");
    }
}
