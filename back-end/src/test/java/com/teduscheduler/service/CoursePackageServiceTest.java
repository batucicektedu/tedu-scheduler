package com.teduscheduler.service;

import com.teduscheduler.dto.CoursePackageCourseDto;
import com.teduscheduler.dto.CoursePackageRequest;
import com.teduscheduler.dto.CoursePackageResponse;
import com.teduscheduler.model.Semester;
import com.teduscheduler.repository.CourseRepository;
import com.teduscheduler.repository.SemesterRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class CoursePackageServiceTest {

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private SemesterRepository semesterRepository;

    @InjectMocks
    private CoursePackageService service;

    /** end dahil (veritabanı biçimi). */
    private static Object[] row(String code, int sectionId, String section, String day, Integer start, Integer end) {
        return new Object[]{code, code + " adı", sectionId, code + "_" + section, day, start, end};
    }

    private void semester() {
        when(semesterRepository.findSemesterByYearAndCode("2026", "001"))
                .thenReturn(new Semester(1, "Fall 2026-2027", "2026", "001", 0L));
    }

    private void data(Object[]... rows) {
        semester();
        when(courseRepository.findSectionHourRowsByCodes(anyInt(), anyList()))
                .thenReturn(new ArrayList<>(Arrays.asList(rows)));
    }

    private static CoursePackageRequest.Group group(String key, int students, int packages, String... codes) {
        CoursePackageRequest.Group g = new CoursePackageRequest.Group();
        g.setKey(key);
        g.setLabel("Grup " + key);
        g.setStudentCount(students);
        g.setPackageCount(packages);
        g.setCourseCodes(new ArrayList<>(Arrays.asList(codes)));
        return g;
    }

    private static CoursePackageRequest request(CoursePackageRequest.Group... groups) {
        CoursePackageRequest r = new CoursePackageRequest();
        r.setSemester("2026-001");
        r.setMaxConsecutiveHours(3);
        r.setGroups(new ArrayList<>(Arrays.asList(groups)));
        return r;
    }

    private String error(CoursePackageRequest r) {
        try {
            service.generate(r);
        } catch (CoursePackageService.InvalidRequestException e) {
            return e.getMessage();
        }
        fail("InvalidRequestException expected");
        return null;
    }

    @Test
    public void validationMessages() {
        CoursePackageRequest r = request(group("a", 10, 2, "A"));
        r.setSemester(null);
        assertEquals("Dönem seçilmedi.", error(r));
        for (String bad : new String[]{"", "2026", "-001", "2026-"}) {
            r.setSemester(bad);
            assertEquals("Dönem seçilmedi.", error(r));
        }

        r = request(group("a", 10, 2, "A"));
        r.setMaxConsecutiveHours(13);
        assertEquals("Üst üste ders saati sınırı 1 ile 12 arasında olmalı.", error(r));

        assertEquals("Grup sayısı 1 ile 60 arasında olmalı.", error(request()));
        assertEquals("Grup a: grup anahtarı birden fazla grupta kullanılmış.",
                error(request(group("a", 10, 2, "A"), group("a", 10, 2, "A"))));
        assertEquals("Grup a: öğrenci sayısı 1 ile 5000 arasında olmalı.", error(request(group("a", 0, 1, "A"))));
        assertEquals("Grup a: paket sayısı 1 ile 100 arasında olmalı.", error(request(group("a", 500, 101, "A"))));
        assertEquals("Grup a: paket sayısı öğrenci sayısından büyük olamaz.",
                error(request(group("a", 2, 3, "A"))));
        assertEquals("Toplam paket sayısı en fazla 300 olabilir.", error(request(group("a", 500, 100, "A"),
                group("b", 500, 100, "A"), group("c", 500, 100, "A"), group("d", 500, 1, "A"))));
        assertEquals("Grup a: ders sayısı 1 ile 15 arasında olmalı.", error(request(group("a", 10, 2))));
        assertEquals("Grup a: A birden fazla kez eklenmiş.", error(request(group("a", 10, 2, "A", "A"))));

        r = request(group("a", 10, 2, "A"));
        r.setSectionCaps(Collections.singletonMap("A", 0));
        assertEquals("A: şube kontenjanı 1 ile 5000 arasında olmalı.", error(r));
    }

    @Test
    public void courseNotOffered() {
        data(row("A", 1, "01", "Mo", 9, 10));
        assertEquals("Grup a: B bu dönem açılmamış.", error(request(group("a", 10, 1, "A", "B"))));
    }

    @Test
    public void unknownSemester() {
        when(semesterRepository.findSemesterByYearAndCode("2026", "001")).thenReturn(null);
        try {
            service.listCourses("2026-001");
            fail("NotFoundException expected");
        } catch (CoursePackageService.NotFoundException e) {
            assertEquals("Dönem bulunamadı.", e.getMessage());
        }
    }

    @Test
    public void listsCoursesFromFirstSection() {
        semester();
        when(courseRepository.findSectionHourRows(1)).thenReturn(new ArrayList<>(Arrays.asList(
                row("B", 3, "01", "", 0, 0),
                row("A", 2, "02", "Fr", 9, 9),
                row("A", 1, "01", "Mo", 9, 10),
                row("A", 1, "01", "We", 13, 13))));
        List<CoursePackageCourseDto> courses = service.listCourses("2026-001");
        assertEquals(2, courses.size());
        assertEquals("A", courses.get(0).getCode());
        assertEquals(2, courses.get(0).getSectionCount());
        assertEquals(3, courses.get(0).getWeeklyHours());
        assertEquals(2, courses.get(0).getLongestBlock());
        assertEquals(0, courses.get(1).getWeeklyHours());
        assertEquals(0, courses.get(1).getLongestBlock());
    }

    @Test
    public void buildsPackageResponse() {
        data(row("A", 1, "01", "Mo", 9, 10), row("B", 2, "01", "Mo", 13, 13), row("C", 3, "01", null, null, null));
        when(courseRepository.findSectionRoomRows(anyInt(), anyList())).thenReturn(new ArrayList<>(Arrays.asList(
                new Object[]{1, "D2"}, new Object[]{1, "D1"}, new Object[]{1, "D2"}, new Object[]{2, ""})));
        when(courseRepository.findSectionInstructorRows(anyInt(), anyList()))
                .thenReturn(Collections.singletonList(new Object[]{1, " Ada"}));

        CoursePackageResponse response = service.generate(request(group("a", 21, 2, "B", "A", "C")));

        assertEquals("Fall 2026-2027", response.getSemesterName());
        CoursePackageResponse.Group g = response.getGroups().get(0);
        assertEquals("OK", g.getStatus());
        assertEquals(3, g.getAppliedLimit());
        assertTrue(g.getMessages().isEmpty());
        assertEquals(2, g.getPackages().size());
        CoursePackageResponse.Pack p = g.getPackages().get(0);
        assertEquals(11, p.getStudentCount());
        assertEquals(1, p.getDayCount());
        assertEquals(2, p.getIdleHours());
        assertEquals(2, p.getLongestRun());
        assertNull(p.getSameAs());
        assertEquals(Integer.valueOf(1), g.getPackages().get(1).getSameAs());

        assertEquals("B", p.getSections().get(0).getCourseCode());
        assertTrue(p.getSections().get(0).getRooms().isEmpty());
        CoursePackageResponse.Section a = p.getSections().get(1);
        assertEquals("Mo", a.getHours().get(0).getDay());
        assertEquals(9, a.getHours().get(0).getStart());
        assertEquals(11, a.getHours().get(0).getEnd());
        assertEquals(Arrays.asList("D1", "D2"), a.getRooms());
        assertEquals(Collections.singletonList("Ada"), a.getInstructors());
        assertTrue(p.getSections().get(2).getHours().isEmpty());

        assertEquals(3, response.getSectionUsage().size());
        assertEquals("A", response.getSectionUsage().get(0).getCourseCode());
        assertNull(response.getSectionUsage().get(0).getCap());
        assertEquals(21, response.getSectionUsage().get(0).getTotalStudents());
        assertEquals(2, response.getSectionUsage().get(0).getSections().get(0).getPackages());
    }

    @Test
    public void limitRaisedMessagesAndLongRuns() {
        data(row("A", 1, "01", "Tu", 9, 10), row("B", 2, "01", "Tu", 11, 12));

        CoursePackageResponse.Group g = service.generate(request(group("a", 10, 1, "A", "B"))).getGroups().get(0);

        assertEquals("LIMIT_RAISED", g.getStatus());
        assertEquals(4, g.getAppliedLimit());
        assertEquals(Arrays.asList(
                "En fazla 3 ders saati üst üste kuralıyla bu derslerden program çıkmıyor. Paketler en fazla 4 saat "
                        + "üst üste olacak şekilde hazırlandı; sınırı aşan yerler işaretli.",
                "Şu derslerden biri çıkarılırsa 3 saat sınırı tutuyor: A, B."), g.getMessages());
        CoursePackageResponse.LongRun run = g.getPackages().get(0).getLongRuns().get(0);
        assertEquals("Tu", run.getDay());
        assertEquals(9, run.getStart());
        assertEquals(13, run.getEnd());
        assertEquals(Arrays.asList("A", "B"), run.getCourseCodes());
        assertFalse(run.isSingleBlock());
    }

    @Test
    public void singleBlockRunIsFlagged() {
        data(row("A", 1, "01", "Tu", 9, 12));
        CoursePackageResponse.Group g = service.generate(request(group("a", 10, 1, "A"))).getGroups().get(0);
        assertEquals("OK", g.getStatus());
        assertTrue(g.getPackages().get(0).getLongRuns().get(0).isSingleBlock());
    }

    @Test
    public void conflictMessages() {
        data(row("A", 1, "01", "Mo", 9, 10), row("B", 2, "01", "Mo", 10, 11));

        CoursePackageResponse response = service.generate(request(group("a", 10, 1, "A", "B")));

        CoursePackageResponse.Group g = response.getGroups().get(0);
        assertEquals("CONFLICT", g.getStatus());
        assertEquals(0, g.getAppliedLimit());
        assertEquals(Arrays.asList("Bu dersler birlikte alınamıyor, paket hazırlanamadı.",
                "A ile B, hangi şubeler seçilirse seçilsin çakışıyor.",
                "Şu derslerden biri çıkarılırsa paket hazırlanabilir: A, B."), g.getMessages());
        assertTrue(response.getSectionUsage().isEmpty());
    }

    @Test
    public void unplacedMessage() {
        data(row("A", 1, "01", "Mo", 9, 10));
        CoursePackageRequest r = request(group("a", 30, 3, "A"));
        r.setSectionCaps(Collections.singletonMap("A", 10));

        CoursePackageResponse response = service.generate(r);

        CoursePackageResponse.Group g = response.getGroups().get(0);
        assertEquals(2, g.getUnplacedPackages());
        assertEquals(20, g.getUnplacedStudents());
        assertEquals(Collections.singletonList("2 paket (20 öğrenci) yerleşmedi: A şubelerinde bir paketin tamamına yetecek yer kalmadı. Paketleri küçültmek ya da şube sınırını artırmak işe yarayabilir."),
                g.getMessages());
        assertEquals(Integer.valueOf(10), response.getSectionUsage().get(0).getCap());
        assertEquals(10, response.getSectionUsage().get(0).getTotalStudents());
    }
}
