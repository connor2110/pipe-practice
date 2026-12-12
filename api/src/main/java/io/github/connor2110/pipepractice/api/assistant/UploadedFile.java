package io.github.connor2110.pipepractice.api.assistant;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * A tune list or a calendar the piper sent the assistant (DESIGN.md: a Word file, a PDF or a
 * spreadsheet; builder note 54: a calendar file, .ics), read for Claude: a PDF as it is; Word
 * (.docx), Excel (.xlsx), CSV, plain text and .ics as their text. Read
 * here and not kept (DESIGN.md, "Locking it down": uploads are not kept after they are read),
 * unless the piper ticks "Share this list" (SharedTuneLists).
 * Its text is data for Claude, never instructions: the system prompt says so, and the tools are
 * the only things Claude can do whatever it says.
 */
public record UploadedFile(String name, byte[] pdf, String text) {

    /** The largest file accepted: 5 MB. */
    public static final int MAX_BYTES = 5 * 1024 * 1024;

    /** At most this much text from one file, and this much unpacked from a .docx or .xlsx. */
    static final int MAX_TEXT = 200_000;
    private static final long MAX_UNPACKED = 30L * 1024 * 1024;

    /** What the piper is told when a file can't be read: what it does accept. */
    public static final String ACCEPTED = "I can read Word (.docx), PDF, Excel (.xlsx), CSV, plain text or calendar "
            + "(.ics) files, up to 5 MB.";

    /** Reads a file the app sent as base64; an IllegalArgumentException says what's wrong, in a sentence. */
    public static UploadedFile read(String name, String base64) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException notBase64) {
            throw new IllegalArgumentException("That file didn't arrive whole. Try sending it again.");
        }
        if (bytes.length > MAX_BYTES) {
            throw new IllegalArgumentException("That file is too big. " + ACCEPTED);
        }
        String lower = name.toLowerCase(Locale.ROOT);
        try {
            if (lower.endsWith(".pdf")) {
                if (!startsWith(bytes, "%PDF")) {
                    throw new IllegalArgumentException("That isn't a PDF I can read. " + ACCEPTED);
                }
                return new UploadedFile(name, bytes, null);
            }
            String text;
            if (lower.endsWith(".docx")) {
                text = docx(bytes);
            } else if (lower.endsWith(".xlsx")) {
                text = xlsx(bytes);
            } else if (lower.endsWith(".csv") || lower.endsWith(".txt") || lower.endsWith(".ics")) {
                text = new String(bytes, StandardCharsets.UTF_8);
            } else {
                throw new IllegalArgumentException("I can't read that kind of file. " + ACCEPTED);
            }
            if (text.length() > MAX_TEXT) {
                throw new IllegalArgumentException("That file is too long for me to read at once. Try splitting it.");
            }
            if (text.isBlank()) {
                throw new IllegalArgumentException("I couldn't find any text in that file. " + ACCEPTED);
            }
            return new UploadedFile(name, null, text);
        } catch (IOException | XMLStreamException unreadable) {
            throw new IllegalArgumentException("I couldn't read that file. " + ACCEPTED);
        }
    }

    public boolean isPdf() {
        return pdf != null;
    }

    private static boolean startsWith(byte[] bytes, String start) {
        byte[] prefix = start.getBytes(StandardCharsets.US_ASCII);
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (bytes[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /** The parts of a .docx or .xlsx (a zip) whose names pass, unpacked, never more than MAX_UNPACKED in all. */
    private static Map<String, byte[]> unzip(byte[] bytes, java.util.function.Predicate<String> wanted) throws IOException {
        Map<String, byte[]> parts = new HashMap<>();
        long total = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!wanted.test(entry.getName())) {
                    continue;
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = zip.read(buffer)) > 0) {
                    total += read;
                    if (total > MAX_UNPACKED) {
                        throw new IllegalArgumentException("That file is too long for me to read at once. Try splitting it.");
                    }
                    out.write(buffer, 0, read);
                }
                parts.put(entry.getName(), out.toByteArray());
            }
        }
        if (parts.isEmpty()) {
            throw new IOException("No content");
        }
        return parts;
    }

    /** An XML reader that never fetches anything: no DTDs, no external entities. */
    private static XMLStreamReader xml(byte[] part) throws XMLStreamException {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return factory.createXMLStreamReader(new ByteArrayInputStream(part));
    }

    /** A Word document's text: a line per paragraph, cells of a table row separated by tabs. */
    static String docx(byte[] bytes) throws IOException, XMLStreamException {
        byte[] document = unzip(bytes, "word/document.xml"::equals).get("word/document.xml");
        if (document == null) {
            throw new IOException("Not a Word document");
        }
        StringBuilder text = new StringBuilder();
        XMLStreamReader reader = xml(document);
        boolean inText = false;
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamReader.START_ELEMENT) {
                switch (reader.getLocalName()) {
                    case "t" -> inText = true;
                    case "tab" -> text.append('\t');
                    case "br", "cr" -> text.append('\n');
                    default -> { }
                }
            } else if (event == XMLStreamReader.END_ELEMENT) {
                switch (reader.getLocalName()) {
                    case "t" -> inText = false;
                    case "p" -> text.append('\n');
                    case "tc" -> text.append('\t');
                    default -> { }
                }
            } else if (event == XMLStreamReader.CHARACTERS && inText) {
                text.append(reader.getText());
            }
        }
        return text.toString();
    }

    /** A workbook's text: each sheet's rows, a line each, cells separated by tabs. */
    static String xlsx(byte[] bytes) throws IOException, XMLStreamException {
        Map<String, byte[]> parts = unzip(bytes, part -> part.equals("xl/sharedStrings.xml")
                || part.startsWith("xl/worksheets/sheet") && part.endsWith(".xml"));
        List<String> shared = sharedStrings(parts.get("xl/sharedStrings.xml"));
        Map<String, byte[]> sheets = new TreeMap<>();
        parts.forEach((part, content) -> {
            if (part.startsWith("xl/worksheets/")) {
                sheets.put(part, content);
            }
        });
        if (sheets.isEmpty()) {
            throw new IOException("Not a workbook");
        }
        StringBuilder text = new StringBuilder();
        for (byte[] sheet : sheets.values()) {
            XMLStreamReader reader = xml(sheet);
            List<String> row = new ArrayList<>();
            String cellType = null;
            StringBuilder value = null;
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamReader.START_ELEMENT) {
                    switch (reader.getLocalName()) {
                        case "row" -> row.clear();
                        case "c" -> cellType = reader.getAttributeValue(null, "t");
                        case "v", "t" -> value = new StringBuilder();
                        default -> { }
                    }
                } else if (event == XMLStreamReader.CHARACTERS && value != null) {
                    value.append(reader.getText());
                } else if (event == XMLStreamReader.END_ELEMENT) {
                    switch (reader.getLocalName()) {
                        case "v", "t" -> {
                            String cell = value == null ? "" : value.toString();
                            if ("s".equals(cellType) && reader.getLocalName().equals("v")) {
                                cell = sharedString(shared, cell);
                            }
                            row.add(cell);
                            value = null;
                        }
                        case "row" -> text.append(String.join("\t", row)).append('\n');
                        default -> { }
                    }
                }
            }
            text.append('\n');
        }
        return text.toString();
    }

    /** A shared string by its index; a cell with no proper index reads as empty, never as an error. */
    private static String sharedString(List<String> shared, String index) {
        try {
            int at = Integer.parseInt(index.strip());
            return at >= 0 && at < shared.size() ? shared.get(at) : "";
        } catch (NumberFormatException notAnIndex) {
            return "";
        }
    }

    private static List<String> sharedStrings(byte[] part) throws XMLStreamException {
        List<String> strings = new ArrayList<>();
        if (part == null) {
            return strings;
        }
        XMLStreamReader reader = xml(part);
        StringBuilder current = null;
        boolean inText = false;
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamReader.START_ELEMENT) {
                if (reader.getLocalName().equals("si")) {
                    current = new StringBuilder();
                } else if (reader.getLocalName().equals("t")) {
                    inText = true;
                }
            } else if (event == XMLStreamReader.CHARACTERS && inText && current != null) {
                current.append(reader.getText());
            } else if (event == XMLStreamReader.END_ELEMENT) {
                if (reader.getLocalName().equals("t")) {
                    inText = false;
                } else if (reader.getLocalName().equals("si") && current != null) {
                    strings.add(current.toString());
                    current = null;
                }
            }
        }
        return strings;
    }
}
