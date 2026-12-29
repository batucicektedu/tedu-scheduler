package com.teduscheduler.service;

import com.teduscheduler.dto.SectionCapacityImportResult;
import org.apache.poi.ss.usermodel.*;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Şube ve kapasite sütunlarını okur (Spring'siz). Dosyada kişisel veri olabilir:
 * başlık aramasından sonra başka hiçbir sütun okunmaz.
 */
public final class SectionCapacityParser {

    private static final String UNREADABLE = "Dosya okunamadı.";
    private static final String NO_CAPACITY = "Dosyada şube kapasitesi sütunu (SECT_CAP) bulunamadı.";
    private static final String NO_SECTION = "Dosyada şube sütunu (SECTION) bulunamadı.";
    private static final int HEADER_ROWS = 15;

    // öncelik sırasıyla
    private static final String[] SECTION_HEADERS = headers("SECTION", "SECTION CODE", "ŞUBE", "ŞUBE KODU");
    private static final String[] CAPACITY_HEADERS =
            headers("SECT CAP", "SECTION CAPACITY", "ŞUBE KAPASİTESİ", "KAPASİTE", "KONTENJAN");

    private static final Pattern SPACES = Pattern.compile("[\\s\\u00A0\\u2007\\u202F]+");
    private static final Pattern WHOLE = Pattern.compile("\\d+([.,]0{1,2})?");
    private static final Pattern SHORT_NUMBER = Pattern.compile("_(\\d)$");

    public static final class Parsed {
        /** Şubesi yazılı satır sayısı. */
        public int read;
        /** Geçerli kapasitesi olan şubeler; aynı şubede farklı değerlerin en küçüğü. */
        public final SortedMap<String, Integer> capacities = new TreeMap<>();
        /** Dosyada adı geçen bütün şubeler. */
        public final SortedSet<String> sections = new TreeSet<>();
        public final List<SectionCapacityImportResult.Skipped> skipped = new ArrayList<>();
        public final List<SectionCapacityImportResult.Duplicate> duplicates = new ArrayList<>();
    }

    private interface Grid {
        int rows();

        int columns(int row);

        String text(int row, int column);
    }

    private SectionCapacityParser() {
    }

    /** Dosyadaki ve veritabanındaki şube kodları aynı biçime getirilir. */
    public static String normalize(String code) {
        if (code == null) return "";
        String s = SPACES.matcher(code).replaceAll(" ").trim().toUpperCase(Locale.ROOT);
        return SHORT_NUMBER.matcher(s).replaceAll("_0$1");
    }

    public static Parsed parse(byte[] data) {
        Workbook workbook;
        try {
            workbook = WorkbookFactory.create(new ByteArrayInputStream(data));
        } catch (Exception e) {
            return parse(Collections.singletonList(tabText(data)));
        }
        try (Workbook wb = workbook) {
            List<Grid> grids = new ArrayList<>();
            for (int i = 0; i < wb.getNumberOfSheets(); i++) grids.add(grid(wb.getSheetAt(i)));
            return parse(grids);
        } catch (CoursePlanParser.InvalidFileException e) {
            throw e;
        } catch (Exception e) {
            throw new CoursePlanParser.InvalidFileException(UNREADABLE);
        }
    }

    private static Parsed parse(List<Grid> grids) {
        boolean anySection = false, anyCapacity = false;
        for (Grid grid : grids) {
            for (int r = 0; r < Math.min(HEADER_ROWS, grid.rows()); r++) {
                List<String> row = new ArrayList<>();
                for (int c = 0; c < grid.columns(r); c++) row.add(header(grid.text(r, c)));
                int section = find(row, SECTION_HEADERS);
                int capacity = find(row, CAPACITY_HEADERS);
                if (section >= 0 && capacity >= 0) return read(grid, r + 1, section, capacity);
                anySection |= section >= 0;
                anyCapacity |= capacity >= 0;
            }
        }
        throw new CoursePlanParser.InvalidFileException(anyCapacity && !anySection ? NO_SECTION : NO_CAPACITY);
    }

    private static Parsed read(Grid grid, int first, int sectionColumn, int capacityColumn) {
        Parsed result = new Parsed();
        SortedMap<String, SortedSet<Integer>> values = new TreeMap<>();
        for (int r = first; r < grid.rows(); r++) {
            String section = normalize(grid.text(r, sectionColumn));
            if (section.isEmpty()) continue;
            result.read++;
            result.sections.add(section);
            String text = SPACES.matcher(grid.text(r, capacityColumn)).replaceAll(" ").trim();
            String reason = null;
            if (text.isEmpty()) {
                reason = "boş";
            } else if (!WHOLE.matcher(text).matches()) {
                reason = "sayı değil";
            } else {
                BigDecimal number = new BigDecimal(text.replace(',', '.'));
                if (number.signum() == 0) reason = "sıfır";
                else if (number.compareTo(BigDecimal.valueOf(5000)) > 0) reason = "çok büyük";
                else values.computeIfAbsent(section, x -> new TreeSet<>()).add(number.intValue());
            }
            if (reason != null) {
                String shown = text.length() > 50 ? text.substring(0, 50) : text;
                result.skipped.add(new SectionCapacityImportResult.Skipped(section, shown, reason));
            }
        }
        for (Map.Entry<String, SortedSet<Integer>> e : values.entrySet()) {
            int used = e.getValue().first();
            result.capacities.put(e.getKey(), used);
            if (e.getValue().size() > 1) {
                result.duplicates.add(new SectionCapacityImportResult.Duplicate(e.getKey(),
                        new ArrayList<>(e.getValue()), used));
            }
        }
        result.skipped.sort((a, b) -> a.getSection().compareTo(b.getSection()));
        return result;
    }

    // büyük harf; boşluk ve alt çizgi aynı; İ ve I aynı
    private static String header(String text) {
        return SPACES.matcher(text.replace('_', ' ')).replaceAll(" ").trim()
                .toUpperCase(Locale.ROOT).replace('İ', 'I');
    }

    private static String[] headers(String... names) {
        String[] result = new String[names.length];
        for (int i = 0; i < names.length; i++) result[i] = names[i].replace('İ', 'I');
        return result;
    }

    private static int find(List<String> row, String[] names) {
        for (String name : names) {
            int at = row.indexOf(name);
            if (at >= 0) return at;
        }
        return -1;
    }

    private static Grid grid(Sheet sheet) {
        return new Grid() {
            public int rows() {
                return sheet.getLastRowNum() + 1;
            }

            public int columns(int row) {
                Row r = sheet.getRow(row);
                return r == null ? 0 : Math.max(0, r.getLastCellNum());
            }

            public String text(int row, int column) {
                Row r = sheet.getRow(row);
                return r == null ? "" : cellText(r.getCell(column));
            }
        };
    }

    private static String cellText(Cell cell) {
        if (cell == null) return "";
        CellType type = cell.getCellTypeEnum();
        if (type == CellType.FORMULA) type = cell.getCachedFormulaResultTypeEnum();
        switch (type) {
            case STRING:
                return cell.getRichStringCellValue().getString();
            case NUMERIC:
                return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            case ERROR:
                return "#HATA";
            default:
                return "";
        }
    }

    /** SAP dışa aktarımı: uzantısı .xls olan, sekmeyle ayrılmış windows-1254 metin. */
    private static Grid tabText(byte[] data) {
        boolean tab = false;
        for (byte b : data) {
            if (b == 0) throw new CoursePlanParser.InvalidFileException(UNREADABLE);
            tab |= b == '\t';
        }
        // zip ve eski Excel imzaları metin değildir
        if (!tab || data[0] == 'P' && data[1] == 'K' || (data[0] & 0xff) == 0xD0 && (data[1] & 0xff) == 0xCF) {
            throw new CoursePlanParser.InvalidFileException(UNREADABLE);
        }
        List<String[]> lines = new ArrayList<>();
        for (String line : new String(data, Charset.forName("windows-1254")).split("\r?\n")) {
            lines.add(line.split("\t", -1));
        }
        return new Grid() {
            public int rows() {
                return lines.size();
            }

            public int columns(int row) {
                return lines.get(row).length;
            }

            public String text(int row, int column) {
                return column < lines.get(row).length ? lines.get(row)[column] : "";
            }
        };
    }
}
