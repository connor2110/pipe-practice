package io.github.connor2110.pipepractice.api;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The model test's files, made from the lines or rows a case gives, in the formats a piper would
 * send: Word, Excel, PDF, CSV and plain text. They're made when the test runs, so the repo holds
 * only the words, which are made up.
 */
final class EvalFiles {

    private EvalFiles() {
    }

    /** A file of this name, its format taken from the extension. Rows are cells; lines are one cell each. */
    static byte[] make(String name, List<String> lines, List<List<String>> rows) {
        List<List<String>> table = rows != null ? rows : lines.stream().map(List::of).toList();
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT);
        return switch (extension) {
            case "docx" -> docx(lines, rows);
            case "xlsx" -> xlsx(table);
            case "pdf" -> pdf(table.stream().map(row -> String.join("    ", row)).toList());
            case "csv" -> text(table.stream().map(EvalFiles::csvRow).toList());
            case "txt" -> text(table.stream().map(row -> String.join("\t", row)).toList());
            // A calendar file (builder note 54): its lines as they are.
            case "ics" -> text(lines);
            default -> throw new IllegalArgumentException("No maker for " + name);
        };
    }

    private static byte[] text(List<String> lines) {
        return (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    private static String csvRow(List<String> row) {
        return String.join(",", row.stream()
                .map(cell -> cell.contains(",") || cell.contains("\"") ? "\"" + cell.replace("\"", "\"\"") + "\"" : cell)
                .toList());
    }

    private static String xml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    /** Lines become paragraphs; rows, if given, a table after them. */
    private static byte[] docx(List<String> lines, List<List<String>> rows) {
        StringBuilder body = new StringBuilder();
        for (String line : lines == null ? List.<String>of() : lines) {
            body.append("<w:p><w:r><w:t xml:space=\"preserve\">").append(xml(line)).append("</w:t></w:r></w:p>");
        }
        if (rows != null) {
            body.append("<w:tbl>");
            for (List<String> row : rows) {
                body.append("<w:tr>");
                for (String cell : row) {
                    body.append("<w:tc><w:p><w:r><w:t xml:space=\"preserve\">").append(xml(cell))
                            .append("</w:t></w:r></w:p></w:tc>");
                }
                body.append("</w:tr>");
            }
            body.append("</w:tbl>");
        }
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("[Content_Types].xml", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                <Default Extension="xml" ContentType="application/xml"/>
                <Override PartName="/word/document.xml" \
                ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                </Types>""");
        parts.put("word/document.xml", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>%s</w:body></w:document>"""
                .formatted(body));
        return zip(parts);
    }

    /** Rows as Excel writes them: text in the shared strings, a blank cell left out. */
    private static byte[] xlsx(List<List<String>> rows) {
        List<String> shared = new ArrayList<>();
        StringBuilder sheet = new StringBuilder();
        for (int r = 0; r < rows.size(); r++) {
            sheet.append("<row r=\"").append(r + 1).append("\">");
            List<String> row = rows.get(r);
            for (int c = 0; c < row.size(); c++) {
                String cell = row.get(c);
                if (cell.isEmpty()) {
                    continue;
                }
                String ref = (char) ('A' + c) + String.valueOf(r + 1);
                if (cell.matches("-?[0-9]+(\\.[0-9]+)?")) {
                    sheet.append("<c r=\"").append(ref).append("\"><v>").append(cell).append("</v></c>");
                } else {
                    int index = shared.indexOf(cell);
                    if (index < 0) {
                        shared.add(cell);
                        index = shared.size() - 1;
                    }
                    sheet.append("<c r=\"").append(ref).append("\" t=\"s\"><v>").append(index).append("</v></c>");
                }
            }
            sheet.append("</row>");
        }
        StringBuilder strings = new StringBuilder();
        shared.forEach(text -> strings.append("<si><t xml:space=\"preserve\">").append(xml(text)).append("</t></si>"));
        String main = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("[Content_Types].xml", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                <Default Extension="xml" ContentType="application/xml"/>
                </Types>""");
        parts.put("xl/sharedStrings.xml", "<sst xmlns=\"" + main + "\">" + strings + "</sst>");
        parts.put("xl/worksheets/sheet1.xml", "<worksheet xmlns=\"" + main + "\"><sheetData>" + sheet + "</sheetData></worksheet>");
        return zip(parts);
    }

    private static byte[] zip(Map<String, String> parts) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, String> part : parts.entrySet()) {
                zip.putNextEntry(new ZipEntry(part.getKey()));
                zip.write(part.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    /** A plain PDF: Helvetica, 11 point, 50 lines to an A4 page. Latin-1 text only. */
    static byte[] pdf(List<String> lines) {
        List<List<String>> pages = new ArrayList<>();
        for (int i = 0; i < Math.max(lines.size(), 1); i += 50) {
            pages.add(lines.subList(Math.min(i, lines.size()), Math.min(i + 50, lines.size())));
        }
        List<String> objects = new ArrayList<>();
        StringBuilder kids = new StringBuilder();
        for (int p = 0; p < pages.size(); p++) {
            kids.append(4 + 2 * p).append(" 0 R ");
        }
        objects.add("<< /Type /Catalog /Pages 2 0 R >>");
        objects.add("<< /Type /Pages /Kids [" + kids + "] /Count " + pages.size() + " >>");
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>");
        for (int p = 0; p < pages.size(); p++) {
            StringBuilder text = new StringBuilder("BT /F1 11 Tf 14 TL 56 790 Td\n");
            for (String line : pages.get(p)) {
                text.append('(').append(line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)"))
                        .append(") Tj T*\n");
            }
            text.append("ET");
            objects.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 3 0 R >> >> "
                    + "/Contents " + (5 + 2 * p) + " 0 R >>");
            objects.add("<< /Length " + text.toString().getBytes(StandardCharsets.ISO_8859_1).length + " >>\nstream\n"
                    + text + "\nendstream");
        }
        StringBuilder pdf = new StringBuilder("%PDF-1.4\n");
        List<Integer> offsets = new ArrayList<>();
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(pdf.toString().getBytes(StandardCharsets.ISO_8859_1).length);
            pdf.append(i + 1).append(" 0 obj\n").append(objects.get(i)).append("\nendobj\n");
        }
        int xref = pdf.toString().getBytes(StandardCharsets.ISO_8859_1).length;
        pdf.append("xref\n0 ").append(objects.size() + 1).append("\n0000000000 65535 f \n");
        offsets.forEach(offset -> pdf.append(String.format("%010d 00000 n \n", offset)));
        pdf.append("trailer\n<< /Size ").append(objects.size() + 1).append(" /Root 1 0 R >>\nstartxref\n")
                .append(xref).append("\n%%EOF\n");
        return pdf.toString().getBytes(StandardCharsets.ISO_8859_1);
    }
}
