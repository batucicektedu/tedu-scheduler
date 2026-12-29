package com.teduscheduler.service;

import com.teduscheduler.dto.SectionCapacityImportResult;
import com.teduscheduler.dto.SectionCapacityStatus;
import com.teduscheduler.model.SectionCapacity;
import com.teduscheduler.model.Semester;
import com.teduscheduler.repository.CourseRepository;
import com.teduscheduler.repository.SectionCapacityRepository;
import com.teduscheduler.repository.SemesterRepository;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.*;

import static com.teduscheduler.service.SectionCapacityParserTest.file;
import static com.teduscheduler.service.SectionCapacityParserTest.r;
import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class SectionCapacityServiceTest {

    @Mock
    private SectionCapacityRepository capacityRepository;

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private SemesterRepository semesterRepository;

    @InjectMocks
    private SectionCapacityService service;

    private void semester(String... sections) {
        when(semesterRepository.findSemesterByYearAndCode("2026", "001"))
                .thenReturn(new Semester(1, "Fall", "2026", "001", 0L));
        List<Object[]> rows = new ArrayList<>();
        for (String s : sections) rows.add(new Object[]{"A", "A", rows.size(), s, "Mo", 9, 10});
        when(courseRepository.findSectionHourRows(1)).thenReturn(rows);
    }

    private static SectionCapacity stored(String section, int capacity, String name, LocalDateTime at) {
        SectionCapacity c = new SectionCapacity();
        c.setSemesterId(1);
        c.setSectionCode(section);
        c.setCapacity(capacity);
        c.setFileName(name);
        c.setUpdatedAt(at);
        return c;
    }

    @Test
    public void statusCountsOnlyExistingSections() {
        semester("A_01", "A_2");
        when(capacityRepository.findBySemesterId(1)).thenReturn(Arrays.asList(
                stored("A_01", 10, "eski.xlsx", LocalDateTime.of(2026, 1, 1, 9, 0)),
                stored("A_02", 10, "yeni.xlsx", LocalDateTime.of(2026, 12, 29, 10, 30)),
                stored("Z_01", 10, "eski.xlsx", LocalDateTime.of(2026, 1, 1, 9, 0))));
        SectionCapacityStatus status = service.status("2026-001");
        assertEquals(2, status.getCount());
        assertEquals("yeni.xlsx", status.getFileName());
        assertEquals("2026-12-29T10:30", status.getUpdatedAt());
    }

    @Test
    public void emptyStatusAndSemesterErrors() {
        try {
            service.status(null);
            fail();
        } catch (CoursePackageService.InvalidRequestException e) {
            assertEquals("Dönem seçilmedi.", e.getMessage());
        }
        try {
            service.status("2020-001");
            fail();
        } catch (CoursePackageService.NotFoundException e) {
            assertEquals("Dönem bulunamadı.", e.getMessage());
        }
        semester();
        SectionCapacityStatus status = service.status("2026-001");
        assertEquals(0, status.getCount());
        assertNull(status.getFileName());
        assertNull(status.getUpdatedAt());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void importUpsertsMatchedSections() throws Exception {
        semester("A_1", "A_02", "A_03", "A_04");
        when(capacityRepository.findBySemesterId(1)).thenReturn(Arrays.asList(
                stored("A_02", 20, "eski", null), stored("A_03", 30, "eski", null), stored("A_04", 40, "eski", null)));
        byte[] data = file(new XSSFWorkbook(), r("SECTION", "SECT_CAP"),
                r("A_01", 10), r("A_02", 25), r("A_03", 30), r("X_01", 5), r("Y_01", "?"));

        SectionCapacityImportResult dry = service.importFile("2026-001", "a.xlsx", data, true);
        verify(capacityRepository, never()).saveAll(any());
        assertTrue(dry.isDryRun());
        SectionCapacityImportResult result = service.importFile("2026-001", "a.xlsx", data, false);

        assertEquals(5, result.getRead());
        assertEquals(3, result.getMatched());
        assertEquals(1, result.getCreated());
        assertEquals(1, result.getUpdated());
        assertEquals(1, result.getUnchanged());
        assertEquals(Arrays.asList("X_01", "Y_01"), result.getUnknown());
        assertEquals(Collections.singletonList("A_04"), result.getMissing());
        ArgumentCaptor<List<SectionCapacity>> saved = ArgumentCaptor.forClass(List.class);
        verify(capacityRepository).saveAll(saved.capture());
        assertEquals(3, saved.getValue().size());
        for (SectionCapacity c : saved.getValue()) assertEquals("a.xlsx", c.getFileName());
    }

    @Test
    public void nothingMatchedIsAnError() throws Exception {
        semester("A_01");
        try {
            service.importFile("2026-001", "a.xlsx",
                    file(new XSSFWorkbook(), r("SECTION", "SECT_CAP"), r("B_01", 10)), true);
            fail();
        } catch (CoursePackageService.InvalidRequestException e) {
            assertEquals("Dosyadaki şubelerin hiçbiri seçili dönemde yok. Dönemi ya da dosyayı kontrol edin.",
                    e.getMessage());
        }
    }
}
