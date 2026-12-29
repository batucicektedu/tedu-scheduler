package com.teduscheduler.service;

import com.teduscheduler.dto.CoursePackageResponse;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ekrandaki sonucu Excel'e yazar. Gövde istemciden geldiği için null alanlara dayanıklıdır.
 * Hücreler yalnız metin veya sayıdır, formül yazılmaz.
 */
public final class CoursePackageExcel {

    private static final String PACKAGES_SHEET = "Paketler";
    private static final String USAGE_SHEET = "Şube kullanımı";
    private static final String WARNINGS_SHEET = "Uyarılar";

    private static final String[] DAY_KEYS = {"Mo", "Tu", "We", "Th", "Fr", "Sat", "Sun"};
    private static final String[] DAY_SHORT = {"Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz"};
    private static final String[] DAY_LONG =
            {"Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar"};

    private static final Pattern PROGRAM_CODE = Pattern.compile("\\(([\\p{Lu}0-9-]{2,10})\\)");

    private static final class Styles {
        final CellStyle header;
        final CellStyle title;
        final CellStyle grid;
        final CellStyle wrap;
        final CellStyle warning;

        Styles(Workbook wb) {
            Font bold = wb.createFont();
            bold.setBold(true);

            header = wb.createCellStyle();
            header.setFont(bold);
            header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            border(header);

            title = wb.createCellStyle();
            title.setFont(bold);

            grid = wb.createCellStyle();
            border(grid);
            grid.setWrapText(true);
            grid.setVerticalAlignment(VerticalAlignment.TOP);

            wrap = wb.createCellStyle();
            wrap.setWrapText(true);
            wrap.setVerticalAlignment(VerticalAlignment.TOP);

            warning = wb.createCellStyle();
            warning.setFillForegroundColor(IndexedColors.LIGHT_ORANGE.getIndex());
            warning.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }

        private static void border(CellStyle style) {
            style.setBorderTop(BorderStyle.THIN);
            style.setBorderBottom(BorderStyle.THIN);
            style.setBorderLeft(BorderStyle.THIN);
            style.setBorderRight(BorderStyle.THIN);
        }
    }

    private CoursePackageExcel() {
    }

    public static byte[] build(CoursePackageResponse response) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Styles styles = new Styles(wb);
            List<CoursePackageResponse.Group> groups = clean(response.getGroups());
            packages(wb, styles, groups, response.getMaxGapHours(), response.getMaxIdleHours());
            // "History" Excel'de ayrılmış addır
            List<String> names = new ArrayList<>(Arrays.asList(PACKAGES_SHEET, USAGE_SHEET, WARNINGS_SHEET, "History"));
            for (CoursePackageResponse.Group g : groups) {
                if (!clean(g.getPackages()).isEmpty()) grid(wb, styles, g, sheetName(label(g), names));
            }
            usage(wb, styles, clean(response.getSectionUsage()), response.isUseCapacities());
            warnings(wb, styles, groups);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static void packages(Workbook wb, Styles styles, List<CoursePackageResponse.Group> groups,
                                 Integer maxGap, Integer maxIdle) {
        // boşluk sütunları yalnız sınır verildiğinde eklenir
        boolean gaps = maxGap != null || maxIdle != null;
        boolean anyShared = false;
        for (CoursePackageResponse.Group g : groups) {
            for (CoursePackageResponse.Pack p : clean(g.getPackages())) anyShared |= p.getShared() != null;
        }
        List<String> headers = new ArrayList<>(Arrays.asList("Program", "Paket", "Öğrenci sayısı", "Ders kodu",
                "Ders adı", "Şube", "Gün ve saat", "Derslik", "Öğretim elemanı", "Not"));
        if (anyShared) headers.add("Aynı pakette");
        List<Integer> widths = new ArrayList<>(Arrays.asList(45, 8, 15, 14, 36, 16, 30, 16, 32, 45, 60));
        if (gaps) {
            headers.addAll(3, Arrays.asList("Boş saat", "En uzun boşluk (saat)"));
            widths.addAll(3, Arrays.asList(11, 23));
        }
        int shift = gaps ? 2 : 0;
        Sheet sheet = flatSheet(wb, styles, PACKAGES_SHEET, headers.toArray(new String[0]),
                widths.stream().mapToInt(Integer::intValue).toArray());
        int r = 1;
        for (CoursePackageResponse.Group g : groups) {
            for (CoursePackageResponse.Pack p : clean(g.getPackages())) {
                String note = note(p);
                String others = others(p, g.getKey());
                for (CoursePackageResponse.Section s : clean(p.getSections())) {
                    Row row = sheet.createRow(r++);
                    text(row, 0, label(g));
                    number(row, 1, p.getNo());
                    number(row, 2, p.getStudentCount());
                    if (gaps) {
                        limited(row, 3, p.getIdleHours(), maxIdle, styles);
                        if (p.getLongestGap() == null) text(row, 4, "");
                        else limited(row, 4, p.getLongestGap(), maxGap, styles);
                    }
                    text(row, shift + 3, s.getCourseCode());
                    text(row, shift + 4, s.getCourseName());
                    text(row, shift + 5, s.getSectionCode());
                    text(row, shift + 6,
                            s.isOutsideWindow() ? hours(s) + " (ders saatleri dışında)" : hours(s));
                    text(row, shift + 7, join(s.getRooms()));
                    text(row, shift + 8, join(s.getInstructors()));
                    text(row, shift + 9, note);
                    if (anyShared) text(row, shift + 10, others);
                }
            }
        }
        filter(sheet, r - 1, headers.size());
    }

    private static void grid(Workbook wb, Styles styles, CoursePackageResponse.Group g, String name) {
        Sheet sheet = wb.createSheet(name);
        int first = 24, last = 0, days = 5;
        for (CoursePackageResponse.Pack p : clean(g.getPackages())) {
            for (CoursePackageResponse.Section s : clean(p.getSections())) {
                for (CoursePackageResponse.Hour h : clean(s.getHours())) {
                    int d = Arrays.asList(DAY_KEYS).indexOf(h.getDay());
                    int start = Math.max(0, h.getStart());
                    int end = Math.min(24, h.getEnd());
                    if (d < 0 || start >= end) continue;
                    days = Math.max(days, d + 1);
                    first = Math.min(first, start);
                    last = Math.max(last, end);
                }
            }
        }
        // Cumartesi kullanılmadan yalnız Pazar varsa boş Cumartesi sütunu kalmasın
        List<Integer> columns = new ArrayList<>(Arrays.asList(0, 1, 2, 3, 4));
        for (int d = 5; d < days; d++) {
            if (uses(g, DAY_KEYS[d])) columns.add(d);
        }
        sheet.setColumnWidth(0, 14 * 256);
        for (int i = 0; i < columns.size(); i++) sheet.setColumnWidth(i + 1, 22 * 256);

        int r = 0;
        for (CoursePackageResponse.Pack p : clean(g.getPackages())) {
            Row title = sheet.createRow(r++);
            String shared = p.getShared() == null ? "" : " · ortak paket " + p.getShared().getNo();
            text(title, 0, "Paket " + p.getNo() + " · " + p.getStudentCount() + " öğrenci" + shared)
                    .setCellStyle(styles.title);
            Row header = sheet.createRow(r++);
            text(header, 0, "Saat").setCellStyle(styles.header);
            for (int i = 0; i < columns.size(); i++) {
                text(header, i + 1, DAY_LONG[columns.get(i)]).setCellStyle(styles.header);
            }
            for (int hour = first; hour < last; hour++) {
                Row row = sheet.createRow(r++);
                text(row, 0, two(hour) + ":00–" + two(hour) + ":50").setCellStyle(styles.grid);
                int lines = 2;
                for (int i = 0; i < columns.size(); i++) {
                    String value = cellText(p, DAY_KEYS[columns.get(i)], hour);
                    text(row, i + 1, value).setCellStyle(styles.grid);
                    lines = Math.max(lines, value.split("\n").length);
                }
                row.setHeightInPoints(Math.min(400, 15 * lines));
            }
            List<String> hourless = new ArrayList<>();
            for (CoursePackageResponse.Section s : clean(p.getSections())) {
                if (clean(s.getHours()).isEmpty()) hourless.add(value(s.getSectionCode()));
            }
            if (!hourless.isEmpty()) {
                text(sheet.createRow(r++), 0, "Saati belli değil: " + String.join(", ", hourless));
            }
            r++;
        }
        sheet.setFitToPage(true);
        PrintSetup print = sheet.getPrintSetup();
        print.setPaperSize(PrintSetup.A4_PAPERSIZE);
        print.setLandscape(true);
        print.setFitWidth((short) 1);
        print.setFitHeight((short) 0);
    }

    private static boolean uses(CoursePackageResponse.Group g, String day) {
        for (CoursePackageResponse.Pack p : clean(g.getPackages())) {
            for (CoursePackageResponse.Section s : clean(p.getSections())) {
                for (CoursePackageResponse.Hour h : clean(s.getHours())) {
                    if (day.equals(h.getDay())) return true;
                }
            }
        }
        return false;
    }

    private static String cellText(CoursePackageResponse.Pack p, String day, int hour) {
        List<String> entries = new ArrayList<>();
        for (CoursePackageResponse.Section s : clean(p.getSections())) {
            for (CoursePackageResponse.Hour h : clean(s.getHours())) {
                if (day.equals(h.getDay()) && h.getStart() <= hour && hour < h.getEnd()) {
                    String rooms = join(s.getRooms());
                    entries.add(rooms.isEmpty() ? value(s.getSectionCode()) : value(s.getSectionCode()) + "\n" + rooms);
                    break;
                }
            }
        }
        return String.join("\n", entries);
    }

    private static void usage(Workbook wb, Styles styles, List<CoursePackageResponse.CourseUsage> courses,
                              boolean capacities) {
        List<String> headers = new ArrayList<>(Arrays.asList("Ders kodu", "Ders adı", "Şube", "Paket sayısı",
                "Öğrenci sayısı", "Şube başına en çok"));
        if (capacities) headers.add(5, "Kapasite");
        Sheet sheet = flatSheet(wb, styles, USAGE_SHEET, headers.toArray(new String[0]),
                capacities ? new int[]{14, 40, 18, 15, 16, 12, 22} : new int[]{14, 40, 18, 15, 16, 22});
        int last = headers.size() - 1;
        int r = 1;
        for (CoursePackageResponse.CourseUsage c : courses) {
            for (CoursePackageResponse.SectionLoad s : clean(c.getSections())) {
                Row row = sheet.createRow(r++);
                text(row, 0, c.getCourseCode());
                text(row, 1, c.getCourseName());
                text(row, 2, s.getSectionCode());
                number(row, 3, s.getPackages());
                number(row, 4, s.getStudents());
                if (c.getCap() == null) text(row, last, "");
                else number(row, last, c.getCap());
                if (!capacities) continue;
                if (s.getCapacity() == null) text(row, 5, "");
                else number(row, 5, s.getCapacity());
                // elle sınır girilen derste kayıtlı kapasite geçerli değildir
                if (c.getCap() == null && s.getCapacity() != null && s.getStudents() > s.getCapacity()) {
                    row.getCell(4).setCellStyle(styles.warning);
                    row.getCell(5).setCellStyle(styles.warning);
                }
            }
        }
        filter(sheet, r - 1, headers.size());
    }

    private static void warnings(Workbook wb, Styles styles, List<CoursePackageResponse.Group> groups) {
        Sheet sheet = null;
        int r = 1;
        for (CoursePackageResponse.Group g : groups) {
            List<String> lines = clean(g.getMessages());
            lines.addAll(clean(g.getNotes()));
            for (String message : lines) {
                if (sheet == null) {
                    sheet = flatSheet(wb, styles, WARNINGS_SHEET, new String[]{"Program", "Uyarı"},
                            new int[]{45, 120});
                }
                Row row = sheet.createRow(r++);
                text(row, 0, label(g)).setCellStyle(styles.wrap);
                text(row, 1, message).setCellStyle(styles.wrap);
            }
        }
        if (sheet != null) filter(sheet, r - 1, 2);
    }

    // ---- yardımcılar ----

    private static Sheet flatSheet(Workbook wb, Styles styles, String name, String[] headers, int[] widths) {
        Sheet sheet = wb.createSheet(name);
        Row row = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            text(row, i, headers[i]).setCellStyle(styles.header);
            sheet.setColumnWidth(i, widths[i] * 256);
        }
        sheet.createFreezePane(0, 1);
        return sheet;
    }

    private static void filter(Sheet sheet, int lastRow, int columns) {
        sheet.setAutoFilter(new CellRangeAddress(0, lastRow, 0, columns - 1));
    }

    /** Program kodu varsa "CMPE · 2025 · 1. yarıyıl", yoksa etiket; 31 karakter ve benzersiz. */
    private static String sheetName(String label, List<String> used) {
        Matcher m = PROGRAM_CODE.matcher(label);
        String base = m.find() ? m.group(1) + label.substring(m.end()) : label;
        String safe = WorkbookUtil.createSafeSheetName(base.trim());
        String name = safe;
        for (int n = 2; taken(used, name); n++) {
            String suffix = " (" + n + ")";
            name = safe.substring(0, Math.min(safe.length(), 31 - suffix.length())) + suffix;
        }
        used.add(name);
        return name;
    }

    private static boolean taken(List<String> used, String name) {
        for (String other : used) {
            if (other.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private static <T> List<T> clean(List<T> list) {
        List<T> result = new ArrayList<>();
        if (list != null) {
            for (T item : list) {
                if (item != null) result.add(item);
            }
        }
        return result;
    }

    private static String value(String s) {
        return s == null ? "" : s;
    }

    private static String label(CoursePackageResponse.Group g) {
        String label = value(g.getLabel());
        return label.trim().isEmpty() ? value(g.getKey()) : label;
    }

    private static String join(List<String> values) {
        return String.join(", ", clean(values));
    }

    private static String two(int n) {
        return n < 10 ? "0" + n : String.valueOf(n);
    }

    private static String range(String day, int start, int end) {
        int d = Arrays.asList(DAY_KEYS).indexOf(day);
        return (d < 0 ? value(day) : DAY_SHORT[d]) + " " + two(start) + "–" + two(end);
    }

    private static String hours(CoursePackageResponse.Section s) {
        List<String> parts = new ArrayList<>();
        for (CoursePackageResponse.Hour h : clean(s.getHours())) {
            parts.add(range(h.getDay(), h.getStart(), h.getEnd()));
        }
        return parts.isEmpty() ? "Saati belli değil" : String.join(", ", parts);
    }

    /** Ortak paketin diğer üyeleri: "etiket (14), etiket (10)". */
    private static String others(CoursePackageResponse.Pack p, String key) {
        if (p.getShared() == null) return "";
        List<String> parts = new ArrayList<>();
        for (CoursePackageResponse.Member m : clean(p.getShared().getMembers())) {
            if (Objects.equals(m.getKey(), key)) continue;
            String label = value(m.getLabel()).trim().isEmpty() ? value(m.getKey()) : m.getLabel();
            parts.add(label + " (" + m.getStudentCount() + ")");
        }
        return String.join(", ", parts);
    }

    private static String note(CoursePackageResponse.Pack p) {
        List<String> parts = new ArrayList<>();
        for (CoursePackageResponse.LongRun run : clean(p.getLongRuns())) {
            parts.add(range(run.getDay(), run.getStart(), run.getEnd()) + ": " + (run.getEnd() - run.getStart())
                    + " saat üst üste" + (run.isSingleBlock() ? " (tek ders bloğu)" : ", sınırı aşıyor"));
        }
        return String.join("; ", parts);
    }

    private static Cell text(Row row, int column, String value) {
        Cell cell = row.createCell(column);
        String v = value(value);
        // Excel hücre sınırı
        cell.setCellValue(v.length() > 32767 ? v.substring(0, 32767) : v);
        return cell;
    }

    private static void limited(Row row, int column, int value, Integer limit, Styles styles) {
        number(row, column, value);
        if (limit != null && value > limit) row.getCell(column).setCellStyle(styles.warning);
    }

    private static void number(Row row, int column, int value) {
        row.createCell(column).setCellValue((double) value);
    }
}
