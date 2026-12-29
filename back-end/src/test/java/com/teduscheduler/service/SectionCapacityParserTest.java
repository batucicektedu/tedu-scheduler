package com.teduscheduler.service;

import com.teduscheduler.dto.SectionCapacityImportResult;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.util.*;

import static org.junit.Assert.*;

public class SectionCapacityParserTest {

    /** Her satır bir dizi: sayı sayısal, "=..." formül, null boş hücre. */
    static byte[] file(Workbook wb, Object[]... rows) throws Exception {
        fill(wb.createSheet(), rows);
        return bytes(wb);
    }

    private static void fill(Sheet sheet, Object[]... rows) {
        for (int r = 0; r < rows.length; r++) {
            Row row = sheet.createRow(r);
            for (int c = 0; c < rows[r].length; c++) {
                Object v = rows[r][c];
                if (v == null) continue;
                Cell cell = row.createCell(c);
                if (v instanceof Number) cell.setCellValue(((Number) v).doubleValue());
                else if (((String) v).startsWith("=")) cell.setCellFormula(((String) v).substring(1));
                else cell.setCellValue((String) v);
            }
        }
    }

    private static byte[] bytes(Workbook wb) throws Exception {
        wb.getCreationHelper().createFormulaEvaluator().evaluateAll();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        wb.write(out);
        wb.close();
        return out.toByteArray();
    }

    static Object[] r(Object... cells) {
        return cells;
    }

    private static String error(byte[] data) {
        try {
            SectionCapacityParser.parse(data);
        } catch (CoursePlanParser.InvalidFileException e) {
            return e.getMessage();
        }
        fail("InvalidFileException expected");
        return null;
    }

    @Test
    public void normalizesCodes() {
        assertEquals("ENG 101_01", SectionCapacityParser.normalize("  eng\u00A0 101_1 "));
        assertEquals("ENG 101_12", SectionCapacityParser.normalize("ENG 101_12"));
        assertEquals("", SectionCapacityParser.normalize(null));
    }

    @Test
    public void readsOnlySectionAndCapacityColumns() throws Exception {
        SectionCapacityParser.Parsed p = SectionCapacityParser.parse(file(new XSSFWorkbook(),
                r("Açılan dersler"),
                r("Ad", "Section", "ROOM_CAP", "Sect_Cap"),
                r("gizli", "ENG 101_1", 90, 25),
                r("gizli", "eng 101_02", 90, "26,0"),
                r("gizli", null, 90, 30),
                r("gizli", "A_01", 90, "=20+5"),
                r("gizli", "B_01", 90, null),
                r("gizli", "C_01", 90, 0),
                r("gizli", "D_01", 90, "yok"),
                r("gizli", "E_01", 90, 5001),
                r("gizli", "F_01", 90, 2.5),
                r("gizli", "G_01", 90, -3),
                r("gizli", "H_01", 90, 30),
                r("gizli", "H_01", 90, 20),
                r("gizli", "I_01", 90, 40),
                r("gizli", "I_01", 90, 40)));
        assertEquals(13, p.read);
        assertEquals("{A_01=25, ENG 101_01=25, ENG 101_02=26, H_01=20, I_01=40}", p.capacities.toString());
        List<String> skipped = new ArrayList<>();
        for (SectionCapacityImportResult.Skipped s : p.skipped) {
            skipped.add(s.getSection() + "|" + s.getValue() + "|" + s.getReason());
        }
        assertEquals(Arrays.asList("B_01||boş", "C_01|0|sıfır", "D_01|yok|sayı değil", "E_01|5001|çok büyük",
                "F_01|2.5|sayı değil", "G_01|-3|sayı değil"), skipped);
        assertEquals(1, p.duplicates.size());
        assertEquals("H_01", p.duplicates.get(0).getSection());
        assertEquals(Arrays.asList(20, 30), p.duplicates.get(0).getValues());
        assertEquals(20, p.duplicates.get(0).getUsed());
    }

    @Test
    public void turkishHeadersSecondSheetAndOldExcel() throws Exception {
        Workbook wb = new HSSFWorkbook();
        fill(wb.createSheet("not"), r("Section"), r("A_01"));
        fill(wb.createSheet("veri"), r("Şube_Kodu", "Şube Kapasitesi"), r("A_01", 12));
        assertEquals("{A_01=12}", SectionCapacityParser.parse(bytes(wb)).capacities.toString());
        assertEquals("{A_01=12}", SectionCapacityParser.parse(
                file(new XSSFWorkbook(), r("şube", "kontenjan"), r("A_01", 12))).capacities.toString());
    }

    @Test
    public void tabSeparatedXlsAndErrors() throws Exception {
        Charset turkish = Charset.forName("windows-1254");
        assertEquals("{A_01=7}", SectionCapacityParser.parse(
                "\tŞUBE\tKAPASİTE\r\n\tA_1\t7\r\n".getBytes(turkish)).capacities.toString());
        assertEquals("Dosyada şube kapasitesi sütunu (SECT_CAP) bulunamadı.",
                error("\tSECTION\tROOM_CAP\r\n\tA_01\t7\r\n".getBytes(turkish)));
        assertEquals("Dosyada şube kapasitesi sütunu (SECT_CAP) bulunamadı.",
                error(file(new XSSFWorkbook(), r("Section", "ROOM_CAP"), r("A_01", 7))));
        assertEquals("Dosyada şube sütunu (SECTION) bulunamadı.",
                error(file(new XSSFWorkbook(), r("Ders", "SECT_CAP"), r("A", 7))));
        assertEquals("Dosya okunamadı.", error("düz metin".getBytes(turkish)));
        assertEquals("Dosya okunamadı.", error(new byte[]{'P', 'K', 3, 4, '\t', 0}));
    }
}
