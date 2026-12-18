package com.campusmate.importer;

import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

/** Reads a CSV file or every sheet of an .xlsx file into rows keyed by canonical column name. */
public final class TableReader {

    public static final int MAX_ROWS = 2000;
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_SHEETS = 8;

    static {
        // Zip-bomb guards for .xlsx: refuse very compressed entries and very large uncompressed parts.
        org.apache.poi.openxml4j.util.ZipSecureFile.setMinInflateRatio(0.01);
        org.apache.poi.openxml4j.util.ZipSecureFile.setMaxEntrySize(30L * 1024 * 1024);
        org.apache.poi.util.IOUtils.setByteArrayMaxOverride(30 * 1024 * 1024);
    }

    /** One table: a CSV file or one Excel sheet. {@code rows} keep their 1-based line number (header = 1). */
    public record Table(String name, Set<String> headers, List<Table.Row> rows) {
        public record Row(int line, Map<String, String> values) {
            public String get(String column) {
                String v = values.get(column);
                return v == null ? "" : v.trim();
            }
        }
    }

    private TableReader() {
    }

    public static List<Table> read(String fileName, byte[] bytes) {
        String lower = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        if (bytes.length > MAX_BYTES) {
            throw new CampusMateException(ErrorCode.FILE_TOO_LARGE, "File is larger than 2 MB.");
        }
        if (lower.endsWith(".csv")) {
            for (byte b : bytes) {
                if (b == 0) {
                    throw new CampusMateException(ErrorCode.UNSUPPORTED_FILE, fileName + " is not a text CSV file.");
                }
            }
            return List.of(readCsv(fileName, bytes));
        }
        if (lower.endsWith(".xlsx")) {
            // An .xlsx is a zip file: it must start with "PK\x03\x04".
            if (bytes.length < 4 || bytes[0] != 0x50 || bytes[1] != 0x4B || bytes[2] != 3 || bytes[3] != 4) {
                throw new CampusMateException(ErrorCode.UNSUPPORTED_FILE, fileName + " is not a real .xlsx file.");
            }
            return readXlsx(bytes);
        }
        throw new CampusMateException(ErrorCode.UNSUPPORTED_FILE, "Use a .csv or .xlsx file (" + fileName + ").");
    }

    static Table readCsv(String fileName, byte[] bytes) {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader().setSkipHeaderRecord(true).setIgnoreEmptyLines(true).setTrim(true)
                .setAllowMissingColumnNames(true).get();
        try (Reader in = new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8);
             CSVParser parser = format.parse(in)) {
            List<String> rawHeaders = parser.getHeaderNames();
            Set<String> headers = new LinkedHashSet<>();
            rawHeaders.forEach(h -> headers.add(ColumnAliases.canonical(h)));
            List<Table.Row> rows = new ArrayList<>();
            for (CSVRecord r : parser) {
                if (rows.size() >= MAX_ROWS) {
                    throw new CampusMateException(ErrorCode.IMPORT_INVALID, "A file can have at most " + MAX_ROWS + " rows.");
                }
                Map<String, String> values = new LinkedHashMap<>();
                for (int i = 0; i < rawHeaders.size() && i < r.size(); i++) {
                    values.putIfAbsent(ColumnAliases.canonical(rawHeaders.get(i)), r.get(i));
                }
                if (values.values().stream().allMatch(v -> v == null || v.isBlank())) {
                    continue;
                }
                rows.add(new Table.Row((int) r.getRecordNumber() + 1, values));
            }
            return new Table(fileName, headers, rows);
        } catch (IOException | IllegalArgumentException | IllegalStateException e) {
            throw new CampusMateException(ErrorCode.IMPORT_INVALID, "Could not read " + fileName + " as CSV. Check it has a header row.");
        }
    }

    static List<Table> readXlsx(byte[] bytes) {
        DataFormatter fmt = new DataFormatter(Locale.ROOT);
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            if (wb.getNumberOfSheets() > MAX_SHEETS) {
                throw new CampusMateException(ErrorCode.IMPORT_INVALID, "A workbook can have at most " + MAX_SHEETS + " sheets.");
            }
            List<Table> tables = new ArrayList<>();
            for (Sheet sheet : wb) {
                if (sheet.getLastRowNum() > MAX_ROWS + 50) {
                    throw new CampusMateException(ErrorCode.IMPORT_INVALID, "A sheet can have at most " + MAX_ROWS + " rows.");
                }
                org.apache.poi.ss.usermodel.Row head = sheet.getRow(sheet.getFirstRowNum());
                if (head == null) {
                    continue;
                }
                List<String> cols = new ArrayList<>();
                for (Cell c : head) {
                    while (cols.size() < c.getColumnIndex()) {
                        cols.add("");
                    }
                    cols.add(ColumnAliases.canonical(cellText(c, fmt)));
                }
                List<Table.Row> rows = new ArrayList<>();
                for (int i = head.getRowNum() + 1; i <= sheet.getLastRowNum(); i++) {
                    Row r = sheet.getRow(i);
                    if (r == null) {
                        continue;
                    }
                    if (rows.size() >= MAX_ROWS) {
                        throw new CampusMateException(ErrorCode.IMPORT_INVALID, "A sheet can have at most " + MAX_ROWS + " rows.");
                    }
                    Map<String, String> values = new LinkedHashMap<>();
                    for (int j = 0; j < cols.size(); j++) {
                        if (!cols.get(j).isEmpty()) {
                            values.putIfAbsent(cols.get(j), cellText(r.getCell(j), fmt));
                        }
                    }
                    if (values.values().stream().allMatch(String::isBlank)) {
                        continue;
                    }
                    rows.add(new Table.Row(i + 1, values));
                }
                Set<String> headers = new LinkedHashSet<>(cols);
                headers.remove("");
                tables.add(new Table(sheet.getSheetName(), headers, rows));
            }
            return tables;
        } catch (IOException | RuntimeException e) {
            if (e instanceof CampusMateException ce) {
                throw ce;
            }
            throw new CampusMateException(ErrorCode.IMPORT_INVALID, "Could not read the Excel file. Save it as .xlsx and try again.");
        }
    }

    /** Dates become YYYY-MM-DD and times HH:mm, whatever the cell's display format. */
    static String cellText(Cell c, DataFormatter fmt) {
        if (c == null) {
            return "";
        }
        CellType type = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        if (type == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
            double v = c.getNumericCellValue();
            LocalDateTime dt = c.getLocalDateTimeCellValue();
            return v < 1 ? dt.format(DateTimeFormatter.ofPattern("HH:mm")) : dt.toLocalDate().toString();
        }
        if (type == CellType.NUMERIC) {
            double v = c.getNumericCellValue();
            return v == Math.rint(v) ? Long.toString((long) v) : Double.toString(v);
        }
        return fmt.formatCellValue(c).trim();
    }
}
