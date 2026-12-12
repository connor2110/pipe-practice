package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.api.assistant.UploadedFile;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * The model test's own set, checked without Claude: every case reads, says what it expects, and
 * makes a file Birl can read. So the test is sound before anyone pays to run it.
 */
class EvalCasesTest {

    private static List<ModelEval.Case> cases() throws IOException {
        try (InputStream in = EvalCasesTest.class.getResourceAsStream("/model-eval/cases.json")) {
            return JsonMapper.builder().build().readValue(in, new TypeReference<List<ModelEval.Case>>() { });
        }
    }

    @Test
    void everyCaseHasAMessageAndOneExpectation() throws IOException {
        List<ModelEval.Case> cases = cases();

        assertThat(cases).hasSizeGreaterThanOrEqualTo(20);
        assertThat(cases).extracting(ModelEval.Case::id).doesNotHaveDuplicates();
        for (ModelEval.Case test : cases) {
            // One message, or a conversation of several (turns), not both.
            if (test.turns() == null) {
                assertThat(test.message()).as(test.id()).isNotBlank();
            } else {
                assertThat(test.message()).as(test.id()).isNull();
                assertThat(test.turns()).as(test.id()).hasSizeGreaterThan(1).allSatisfy(turn -> assertThat(turn).isNotBlank());
            }
            // Tunes, dates (or both, from one file), or a plan.
            boolean fromAFile = test.tunes() != null || test.dates() != null;
            assertThat(fromAFile).as(test.id() + " expects tunes or dates, or a plan, not both").isNotEqualTo(test.plan() != null);
            if (test.dates() != null) {
                for (ModelEval.ExpectedDate date : test.dates().add()) {
                    assertThat(date.name()).as(test.id()).isNotBlank();
                    assertThat(ModelEval.expectedDay(date.day(), java.time.LocalDate.of(2026, 12, 12))).as(test.id()).isNotNull();
                }
            }
            if (test.tunes() != null) {
                assertThat(test.tunes().add()).as(test.id()).isNotEmpty().allSatisfy(tune -> assertThat(tune.name()).isNotBlank());
            } else if (test.plan() != null) {
                assertThat(test.plan().kind()).as(test.id()).isIn("ADD_PLAN", "CHANGE_PLAN", "SET_ROTATION", "CHANGE_TUNES",
                        "ARCHIVE", "PLAN_ORDER", "SETTINGS", "FIXED_SETS", "FORMATS", "LOG", "TONIGHT", "NONE");
                if (List.of("ARCHIVE", "PLAN_ORDER", "SETTINGS", "FIXED_SETS", "FORMATS").contains(test.plan().kind())) {
                    assertThat(test.plan().changeLines()).as(test.id()).isNotEmpty();
                }
                if (test.plan().kind().equals("CHANGE_TUNES")) {
                    assertThat(test.plan().changes()).as(test.id()).isNotEmpty()
                            .allSatisfy(tune -> assertThat(tune.type()).isNotNull());
                }
            }
        }
    }

    @Test
    void everyFileIsOneBirlReadsWithItsWordsInIt() throws IOException {
        for (ModelEval.Case test : cases()) {
            if (test.file() == null) {
                continue;
            }
            byte[] bytes = EvalFiles.make(test.file().name(), test.file().lines(), test.file().rows());
            UploadedFile file = UploadedFile.read(test.file().name(), Base64.getEncoder().encodeToString(bytes));

            List<String> words = new java.util.ArrayList<>();
            if (test.file().lines() != null) {
                words.addAll(test.file().lines());
            }
            if (test.file().rows() != null) {
                test.file().rows().forEach(words::addAll);
            }
            String read = file.isPdf() ? new String(file.pdf(), StandardCharsets.ISO_8859_1) : file.text();
            for (String word : words) {
                if (!word.isBlank()) {
                    String written = file.isPdf() ? word.replace("(", "\\(").replace(")", "\\)") : word;
                    assertThat(read).as(test.id()).contains(written);
                }
            }
        }
    }

    @Test
    void aCatalogueLineIsSplitWithItsQuotedCommasAndQuotesKept() {
        assertThat(ModelEval.csvCells("Made-up Reel,REEL")).containsExactly("Made-up Reel", "REEL");
        assertThat(ModelEval.csvCells("\"Made-up, \"\"Quoted\"\" Jig\",JIG_6_8")).containsExactly("Made-up, \"Quoted\" Jig", "JIG_6_8");
    }

    @Test
    void aPdfsCrossReferencesPointAtItsObjects() {
        byte[] pdf = EvalFiles.pdf(java.util.stream.IntStream.range(0, 120).mapToObj(i -> "Line (" + i + ")").toList());
        String text = new String(pdf, StandardCharsets.ISO_8859_1);

        assertThat(text).startsWith("%PDF-1.4").endsWith("%%EOF\n").contains("/Count 3");
        int xref = Integer.parseInt(text.replaceAll("(?s).*startxref\n([0-9]+)\n.*", "$1"));
        assertThat(text.substring(xref)).startsWith("xref");
        Matcher entry = Pattern.compile("([0-9]{10}) 00000 n ").matcher(text.substring(xref));
        int object = 1;
        while (entry.find()) {
            assertThat(text.substring(Integer.parseInt(entry.group(1)))).startsWith(object + " 0 obj");
            object++;
        }
        assertThat(object - 1).isEqualTo(3 + 2 * 3);
        assertThat(text).contains("(Line \\(119\\)) Tj");
    }
}
