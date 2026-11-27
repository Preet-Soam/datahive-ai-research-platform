package org.datahive.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Detects common tabular file formats and normalizes them to the CSV training format. */
public final class TabularDataIngestor {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final long MAX_ROWS = CsvProfiler.MAX_ROWS;
    private static final int MAX_COLUMNS = CsvProfiler.MAX_COLUMNS;

    public String normalize(Path input, Path normalizedCsv, String originalFilename) throws IOException {
        Format format = detect(input, originalFilename);
        switch (format.name()) {
            case "CSV" -> Files.copy(input, normalizedCsv, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            case "TSV" -> write(normalizedCsv, new CsvProfiler().readTable(input, '\t'));
            case "JSON", "JSONL" -> write(normalizedCsv, readJson(input, "JSONL".equals(format.name())));
            case "XLS", "XLSX" -> write(normalizedCsv, readWorkbook(input));
            default -> throw new IOException("This data format is not supported. Use CSV, TSV, JSON, JSONL, XLS, or XLSX.");
        }
        return format.name();
    }

    public String detectFormat(Path input, String originalFilename) throws IOException {
        return detect(input, originalFilename).name();
    }

    private static Format detect(Path input, String filename) throws IOException {
        byte[] signature = new byte[8];
        int read;
        try (InputStream stream = Files.newInputStream(input)) { read = stream.read(signature); }
        String lower = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (read >= 4 && signature[0] == 'P' && signature[1] == 'K') return new Format("XLSX", ',');
        if (read >= 8 && (signature[0] & 0xff) == 0xd0 && (signature[1] & 0xff) == 0xcf &&
                (signature[2] & 0xff) == 0x11 && (signature[3] & 0xff) == 0xe0) return new Format("XLS", ',');
        if (lower.endsWith(".xlsx") || lower.endsWith(".xls")) {
            throw new IOException("The Excel file signature is invalid or the workbook is damaged.");
        }

        String firstLine = firstNonEmptyLine(input);
        if (firstLine.isBlank()) throw new IOException("The uploaded data file is empty.");
        String trimmed = firstLine.stripLeading();
        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            if (isJsonLines(input)) return new Format("JSONL", ',');
            try {
                JsonNode root = JSON.readTree(input.toFile());
                if (isJsonRecords(root)) return new Format("JSON", ',');
            } catch (IOException ignored) {
                // A line-delimited JSON file is not a single JSON document.
            }
            throw new IOException("JSON data must be an array of objects, an object containing rows/data/items, or JSON Lines.");
        }

        int tabs = countDelimiterOutsideQuotes(firstLine, '\t');
        int commas = countDelimiterOutsideQuotes(firstLine, ',');
        if (tabs > commas || lower.endsWith(".tsv") || lower.endsWith(".tab")) return new Format("TSV", '\t');
        if (commas > 0 || lower.endsWith(".csv")) return new Format("CSV", ',');
        throw new IOException("We could not identify this file. Upload CSV, TSV, JSON, JSONL, XLS, or XLSX.");
    }

    private static String firstNonEmptyLine(Path path) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) if (!line.isBlank()) return line;
        }
        return "";
    }

    private static int countDelimiterOutsideQuotes(String line, char delimiter) {
        boolean quoted = false;
        int count = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') i++;
                else quoted = !quoted;
            } else if (c == delimiter && !quoted) count++;
        }
        return count;
    }

    private static boolean isJsonRecords(JsonNode root) {
        if (root == null) return false;
        if (root.isArray()) return root.isEmpty() || root.get(0).isObject();
        if (root.isObject()) {
            if (root.size() == 0) return true;
            for (String key : List.of("rows", "data", "records", "items")) {
                JsonNode records = root.get(key);
                if (records != null && records.isArray() && (records.isEmpty() || records.get(0).isObject())) return true;
            }
            return true;
        }
        return false;
    }

    private static boolean isJsonLines(Path path) throws IOException {
        int records = 0;
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                JsonNode row;
                try { row = JSON.readTree(line); }
                catch (IOException exception) { return false; }
                if (row == null || !row.isObject()) return false;
                records++;
            }
        }
        return records > 1;
    }

    private static CsvProfiler.Table readJson(Path path, boolean jsonLines) throws IOException {
        List<JsonNode> objects = new ArrayList<>();
        if (jsonLines) {
            try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.isBlank()) objects.add(JSON.readTree(line));
                    if (objects.size() > MAX_ROWS) throw new IOException("This workspace supports up to " + MAX_ROWS + " data rows per upload.");
                }
            }
        } else {
            JsonNode root = JSON.readTree(path.toFile());
            JsonNode records = root;
            if (root != null && root.isObject()) {
                for (String key : List.of("rows", "data", "records", "items")) {
                    if (root.has(key) && root.get(key).isArray()) { records = root.get(key); break; }
                }
            }
            if (records.isArray()) records.forEach(objects::add);
            else if (records.isObject()) objects.add(records);
            else throw new IOException("JSON must contain tabular objects.");
        }
        if (objects.isEmpty()) throw new IOException("The JSON file contains no records.");
        Set<String> fields = new LinkedHashSet<>();
        for (JsonNode object : objects) {
            if (!object.isObject()) throw new IOException("Every JSON record must be an object with named fields.");
            Iterator<String> names = object.fieldNames();
            while (names.hasNext()) fields.add(names.next());
        }
        if (fields.size() > MAX_COLUMNS) throw new IOException("This workspace supports up to " + MAX_COLUMNS + " columns per upload.");
        List<String> headers = List.copyOf(fields);
        List<List<String>> rows = new ArrayList<>(objects.size());
        for (JsonNode object : objects) {
            List<String> row = new ArrayList<>(headers.size());
            for (String header : headers) row.add(jsonValue(object.get(header)));
            rows.add(List.copyOf(row));
        }
        return new CsvProfiler.Table(headers, rows);
    }

    private static String jsonValue(JsonNode value) {
        if (value == null || value.isNull()) return "";
        if (value.isTextual()) return value.textValue();
        return value.isContainerNode() ? value.toString() : value.asText();
    }

    private static CsvProfiler.Table readWorkbook(Path path) throws IOException {
        try (InputStream input = Files.newInputStream(path); Workbook workbook = WorkbookFactory.create(input)) {
            if (workbook.getNumberOfSheets() == 0) throw new IOException("The Excel workbook has no worksheets.");
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            var evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            Row headerRow = sheet.getRow(sheet.getFirstRowNum());
            if (headerRow == null) throw new IOException("The first Excel worksheet has no header row.");
            int width = Math.min(MAX_COLUMNS + 1, headerRow.getLastCellNum());
            if (width < 1 || width > MAX_COLUMNS) throw new IOException("This workspace supports up to " + MAX_COLUMNS + " columns per upload.");
            List<String> headers = new ArrayList<>(width);
            for (int column = 0; column < width; column++) {
                String value = formatter.formatCellValue(headerRow.getCell(column, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL), evaluator).trim();
                headers.add(value);
            }
            List<List<String>> rows = new ArrayList<>();
            for (int rowIndex = headerRow.getRowNum() + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row source = sheet.getRow(rowIndex);
                if (source == null) continue;
                List<String> row = new ArrayList<>(width);
                boolean hasValue = false;
                for (int column = 0; column < width; column++) {
                    String value = formatter.formatCellValue(source.getCell(column, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL), evaluator).trim();
                    row.add(value);
                    hasValue |= !value.isEmpty();
                }
                if (!hasValue) continue;
                rows.add(List.copyOf(row));
                if (rows.size() > MAX_ROWS) throw new IOException("This workspace supports up to " + MAX_ROWS + " data rows per upload.");
            }
            return new CsvProfiler.Table(List.copyOf(headers), List.copyOf(rows));
        }
    }

    private static void write(Path path, CsvProfiler.Table table) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            writeRow(writer, table.headers());
            for (List<String> row : table.rows()) writeRow(writer, row);
        }
    }

    private static void writeRow(BufferedWriter writer, List<String> values) throws IOException {
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) writer.write(',');
            String value = values.get(index) == null ? "" : values.get(index);
            writer.write('"');
            writer.write(value.replace("\"", "\"\""));
            writer.write('"');
        }
        writer.newLine();
    }

    private record Format(String name, char delimiter) { }
}
