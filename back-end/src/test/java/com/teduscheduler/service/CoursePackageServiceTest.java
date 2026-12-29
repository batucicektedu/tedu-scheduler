package com.teduscheduler.service;

import com.teduscheduler.dto.CoursePackageAlternatives;
import com.teduscheduler.dto.CoursePackageAlternativesRequest;
import com.teduscheduler.dto.CoursePackageCourseDto;
import com.teduscheduler.dto.CoursePackageRequest;
import com.teduscheduler.dto.CoursePackageResponse;
import com.teduscheduler.dto.CoursePackageTimeWindow;
import com.teduscheduler.model.SectionCapacity;
import com.teduscheduler.model.Semester;
import com.teduscheduler.repository.SectionCapacityRepository;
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

    @Mock
    private SectionCapacityRepository capacityRepository;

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

    private static CoursePackageTimeWindow.Blocked blocked(String day, Integer start, Integer end) {
        CoursePackageTimeWindow.Blocked b = new CoursePackageTimeWindow.Blocked();
        b.setDay(day);
        b.setStart(start);
        b.setEnd(end);
        return b;
    }

    /** Hafta içi 9-18, cuma 12-14 kapalı. */
    private static CoursePackageTimeWindow window() {
        CoursePackageTimeWindow w = new CoursePackageTimeWindow();
        w.setDays(new ArrayList<>(Arrays.asList("Mo", "Tu", "We", "Th", "Fr")));
        w.setStart(9);
        w.setEnd(18);
        w.setBlocked(new ArrayList<>(Collections.singletonList(blocked("Fr", 12, 14))));
        return w;
    }

    private static CoursePackageRequest windowed(CoursePackageRequest.Group... groups) {
        CoursePackageRequest r = request(groups);
        r.setTimeWindow(window());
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
    public void timeWindowValidationMessages() {
        String days = "Derslerin konulabildiği en az bir gün seçin.";
        String hours = "Ders saatlerinin bitişi başlangıcından sonra olmalı.";
        String interval = "Ders konmayan aralığın bitişi başlangıcından sonra olmalı.";
        CoursePackageRequest r = windowed(group("a", 10, 1, "A"));
        CoursePackageTimeWindow w = r.getTimeWindow();

        for (List<String> bad : Arrays.asList(null, Collections.<String>emptyList(),
                Arrays.asList("Mo", "Xx"), Arrays.asList("Mo", "Mo"))) {
            w.setDays(bad);
            assertEquals(days, error(r));
        }
        w.setDays(Collections.singletonList("Mo"));

        for (Integer[] bad : new Integer[][]{{null, 18}, {9, null}, {-1, 18}, {9, 9}, {18, 9}, {9, 25}}) {
            w.setStart(bad[0]);
            w.setEnd(bad[1]);
            assertEquals(hours, error(r));
        }
        w.setStart(0);
        w.setEnd(24);

        for (CoursePackageTimeWindow.Blocked bad : Arrays.asList(null, blocked("Xx", 12, 14),
                blocked("Fr", 14, 14), blocked("Fr", null, 14), blocked("Fr", 12, 25))) {
            w.setBlocked(Collections.singletonList(bad));
            assertEquals(interval, error(r));
        }
        w.setBlocked(Collections.nCopies(51, blocked("Fr", 12, 14)));
        assertEquals("Ders konmayan aralık sayısı en fazla 50 olabilir.", error(r));
    }

    @Test
    public void timeWindowBoundaries() {
        data(row("A", 1, "01", "Fr", 11, 11), row("A", 2, "02", "Fr", 11, 12), row("A", 3, "03", "Fr", 14, 15),
                row("A", 4, "04", "Mo", 16, 17), row("A", 5, "05", "Mo", 16, 18), row("A", 6, "06", "Sat", 10, 10),
                row("A", 7, "07", null, null, null), row("A", 8, "08", "Mo", 8, 9));
        CoursePackageRequest r = windowed(group("a", 10, 1, "A"));

        CoursePackageResponse response = service.generate(r);

        List<Boolean> flags = new ArrayList<>();
        for (CoursePackageResponse.SectionLoad s : response.getSectionUsage().get(0).getSections()) {
            flags.add(s.isOutsideWindow());
        }
        assertEquals(Arrays.asList(false, true, false, false, true, true, false, true), flags);
        assertSame(r.getTimeWindow(), response.getTimeWindow());
    }

    @Test
    public void onlyInsideSectionsAreUsed() {
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Sat", 9, 10));

        CoursePackageResponse response = service.generate(windowed(group("a", 20, 2, "A")));

        CoursePackageResponse.Group g = response.getGroups().get(0);
        for (CoursePackageResponse.Pack p : g.getPackages()) {
            assertEquals("A_01", p.getSections().get(0).getSectionCode());
            assertFalse(p.getSections().get(0).isOutsideWindow());
        }
        assertTrue(g.getMessages().isEmpty());
        assertTrue(g.getNotes().isEmpty());
        CoursePackageResponse.SectionLoad outside = response.getSectionUsage().get(0).getSections().get(1);
        assertEquals(0, outside.getPackages());
        assertTrue(outside.isOutsideWindow());
    }

    @Test
    public void courseWithOnlyOutsideSectionsIsKeptAndNoted() {
        data(row("A", 1, "01", "Sat", 9, 10), row("B", 2, "01", "Mo", 9, 10));

        CoursePackageResponse.Group g = service.generate(windowed(group("a", 10, 1, "A", "B")))
                .getGroups().get(0);

        assertEquals("OK", g.getStatus());
        assertTrue(g.getMessages().isEmpty());
        assertEquals(Collections.singletonList("Yalnız belirlediğiniz ders saatlerinin dışında açılmış: A. "
                + "Pakete yine de kondu ve işaretlendi; istemezseniz dersi listeden çıkarın."), g.getNotes());
        assertTrue(g.getPackages().get(0).getSections().get(0).isOutsideWindow());
        assertFalse(g.getPackages().get(0).getSections().get(1).isOutsideWindow());
    }

    @Test
    public void conflictMentionsUnusedSections() {
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 3, "02", "Sat", 9, 10), row("B", 2, "01", "Mo", 10, 11));

        CoursePackageResponse.Group g = service.generate(windowed(group("a", 10, 1, "A", "B")))
                .getGroups().get(0);

        assertEquals("CONFLICT", g.getStatus());
        assertEquals(Arrays.asList("Bu dersler birlikte alınamıyor, paket hazırlanamadı.",
                "A ile B, hangi şubeler seçilirse seçilsin çakışıyor.",
                "Şu derslerden biri çıkarılırsa paket hazırlanabilir: A, B.",
                "Ders saatlerinin dışında kaldığı için kullanılmayan şubeler var: A (1). "
                        + "Saat aralığını genişletmek işe yarayabilir."), g.getMessages());
    }

    @Test
    public void withoutWindowNothingIsFlagged() {
        data(row("A", 1, "01", "Sat", 20, 21));

        CoursePackageResponse response = service.generate(request(group("a", 10, 1, "A")));

        assertNull(response.getTimeWindow());
        CoursePackageResponse.Group g = response.getGroups().get(0);
        assertTrue(g.getNotes().isEmpty());
        assertFalse(g.getPackages().get(0).getSections().get(0).isOutsideWindow());
        assertFalse(response.getSectionUsage().get(0).getSections().get(0).isOutsideWindow());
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

    private static CoursePackageRequest merging(int size, CoursePackageRequest.Group... groups) {
        CoursePackageRequest r = request(groups);
        r.setMergeSmall(true);
        r.setPackageSize(size);
        return r;
    }

    private static CoursePackageRequest.Group auto(String key, int students, String... codes) {
        CoursePackageRequest.Group g = group(key, students, 1, codes);
        g.setPackageCount(null);
        return g;
    }

    @Test
    public void autoCountSplitsEvenly() {
        data(row("A", 1, "01", "Mo", 9, 10));
        CoursePackageResponse response = service.generate(merging(25, auto("a", 45, "A")));
        CoursePackageResponse.Group g = response.getGroups().get(0);
        assertEquals(2, g.getPackageCount());
        assertEquals(23, g.getPackages().get(0).getStudentCount());
        assertEquals(22, g.getPackages().get(1).getStudentCount());
        assertTrue(response.isMergeSmall());
        assertEquals(Integer.valueOf(25), response.getPackageSize());
        assertTrue(g.getNotes().isEmpty());
    }

    @Test
    public void sharedPackageIsCountedOnceInUsage() {
        data(row("A", 1, "01", "Mo", 9, 10), row("B", 2, "01", "Tu", 9, 10), row("C", 3, "01", "We", 9, 10));
        CoursePackageResponse response =
                service.generate(merging(25, auto("a", 14, "A", "B"), auto("b", 10, "C", "A")));

        CoursePackageResponse.Pack b = response.getGroups().get(1).getPackages().get(0);
        assertEquals(10, b.getStudentCount());
        assertEquals("C", b.getSections().get(0).getCourseCode());
        assertEquals(2, b.getSections().size());
        assertEquals(24, b.getShared().getTotalStudents());
        assertEquals(Collections.singletonList("A"), b.getShared().getCommonCourses());
        assertEquals("Grup a", b.getShared().getMembers().get(0).getLabel());
        assertEquals(14, b.getShared().getMembers().get(0).getStudentCount());
        assertEquals(1, b.getShared().getMembers().get(0).getPackageNo());

        CoursePackageResponse.SectionLoad a = response.getSectionUsage().get(0).getSections().get(0);
        assertEquals(1, a.getPackages());
        assertEquals(24, a.getStudents());
        assertEquals(14, response.getSectionUsage().get(1).getSections().get(0).getStudents());
    }

    @Test
    public void capRaisesTheCountOrIsReportedAsExceeded() {
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Tu", 9, 10), row("B", 3, "01", "We", 9, 10));
        CoursePackageRequest r = merging(25, auto("a", 40, "A", "B"));
        Map<String, Integer> caps = new HashMap<>();
        caps.put("A", 20);
        caps.put("B", 10); // 4 pakete bölmek gerekir, tek şube var: sayılmaz
        r.setSectionCaps(caps);

        CoursePackageResponse.Group g = service.generate(r).getGroups().get(0);
        assertEquals(2, g.getPackageCount());
        assertEquals(0, g.getUnplacedPackages());
        assertEquals(2, g.getPackages().size());
        assertEquals(Collections.singletonList("Şube sınırı aşıldı: B_01 (40 öğrenci, sınır 10). "
                + "Bölüm bölünmesin diye paket sayısı artırılmadı."), g.getMessages());
        assertEquals(Collections.<String>emptyList(), g.getNotes());

        r = merging(50, auto("a", 40, "A"));
        r.setSectionCaps(Collections.singletonMap("A", 20));
        g = service.generate(r).getGroups().get(0);
        assertEquals(Collections.singletonList("Paket sayısını A belirledi: şube başına en çok 20 öğrenci olduğu "
                + "için 40 öğrenci 2 pakete bölündü."), g.getNotes());
        assertTrue(g.getMessages().isEmpty());
    }

    @Test
    public void mergeValidationMessages() {
        CoursePackageRequest r = merging(0, auto("a", 10, "A"));
        assertEquals("Bir paketteki öğrenci sayısı 1 ile 5000 arasında olmalı.", error(r));
        r.setPackageSize(null);
        assertEquals("Bir paketteki öğrenci sayısı 1 ile 5000 arasında olmalı.", error(r));
        // birleştirme kapalıyken boş paket sayısı yine hata
        assertEquals("Grup a: paket sayısı 1 ile 100 arasında olmalı.", error(request(auto("a", 10, "A"))));

        data(row("A", 1, "01", "Mo", 9, 10));
        assertEquals("Grup a: 100'den çok paket çıkıyor.", error(merging(1, auto("a", 101, "A"))));
        assertEquals("Toplam paket sayısı en fazla 300 olabilir.", error(merging(1, auto("a", 100, "A"),
                auto("b", 100, "A"), auto("c", 100, "A"), auto("d", 1, "A"))));
    }

    @Test
    public void mergeFieldsAreAbsentWhenOff() throws Exception {
        data(row("A", 1, "01", "Mo", 9, 10));
        String json = new com.fasterxml.jackson.databind.ObjectMapper()
                .writeValueAsString(service.generate(request(group("a", 10, 1, "A"))));
        assertFalse(json.contains("mergeSmall"));
        assertFalse(json.contains("packageSize"));
        assertFalse(json.contains("shared"));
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

    private static CoursePackageAlternativesRequest alternativesFor(String key, int no, CoursePackageResponse result) {
        CoursePackageAlternativesRequest r = new CoursePackageAlternativesRequest();
        r.setSemester("2026-001");
        r.setGroupKey(key);
        r.setPackageNo(no);
        r.setResult(result);
        return r;
    }

    private String alternativesError(CoursePackageAlternativesRequest r) {
        try {
            service.alternatives(r);
        } catch (CoursePackageService.InvalidRequestException e) {
            return e.getMessage();
        }
        fail("InvalidRequestException expected");
        return null;
    }

    private static List<String> codesOf(CoursePackageResponse.Pack pack) {
        List<String> result = new ArrayList<>();
        for (CoursePackageResponse.Section s : pack.getSections()) result.add(s.getSectionCode());
        return result;
    }

    @Test
    public void alternativesListBothSidesOfASwapAndSurviveJson() throws Exception {
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Tu", 9, 10),
                row("B", 3, "01", "We", 9, 10), row("C", 4, "01", "Th", 9, 10));
        CoursePackageRequest asked = request(group("a", 10, 1, "B", "A"), group("b", 10, 1, "A", "C"));
        asked.setSectionCaps(Collections.singletonMap("A", 10));
        CoursePackageResponse shown = service.generate(asked);
        List<String> first = codesOf(shown.getGroups().get(0).getPackages().get(0));
        List<String> second = codesOf(shown.getGroups().get(1).getPackages().get(0));

        com.fasterxml.jackson.databind.ObjectMapper json = new com.fasterxml.jackson.databind.ObjectMapper();
        CoursePackageAlternativesRequest posted = json.readValue(
                json.writeValueAsString(alternativesFor("a", 1, shown)), CoursePackageAlternativesRequest.class);
        CoursePackageAlternatives response = json.readValue(
                json.writeValueAsString(service.alternatives(posted)), CoursePackageAlternatives.class);

        assertEquals("a", response.getGroupKey());
        assertEquals(1, response.getPackageNo());
        CoursePackageAlternatives.Scenario swap = response.getScenarios().get(0);
        assertEquals("SWAP", swap.getType());
        assertEquals(Collections.singletonList("A"), swap.getCourseCodes());
        assertTrue(swap.getExtraCourses().isEmpty());
        assertNull(swap.getExtraIn());
        assertEquals(2, swap.getChanges().size());
        CoursePackageAlternatives.Change mine = swap.getChanges().get(0);
        CoursePackageAlternatives.Change theirs = swap.getChanges().get(1);
        assertTrue(mine.isTarget());
        assertFalse(theirs.isTarget());
        assertEquals("Grup b", theirs.getLabel());
        assertEquals(Collections.singletonList("A"), mine.getChangedCourses());
        assertEquals(first, codesOf(mine.getBefore()));
        assertEquals(Arrays.asList(first.get(0), second.get(0)), codesOf(mine.getAfter()));
        assertEquals(Arrays.asList(first.get(1), second.get(1)), codesOf(theirs.getAfter()));
        assertEquals(10, mine.getAfter().getStudentCount());
        assertNull(mine.getAfter().getSameAs());
        CoursePackageResponse.CourseUsage usage = swap.getSectionUsage().get(0);
        assertEquals(1, swap.getSectionUsage().size());
        assertEquals(Integer.valueOf(10), usage.getCap());
        assertEquals(20, usage.getTotalStudents());
        for (CoursePackageResponse.SectionLoad s : usage.getSections()) {
            assertEquals(10, s.getStudents());
            assertEquals(1, s.getPackages());
        }
    }

    @Test
    public void alternativesOfASharedPackageListTheMembersTakingTheCourse() {
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Fr", 9, 10), row("B", 3, "01", "Tu", 9, 10),
                row("C", 4, "01", "We", 9, 10));
        CoursePackageResponse shown =
                service.generate(merging(25, auto("a", 14, "A", "B"), auto("b", 10, "C", "A")));
        String used = shown.getGroups().get(0).getPackages().get(0).getSections().get(0).getSectionCode();

        CoursePackageAlternatives response = service.alternatives(alternativesFor("b", 1, shown));

        CoursePackageAlternatives.Scenario solo = response.getScenarios().get(0);
        assertEquals("SOLO", solo.getType());
        assertEquals("b", solo.getChanges().get(0).getGroupKey());
        assertTrue(solo.getChanges().get(0).isTarget());
        assertEquals("a", solo.getChanges().get(1).getGroupKey());
        assertNotNull(solo.getChanges().get(0).getAfter().getShared());
        CoursePackageResponse.CourseUsage usage = solo.getSectionUsage().get(0);
        for (CoursePackageResponse.SectionLoad s : usage.getSections()) {
            boolean old = s.getSectionCode().equals(used);
            assertEquals(old ? 0 : 1, s.getPackages());
            assertEquals(old ? 0 : 24, s.getStudents());
        }

        // üye listesi paketlerle uyuşmuyor
        shown.getGroups().get(0).getPackages().get(0).getShared().getMembers().remove(0);
        assertEquals("Ekrandaki paketler güncel ders listesine uymuyor. Paketleri yeniden üretin.",
                alternativesError(alternativesFor("b", 1, shown)));
    }

    @Test
    public void alternativesErrors() {
        String missing = "Önerilecek paket bulunamadı.";
        String stale = "Ekrandaki paketler güncel ders listesine uymuyor. Paketleri yeniden üretin.";
        CoursePackageAlternativesRequest r = alternativesFor("a", 1, null);
        r.setSemester(null);
        assertEquals("Dönem seçilmedi.", alternativesError(r));
        r.setSemester("2026-001");
        assertEquals(missing, alternativesError(r));
        CoursePackageResponse empty = new CoursePackageResponse();
        empty.setGroups(null);
        r.setResult(empty);
        assertEquals(missing, alternativesError(r));

        data(row("A", 1, "01", "Mo", 9, 10), row("B", 2, "01", "Tu", 9, 10));
        CoursePackageResponse shown = service.generate(request(group("a", 10, 1, "A", "B")));
        assertEquals(missing, alternativesError(alternativesFor("x", 1, shown)));
        assertEquals(missing, alternativesError(alternativesFor("a", 2, shown)));
        assertTrue(service.alternatives(alternativesFor("a", 1, shown)).getScenarios().isEmpty());

        CoursePackageResponse.Pack pack = shown.getGroups().get(0).getPackages().get(0);
        CoursePackageResponse.Section section = pack.getSections().get(0);
        for (String bad : new String[]{"A_99", "B_01", null}) {
            section.setSectionCode(bad);
            assertEquals(stale, alternativesError(alternativesFor("a", 1, shown)));
        }
        pack.getSections().set(0, null);
        assertEquals(stale, alternativesError(alternativesFor("a", 1, shown)));
        pack.setSections(null);
        assertEquals(missing, alternativesError(alternativesFor("a", 1, shown)));
    }

    @Test
    public void alternativesUnknownSemester() {
        data(row("A", 1, "01", "Mo", 9, 10));
        CoursePackageResponse shown = service.generate(request(group("a", 10, 1, "A")));
        when(semesterRepository.findSemesterByYearAndCode("2026", "001")).thenReturn(null);
        try {
            service.alternatives(alternativesFor("a", 1, shown));
            fail("NotFoundException expected");
        } catch (CoursePackageService.NotFoundException e) {
            assertEquals("Dönem bulunamadı.", e.getMessage());
        }
    }

    @Test
    public void alternativesReportTheExtraMove() {
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Tu", 9, 10), row("B", 3, "01", "Tu", 14, 15),
                row("B", 4, "02", "We", 9, 10), row("C", 5, "01", "Th", 9, 10));
        CoursePackageResponse shown =
                service.generate(request(group("a", 10, 1, "A", "B"), group("b", 10, 1, "A", "C")));
        // B_01'i A_02 ile çakışacak saate çek: takas ancak B değişirse olur
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Tu", 9, 10), row("B", 3, "01", "Tu", 9, 10),
                row("B", 4, "02", "We", 9, 10), row("C", 5, "01", "Th", 9, 10));
        CoursePackageResponse.Pack a = shown.getGroups().get(0).getPackages().get(0);
        CoursePackageResponse.Pack b = shown.getGroups().get(1).getPackages().get(0);
        a.getSections().get(0).setSectionCode("A_01");
        a.getSections().get(1).setSectionCode("B_01");
        b.getSections().get(0).setSectionCode("A_02");

        CoursePackageAlternatives.Scenario swap = null;
        for (CoursePackageAlternatives.Scenario s : service.alternatives(alternativesFor("a", 1, shown))
                .getScenarios()) {
            if ("SWAP".equals(s.getType())) swap = s;
        }

        assertNotNull(swap);
        assertEquals(Collections.singletonList("A"), swap.getCourseCodes());
        assertEquals(Collections.singletonList("B"), swap.getExtraCourses());
        assertEquals("TARGET", swap.getExtraIn());
        assertEquals(Arrays.asList("A", "B"), swap.getChanges().get(0).getChangedCourses());
        assertEquals(Arrays.asList("A_02", "B_02"), codesOf(swap.getChanges().get(0).getAfter()));
        assertEquals("A_01", codesOf(swap.getChanges().get(1).getAfter()).get(0));
        assertEquals(2, swap.getSectionUsage().size());
        assertEquals("B", swap.getSectionUsage().get(1).getCourseCode());
        assertEquals(10, swap.getSectionUsage().get(1).getSections().get(1).getStudents());
    }

    @Test
    public void alternativesReportTheExtraMoveOfTheOtherSide() {
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Tu", 9, 10), row("C", 3, "01", "Th", 9, 10),
                row("C", 4, "02", "We", 9, 10));
        CoursePackageResponse shown =
                service.generate(request(group("a", 10, 1, "A"), group("b", 10, 1, "A", "C")));
        // C_01'i A_01'in saatine çek: karşı paket A_01'i ancak C'yi değiştirirse alır
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Tu", 9, 10), row("C", 3, "01", "Mo", 9, 10),
                row("C", 4, "02", "We", 9, 10));
        shown.getGroups().get(0).getPackages().get(0).getSections().get(0).setSectionCode("A_01");
        CoursePackageResponse.Pack b = shown.getGroups().get(1).getPackages().get(0);
        b.getSections().get(0).setSectionCode("A_02");
        b.getSections().get(1).setSectionCode("C_01");

        CoursePackageAlternatives.Scenario swap = null;
        for (CoursePackageAlternatives.Scenario s : service.alternatives(alternativesFor("a", 1, shown))
                .getScenarios()) {
            if ("SWAP".equals(s.getType())) swap = s;
        }

        assertNotNull(swap);
        assertEquals("OTHER", swap.getExtraIn());
        assertEquals(Collections.singletonList("C"), swap.getExtraCourses());
        assertEquals(Collections.singletonList("A"), swap.getChanges().get(0).getChangedCourses());
        assertEquals(Arrays.asList("A", "C"), swap.getChanges().get(1).getChangedCourses());
        assertEquals(Arrays.asList("A_01", "C_02"), codesOf(swap.getChanges().get(1).getAfter()));
        assertEquals("C", swap.getSectionUsage().get(1).getCourseCode());
        assertEquals(10, swap.getSectionUsage().get(1).getSections().get(1).getStudents());
    }

    @Test
    public void alternativesDoNotListMembersWithoutTheCourse() {
        data(row("A", 1, "01", "Mo", 9, 10), row("B", 2, "01", "Tu", 9, 10), row("B", 3, "02", "Th", 9, 10),
                row("C", 4, "01", "We", 9, 10));
        CoursePackageResponse shown =
                service.generate(merging(25, auto("a", 14, "A", "B"), auto("b", 10, "C", "A")));

        List<CoursePackageAlternatives.Scenario> mine =
                service.alternatives(alternativesFor("a", 1, shown)).getScenarios();
        assertEquals(1, mine.size());
        assertEquals(Collections.singletonList("B"), mine.get(0).getCourseCodes());
        assertEquals(1, mine.get(0).getChanges().size());
        assertEquals("a", mine.get(0).getChanges().get(0).getGroupKey());
        assertTrue(service.alternatives(alternativesFor("b", 1, shown)).getScenarios().isEmpty());
    }

    @Test
    public void alternativesFollowThePostedTimeWindow() {
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Sat", 9, 10), row("A", 3, "03", "Tu", 9, 10));
        CoursePackageResponse shown = service.generate(windowed(group("a", 10, 1, "A")));

        List<CoursePackageAlternatives.Scenario> found =
                service.alternatives(alternativesFor("a", 1, shown)).getScenarios();

        assertEquals(1, found.size());
        assertNotEquals("A_02",
                found.get(0).getChanges().get(0).getAfter().getSections().get(0).getSectionCode());
        assertTrue(found.get(0).getSectionUsage().get(0).getSections().get(1).isOutsideWindow());

        shown.getTimeWindow().setDays(null);
        assertEquals("Derslerin konulabildiği en az bir gün seçin.",
                alternativesError(alternativesFor("a", 1, shown)));
    }

    @Test
    public void alternativesRejectARepeatedSharedNumber() {
        data(row("A", 1, "01", "Mo", 9, 10), row("B", 2, "01", "Tu", 9, 10));
        CoursePackageResponse shown = service.generate(request(group("a", 10, 1, "A"), group("b", 10, 1, "B")));
        for (CoursePackageResponse.Group g : shown.getGroups()) {
            CoursePackageResponse.Shared shared = new CoursePackageResponse.Shared();
            shared.setNo(1);
            g.getPackages().get(0).setShared(shared);
        }
        assertEquals("Ekrandaki paketler güncel ders listesine uymuyor. Paketleri yeniden üretin.",
                alternativesError(alternativesFor("a", 1, shown)));
    }

    // ---- şube kapasiteleri ----

    /** "A_01", 25, "A_02", 26 ... */
    private void capacities(Object... pairs) {
        List<SectionCapacity> list = new ArrayList<>();
        for (int i = 0; i < pairs.length; i += 2) {
            SectionCapacity c = new SectionCapacity();
            c.setSectionCode((String) pairs[i]);
            c.setCapacity((Integer) pairs[i + 1]);
            list.add(c);
        }
        when(capacityRepository.findBySemesterId(1)).thenReturn(list);
    }

    private static CoursePackageRequest capped(CoursePackageRequest r) {
        r.setUseCapacities(true);
        return r;
    }

    @Test
    public void withoutTheFlagCapacitiesAreNotEvenRead() throws Exception {
        data(row("A", 1, "01", "Mo", 9, 10));
        for (Boolean flag : new Boolean[]{null, false}) {
            CoursePackageRequest r = request(group("a", 30, 3, "A"));
            r.setUseCapacities(flag);
            String json = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(service.generate(r));
            assertFalse(json.contains("capacity"));
            assertFalse(json.contains("useCapacities"));
        }
        service.generate(merging(25, auto("a", 30, "A")));
        verifyNoInteractions(capacityRepository);
    }

    @Test
    public void storedCapacityNeverLeavesAPackageUnplaced() throws Exception {
        data(row("A", 1, "01", "Mo", 9, 10));
        capacities("A_01", 10);
        CoursePackageResponse response = service.generate(capped(request(group("a", 30, 3, "A"))));
        CoursePackageResponse.Group g = response.getGroups().get(0);
        assertEquals(0, g.getUnplacedPackages());
        assertTrue(g.getMessages().isEmpty());
        CoursePackageResponse.CourseUsage usage = response.getSectionUsage().get(0);
        assertNull(usage.getCap());
        assertEquals(30, usage.getSections().get(0).getStudents());
        assertEquals(Integer.valueOf(10), usage.getSections().get(0).getCapacity());
        String json = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(response);
        assertTrue(json.contains("\"useCapacities\":true"));
        assertTrue(json.contains("\"capacity\":10"));
    }

    @Test
    public void capacitySteersTheSectionChoice() {
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Tu", 9, 10));
        capacities("A_01", 10, "A_02", 30);
        CoursePackageResponse response = service.generate(capped(request(group("a", 40, 4, "A"))));
        assertEquals(10, response.getSectionUsage().get(0).getSections().get(0).getStudents());
        assertEquals(30, response.getSectionUsage().get(0).getSections().get(1).getStudents());
    }

    @Test
    public void typedCapReplacesTheStoredCapacity() {
        data(row("A", 1, "01", "Mo", 9, 10));
        capacities("A_01", 100);
        CoursePackageRequest r = capped(request(group("a", 30, 3, "A")));
        r.setSectionCaps(Collections.singletonMap("A", 10));
        CoursePackageResponse response = service.generate(r);
        assertEquals(2, response.getGroups().get(0).getUnplacedPackages());
        assertEquals(Integer.valueOf(10), response.getSectionUsage().get(0).getCap());
        assertEquals(Integer.valueOf(100), response.getSectionUsage().get(0).getSections().get(0).getCapacity());

        capacities("A_01", 5);
        r.setSectionCaps(Collections.singletonMap("A", 50));
        assertEquals(0, service.generate(r).getGroups().get(0).getUnplacedPackages());
    }

    @Test
    public void typedCapStaysHardBesideStoredCapacities() {
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Tu", 9, 10),
                row("B", 3, "01", "Mo", 9, 10), row("B", 4, "02", "Tu", 9, 10));
        capacities("B_01", 100, "B_02", 5);
        CoursePackageRequest r = capped(request(group("a", 20, 2, "A", "B")));
        r.setSectionCaps(Collections.singletonMap("A", 10));
        CoursePackageResponse response = service.generate(r);
        assertEquals(0, response.getGroups().get(0).getUnplacedPackages());
        for (CoursePackageResponse.SectionLoad s : response.getSectionUsage().get(0).getSections()) {
            assertEquals(10, s.getStudents());
        }
    }

    @Test
    public void exceedingAStoredCapacityIsPreferredToExceedingATypedCap() {
        // D yüzünden "q" yalnız A_02 alabilir; "p" A_02 + B_01 (sınır 1 kişi aşılır) ya da A_01 + B_02 (kapasite 9 aşılır)
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Tu", 9, 10),
                row("B", 3, "01", "Mo", 9, 10), row("B", 4, "02", "Tu", 9, 10), row("D", 5, "01", "Mo", 9, 10));
        capacities("B_01", 100, "B_02", 1);
        CoursePackageRequest r = capped(request(group("q", 10, 1, "A", "D"), group("p", 10, 1, "A", "B")));
        r.setSectionCaps(Collections.singletonMap("A", 19));
        for (CoursePackageResponse.Group g : service.generate(r).getGroups()) {
            assertEquals(0, g.getUnplacedPackages());
        }
    }

    @Test
    public void automaticCountFollowsStoredCapacities() {
        data(row("CMPE 101", 1, "01", "Mo", 9, 10), row("ENG 101", 2, "01", "Tu", 9, 10),
                row("ENG 101", 3, "02", "We", 9, 10));
        capacities("ENG 101_01", 25, "ENG 101_02", 26);
        CoursePackageResponse.Group g = service
                .generate(capped(merging(30, auto("a", 45, "CMPE 101", "ENG 101")))).getGroups().get(0);
        assertEquals(2, g.getPackageCount());
        assertTrue(g.getNotes().isEmpty());

        g = service.generate(capped(merging(50, auto("a", 45, "CMPE 101", "ENG 101")))).getGroups().get(0);
        assertEquals(2, g.getPackageCount());
        assertEquals(Collections.singletonList("Paket sayısını ENG 101 belirledi: en uygun şube kapasitesi 25 "
                + "olduğu için 45 öğrenci 2 pakete bölündü."), g.getNotes());
    }

    @Test
    public void capacityThatCannotBeReachedDoesNotShrinkPackages() {
        data(row("A", 1, "01", "Mo", 9, 10), row("B", 2, "01", "Tu", 9, 10), row("B", 3, "02", "We", 9, 10));
        capacities("A_01", 10, "B_01", 23, "B_02", 22);
        CoursePackageResponse response = service.generate(capped(merging(30, auto("a", 45, "A"))));
        assertEquals(2, response.getGroups().get(0).getPackageCount());
        assertTrue(response.getGroups().get(0).getNotes().isEmpty());
        response = service.generate(capped(merging(30, auto("a", 45, "B"))));
        assertEquals(2, response.getGroups().get(0).getPackageCount());
        assertEquals(0, response.getGroups().get(0).getUnplacedPackages());
    }

    @Test
    public void sharedPackageMustFitTheLargestSection() {
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Tu", 9, 10));
        capacities("A_01", 25, "A_02", 12);
        CoursePackageRequest r = capped(merging(25, auto("a", 14, "A"), auto("b", 10, "A")));
        assertNotNull(service.generate(r).getGroups().get(0).getPackages().get(0).getShared());

        capacities("A_01", 20, "A_02", 12);
        assertNull(service.generate(r).getGroups().get(0).getPackages().get(0).getShared());
    }

    @Test
    public void alternativesFollowThePostedCapacities() throws Exception {
        data(row("A", 1, "01", "Mo", 9, 10), row("A", 2, "02", "Tu", 9, 10));
        capacities("A_01", 30, "A_02", 10);
        CoursePackageResponse result = service.generate(capped(request(group("a", 20, 1, "A"))));
        assertEquals("A_01", codesOf(result.getGroups().get(0).getPackages().get(0)).get(0));
        // 20 kişi 10 kişilik şubeye giremez
        assertTrue(service.alternatives(alternativesFor("a", 1, result)).getScenarios().isEmpty());

        result.getSectionUsage().get(0).getSections().get(1).setCapacity(20);
        CoursePackageAlternatives found = service.alternatives(alternativesFor("a", 1, result));
        assertEquals(1, found.getScenarios().size());
        assertEquals(Integer.valueOf(20),
                found.getScenarios().get(0).getSectionUsage().get(0).getSections().get(1).getCapacity());
    }

    // ---- boşluk sınırları ----

    private static CoursePackageRequest gaps(CoursePackageRequest r, Integer gap, Integer idle) {
        r.setMaxGapHours(gap);
        r.setMaxIdleHours(idle);
        return r;
    }

    /** A pazartesi 9-10; B_01 4 saat sonra, B_02 1 saat sonra. */
    private void gapData() {
        data(row("A", 1, "01", "Mo", 9, 10), row("B", 2, "01", "Mo", 15, 15), row("B", 3, "02", "Mo", 12, 12));
    }

    private static int students(CoursePackageResponse response, String section) {
        for (CoursePackageResponse.CourseUsage c : response.getSectionUsage()) {
            for (CoursePackageResponse.SectionLoad s : c.getSections()) {
                if (s.getSectionCode().equals(section)) return s.getStudents();
            }
        }
        return -1;
    }

    @Test
    public void gapLimitValidation() {
        String gap = "Üst üste boşluk sınırı 0 ile 12 saat arasında olmalı.";
        String idle = "Haftalık toplam boşluk sınırı 0 ile 60 saat arasında olmalı.";
        assertEquals(gap, error(gaps(request(group("a", 10, 1, "A")), 13, null)));
        assertEquals(gap, error(gaps(request(group("a", 10, 1, "A")), -1, null)));
        assertEquals(idle, error(gaps(request(group("a", 10, 1, "A")), null, 61)));
        assertEquals(idle, error(gaps(request(group("a", 10, 1, "A")), 12, -1)));
    }

    @Test
    public void gapFieldsAreAbsentWithoutLimits() throws Exception {
        gapData();
        String json = new com.fasterxml.jackson.databind.ObjectMapper()
                .writeValueAsString(service.generate(request(group("a", 40, 4, "A", "B"))));
        assertFalse(json.contains("longestGap"));
        assertFalse(json.contains("maxGapHours"));
        assertFalse(json.contains("maxIdleHours"));
    }

    @Test
    public void gapAndIdleLimitsSteerTheSections() {
        gapData();
        CoursePackageResponse plain = service.generate(request(group("a", 40, 4, "A", "B")));
        assertTrue(students(plain, "B_01") > 0);
        for (CoursePackageRequest r : Arrays.asList(gaps(request(group("a", 40, 4, "A", "B")), 1, null),
                gaps(request(group("a", 40, 4, "A", "B")), null, 1))) {
            CoursePackageResponse response = service.generate(r);
            assertEquals(40, students(response, "B_02"));
            assertEquals(r.getMaxGapHours(), response.getMaxGapHours());
            assertEquals(r.getMaxIdleHours(), response.getMaxIdleHours());
            for (CoursePackageResponse.Pack p : response.getGroups().get(0).getPackages()) {
                assertEquals(Integer.valueOf(1), p.getLongestGap());
            }
        }
    }

    @Test
    public void unreachableGapLimitStillPlacesEveryPackage() {
        data(row("A", 1, "01", "Mo", 9, 10), row("B", 2, "01", "Mo", 15, 15));
        CoursePackageResponse.Group g = service
                .generate(gaps(request(group("a", 20, 2, "A", "B")), 0, 0)).getGroups().get(0);
        assertEquals("OK", g.getStatus());
        assertEquals(2, g.getPackages().size());
        assertEquals(0, g.getUnplacedPackages());
        assertEquals(Integer.valueOf(4), g.getPackages().get(0).getLongestGap());
    }

    @Test
    public void gapLimitNeverOverfillsASection() {
        gapData();
        capacities("B_02", 10);
        CoursePackageResponse response =
                service.generate(capped(gaps(request(group("a", 40, 4, "A", "B")), 1, null)));
        assertEquals(10, students(response, "B_02"));
        assertEquals(30, students(response, "B_01"));

        CoursePackageRequest typed = gaps(request(group("a", 40, 4, "A", "B")), 1, null);
        typed.setSectionCaps(Collections.singletonMap("B", 20));
        response = service.generate(typed);
        assertEquals(20, students(response, "B_02"));
        assertEquals(0, response.getGroups().get(0).getUnplacedPackages());
    }

    @Test
    public void departmentsAreNotMergedWhenOnlyTheSharedPackageHasAGap() {
        // "a" boşluksuz olmak için A_01'i, "b" A_02'yi ister
        data(row("A", 1, "01", "Mo", 9, 9), row("A", 2, "02", "Tu", 9, 9),
                row("B", 3, "01", "Tu", 12, 12), row("C", 4, "01", "Mo", 12, 12));
        CoursePackageRequest r = merging(25, auto("a", 14, "A", "B"), auto("b", 10, "A", "C"));
        assertNotNull(service.generate(r).getGroups().get(0).getPackages().get(0).getShared());

        CoursePackageResponse response = service.generate(gaps(r, 0, null));
        for (CoursePackageResponse.Group g : response.getGroups()) {
            assertNull(g.getPackages().get(0).getShared());
            assertEquals(Integer.valueOf(0), g.getPackages().get(0).getLongestGap());
        }
    }

    @Test
    public void alternativesDoNotWorsenAGapAndShowTheLongestOne() {
        data(row("A", 1, "01", "Mo", 9, 9), row("A", 2, "02", "Mo", 14, 14), row("A", 3, "03", "Mo", 11, 11),
                row("B", 4, "01", "Mo", 10, 10));
        CoursePackageResponse result = service.generate(gaps(request(group("a", 10, 1, "A", "B")), 1, null));
        CoursePackageAlternatives found = service.alternatives(alternativesFor("a", 1, result));
        assertEquals(1, found.getScenarios().size());
        CoursePackageAlternatives.Change change = found.getScenarios().get(0).getChanges().get(0);
        assertEquals("A_03", codesOf(change.getAfter()).get(0));
        assertEquals(Integer.valueOf(0), change.getBefore().getLongestGap());
        assertEquals(Integer.valueOf(0), change.getAfter().getLongestGap());

        result.setMaxGapHours(null);
        found = service.alternatives(alternativesFor("a", 1, result));
        assertEquals(2, found.getScenarios().size());
        assertNull(found.getScenarios().get(0).getChanges().get(0).getAfter().getLongestGap());
    }
}
