package io.github.connor2110.pipepractice.api.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

/** Reading a tune list the piper sent: made-up files, built here. */
class UploadedFileTest {

    private static String zip(Map<String, String> parts) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (var part : parts.entrySet()) {
                zip.putNextEntry(new ZipEntry(part.getKey()));
                zip.write(part.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    private static String base64(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void aWordDocumentIsReadAsLinesWithTableCellsApart() throws IOException {
        String document = """
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>
                <w:p><w:r><w:t>Reels</w:t></w:r></w:p>
                <w:p><w:r><w:t>Made-up Reel</w:t></w:r><w:r><w:tab/><w:t>4 parts</w:t></w:r></w:p>
                <w:tbl><w:tr><w:tc><w:p><w:r><w:t>Made-up Jig</w:t></w:r></w:p></w:tc>
                <w:tc><w:p><w:r><w:t>Jig</w:t></w:r></w:p></w:tc></w:tr></w:tbl>
                </w:body></w:document>
                """;

        UploadedFile file = UploadedFile.read("Tunes.docx", zip(Map.of("word/document.xml", document)));

        assertThat(file.isPdf()).isFalse();
        assertThat(file.text()).contains("Reels\n", "Made-up Reel\t4 parts\n", "Made-up Jig\n", "Jig\n");
    }

    @Test
    void aSpreadsheetIsReadRowByRowWithSharedStrings() throws IOException {
        String shared = """
                <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                <si><t>Name</t></si><si><t>Type</t></si><si><t>Made-up March</t></si><si><r><t>2/4 </t></r><r><t>march</t></r></si>
                </sst>""";
        String sheet = """
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>
                <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
                <row r="2"><c r="A2" t="s"><v>2</v></c><c r="B2" t="s"><v>3</v></c><c r="C2"><v>4</v></c></row>
                <row r="3"><c r="A3" t="inlineStr"><is><t>Made-up Strathspey</t></is></c></row>
                </sheetData></worksheet>""";

        UploadedFile file = UploadedFile.read("tunes.xlsx",
                zip(Map.of("xl/sharedStrings.xml", shared, "xl/worksheets/sheet1.xml", sheet)));

        assertThat(file.text()).contains("Name\tType\n", "Made-up March\t2/4 march\t4\n", "Made-up Strathspey\n");
    }

    @Test
    void aSharedStringCellWithoutAProperIndexReadsAsEmpty() throws IOException {
        String shared = "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><si><t>Made-up Reel</t></si></sst>";
        String sheet = """
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>
                <row r="1"><c r="A1" t="s"><v>not a number</v></c><c r="B1" t="s"><v>7</v></c><c r="C1" t="s"><v>0</v></c></row>
                </sheetData></worksheet>""";

        UploadedFile file = UploadedFile.read("tunes.xlsx",
                zip(Map.of("xl/sharedStrings.xml", shared, "xl/worksheets/sheet1.xml", sheet)));

        assertThat(file.text()).startsWith("\t\tMade-up Reel\n");
    }

    @Test
    void aPdfGoesAsItIsAndPlainTextAsText() {
        UploadedFile pdf = UploadedFile.read("tunes.PDF", base64("%PDF-1.7 made up"));
        assertThat(pdf.isPdf()).isTrue();
        assertThat(UploadedFile.read("tunes.txt", base64("Made-up Reel\nMade-up Jig")).text()).isEqualTo("Made-up Reel\nMade-up Jig");
    }

    @Test
    void anythingElseSaysWhatItDoesAccept() {
        assertThatIllegalArgumentException().isThrownBy(() -> UploadedFile.read("tunes.doc", base64("old Word")))
                .withMessage("I can't read that kind of file. " + UploadedFile.ACCEPTED);
        assertThatIllegalArgumentException().isThrownBy(() -> UploadedFile.read("tunes.pdf", base64("not a pdf")))
                .withMessageStartingWith("That isn't a PDF I can read.");
        assertThatIllegalArgumentException().isThrownBy(() -> UploadedFile.read("tunes.docx", base64("not a zip")))
                .withMessageStartingWith("I couldn't read that file.");
        assertThatIllegalArgumentException().isThrownBy(() -> UploadedFile.read("tunes.txt", "%%%"))
                .withMessage("That file didn't arrive whole. Try sending it again.");
        byte[] big = new byte[UploadedFile.MAX_BYTES + 1];
        assertThatIllegalArgumentException()
                .isThrownBy(() -> UploadedFile.read("tunes.txt", Base64.getEncoder().encodeToString(big)))
                .withMessageStartingWith("That file is too big.");
    }

    @Test
    void aDocumentCannotMakeTheReaderFetchAnything() throws IOException {
        // An external entity pointing at a local file: refused, never read.
        String document = """
                <?xml version="1.0"?>
                <!DOCTYPE d [<!ENTITY secret SYSTEM "file:///etc/passwd">]>
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>
                <w:p><w:r><w:t>&secret;</w:t></w:r></w:p></w:body></w:document>
                """;

        assertThatIllegalArgumentException()
                .isThrownBy(() -> UploadedFile.read("tunes.docx", zip(Map.of("word/document.xml", document))))
                .withMessageStartingWith("I couldn't read that file.");
    }
}
