package com.teduscheduler.service;

import com.teduscheduler.dto.CoursePackageResponse;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.*;

import static org.junit.Assert.*;

public class CoursePackageExcelTest {

    private static final String LONG_LABEL = "Bilgisayar Mühendisliği (CMPE) · 2025 · 1. yarıyıl ve devamı";

    private static CoursePackageResponse.Group group(String key, String label) {
        CoursePackageResponse.Section timed = new CoursePackageResponse.Section();
        timed.setCourseCode("MATH 101");
        timed.setCourseName("Calculus I");
        timed.setSectionCode("MATH 101_02");
        timed.getHours().add(new CoursePackageResponse.Hour("Mo", 9, 11));
        timed.getHours().add(new CoursePackageResponse.Hour("We", 13, 15));
        timed.getRooms().add("D026");

        CoursePackageResponse.Section hourless = new CoursePackageResponse.Section();
        hourless.setCourseCode("ENG 101");
        hourless.setSectionCode("ENG 101_01");

        CoursePackageResponse.LongRun run = new CoursePackageResponse.LongRun();
        run.setDay("Tu");
        run.setStart(9);
        run.setEnd(13);
        run.setSingleBlock(true);

        CoursePackageResponse.Pack pack = new CoursePackageResponse.Pack();
        pack.setNo(1);
        pack.setStudentCount(23);
        pack.getSections().add(timed);
        pack.getSections().add(hourless);
        pack.getLongRuns().add(run);

        CoursePackageResponse.Group g = new CoursePackageResponse.Group();
        g.setKey(key);
        g.setLabel(label);
        g.getPackages().add(pack);
        return g;
    }

    private static String text(Sheet sheet, int row, int column) {
        return sheet.getRow(row).getCell(column).getStringCellValue();
    }

    @Test
    public void workbookOpensWithExpectedCells() throws Exception {
        CoursePackageResponse response = new CoursePackageResponse();
        response.getGroups().add(group("1", LONG_LABEL));
        response.getGroups().add(group("2", "Aynı etiket"));
        response.getGroups().add(group("3", "Aynı etiket"));
        response.getGroups().get(0).getMessages().add("Bir uyarı.");
        CoursePackageResponse.SectionLoad load = new CoursePackageResponse.SectionLoad();
        load.setSectionCode("MATH 101_02");
        load.setPackages(3);
        load.setStudents(69);
        CoursePackageResponse.CourseUsage usage = new CoursePackageResponse.CourseUsage();
        usage.setCourseCode("MATH 101");
        usage.setCap(70);
        usage.getSections().add(load);
        response.getSectionUsage().add(usage);

        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(CoursePackageExcel.build(response)))) {
            List<String> names = new ArrayList<>();
            for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                assertTrue(wb.getSheetName(i).length() <= 31);
                names.add(wb.getSheetName(i));
            }
            assertEquals(6, names.size());
            assertEquals("Paketler", names.get(0));
            assertTrue(names.get(1).startsWith("CMPE · 2025"));
            assertEquals("Aynı etiket", names.get(2));
            assertEquals("Aynı etiket (2)", names.get(3));
            assertEquals("Şube kullanımı", names.get(4));
            assertEquals("Uyarılar", names.get(5));

            Sheet flat = wb.getSheet("Paketler");
            assertEquals("Program", text(flat, 0, 0));
            assertEquals("Not", text(flat, 0, 9));
            assertEquals(LONG_LABEL, text(flat, 1, 0));
            assertEquals(23.0, flat.getRow(1).getCell(2).getNumericCellValue(), 0.0);
            assertEquals("Pzt 09–11, Çar 13–15", text(flat, 1, 6));
            assertEquals("D026", text(flat, 1, 7));
            assertEquals("Sal 09–13: 4 saat üst üste (tek ders bloğu)", text(flat, 1, 9));
            assertEquals("Saati belli değil", text(flat, 2, 6));

            Sheet grid = wb.getSheetAt(1);
            assertEquals("Paket 1 · 23 öğrenci", text(grid, 0, 0));
            assertEquals("Saat", text(grid, 1, 0));
            assertEquals("Cuma", text(grid, 1, 5));
            assertNull(grid.getRow(1).getCell(6));
            assertEquals("09:00–09:50", text(grid, 2, 0));
            assertEquals("MATH 101_02\nD026", text(grid, 2, 1));
            assertEquals("MATH 101_02\nD026", text(grid, 6, 3));

            Sheet loads = wb.getSheet("Şube kullanımı");
            assertEquals(69.0, loads.getRow(1).getCell(4).getNumericCellValue(), 0.0);
            assertEquals(70.0, loads.getRow(1).getCell(5).getNumericCellValue(), 0.0);
            assertEquals("Bir uyarı.", text(wb.getSheet("Uyarılar"), 1, 1));
        }
    }

    @Test
    public void notesAndOutsideWindowMark() throws Exception {
        CoursePackageResponse response = new CoursePackageResponse();
        CoursePackageResponse.Group g = group("1", "Grup");
        g.getNotes().add("Bir not.");
        g.getPackages().get(0).getSections().get(0).setOutsideWindow(true);
        response.getGroups().add(g);

        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(CoursePackageExcel.build(response)))) {
            assertEquals("Pzt 09–11, Çar 13–15 (ders saatleri dışında)", text(wb.getSheet("Paketler"), 1, 6));
            assertEquals("Saati belli değil", text(wb.getSheet("Paketler"), 2, 6));
            assertEquals("Grup", text(wb.getSheet("Uyarılar"), 1, 0));
            assertEquals("Bir not.", text(wb.getSheet("Uyarılar"), 1, 1));
        }
    }

    private static CoursePackageResponse.Member member(String key, int students) {
        CoursePackageResponse.Member m = new CoursePackageResponse.Member();
        m.setKey(key);
        m.setLabel("Grup " + key);
        m.setStudentCount(students);
        m.setPackageNo(1);
        return m;
    }

    @Test
    public void sharedColumnOnlyWhenShared() throws Exception {
        CoursePackageResponse response = new CoursePackageResponse();
        response.getGroups().add(group("1", "Grup 1"));
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(CoursePackageExcel.build(response)))) {
            assertNull(wb.getSheet("Paketler").getRow(0).getCell(10));
        }

        CoursePackageResponse.Shared shared = new CoursePackageResponse.Shared();
        shared.setNo(2);
        shared.getMembers().addAll(Arrays.asList(member("1", 23), member("2", 14), member("3", 10)));
        response.getGroups().get(0).getPackages().get(0).setShared(shared);
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(CoursePackageExcel.build(response)))) {
            assertEquals("Aynı pakette", text(wb.getSheet("Paketler"), 0, 10));
            assertEquals("Grup 2 (14), Grup 3 (10)", text(wb.getSheet("Paketler"), 1, 10));
            assertEquals("Paket 1 · 23 öğrenci · ortak paket 2", text(wb.getSheet("Grup 1"), 0, 0));
        }
    }

    @Test
    public void noWarningSheetWithoutMessages() throws Exception {
        CoursePackageResponse response = new CoursePackageResponse();
        response.getGroups().add(group("1", "Grup"));
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(CoursePackageExcel.build(response)))) {
            assertNull(wb.getSheet("Uyarılar"));
            assertNotNull(wb.getSheet("Grup"));
        }
    }

    @Test
    public void capacityColumnOnlyWhenCapacitiesAreUsed() throws Exception {
        CoursePackageResponse response = new CoursePackageResponse();
        response.getGroups().add(group("1", "Grup"));
        CoursePackageResponse.CourseUsage usage = new CoursePackageResponse.CourseUsage();
        usage.setCourseCode("A");
        for (Integer capacity : new Integer[]{10, 40, null}) {
            CoursePackageResponse.SectionLoad load = new CoursePackageResponse.SectionLoad();
            load.setSectionCode("A_0");
            load.setStudents(20);
            load.setCapacity(capacity);
            usage.getSections().add(load);
        }
        response.getSectionUsage().add(usage);

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(CoursePackageExcel.build(response)))) {
            Sheet sheet = wb.getSheet("Şube kullanımı");
            assertEquals("Şube başına en çok", text(sheet, 0, 5));
            assertNull(sheet.getRow(0).getCell(6));
        }
        response.setUseCapacities(true);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(CoursePackageExcel.build(response)))) {
            Sheet sheet = wb.getSheet("Şube kullanımı");
            assertEquals("Kapasite", text(sheet, 0, 5));
            assertEquals("Şube başına en çok", text(sheet, 0, 6));
            assertEquals(10, sheet.getRow(1).getCell(5).getNumericCellValue(), 0);
            assertEquals(IndexedColors.LIGHT_ORANGE.getIndex(),
                    sheet.getRow(1).getCell(4).getCellStyle().getFillForegroundColor());
            assertEquals(FillPatternType.NO_FILL, sheet.getRow(2).getCell(4).getCellStyle().getFillPatternEnum());
            assertEquals("", text(sheet, 3, 5));
        }
        usage.setCap(15);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(CoursePackageExcel.build(response)))) {
            assertEquals(FillPatternType.NO_FILL,
                    wb.getSheet("Şube kullanımı").getRow(1).getCell(4).getCellStyle().getFillPatternEnum());
        }
    }

    @Test
    public void gapColumnsOnlyWithLimits() throws Exception {
        CoursePackageResponse response = new CoursePackageResponse();
        response.getGroups().add(group("1", "Grup"));
        CoursePackageResponse.Pack pack = response.getGroups().get(0).getPackages().get(0);
        pack.setIdleHours(5);
        pack.setLongestGap(3);
        response.setMaxGapHours(2);

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(CoursePackageExcel.build(response)))) {
            Sheet sheet = wb.getSheet("Paketler");
            assertEquals("Boş saat", text(sheet, 0, 3));
            assertEquals("En uzun boşluk (saat)", text(sheet, 0, 4));
            assertEquals("Ders kodu", text(sheet, 0, 5));
            assertEquals(3, sheet.getRow(1).getCell(4).getNumericCellValue(), 0);
            assertEquals(IndexedColors.LIGHT_ORANGE.getIndex(),
                    sheet.getRow(1).getCell(4).getCellStyle().getFillForegroundColor());
            assertEquals(FillPatternType.NO_FILL, sheet.getRow(1).getCell(3).getCellStyle().getFillPatternEnum());
        }
        response.setMaxGapHours(null);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(CoursePackageExcel.build(response)))) {
            assertEquals("Ders kodu", text(wb.getSheet("Paketler"), 0, 3));
        }
    }
}
