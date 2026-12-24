package com.teduscheduler.service;

import com.teduscheduler.dto.CoursePackageCourseDto;
import com.teduscheduler.dto.CoursePackageRequest;
import com.teduscheduler.dto.CoursePackageResponse;
import com.teduscheduler.model.Semester;
import com.teduscheduler.repository.CourseRepository;
import com.teduscheduler.repository.SemesterRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class CoursePackageService {

    private static final String[] DAY_NAMES = {"Mo", "Tu", "We", "Th", "Fr", "Sat", "Sun"};

    /** 400 */
    public static class InvalidRequestException extends RuntimeException {
        public InvalidRequestException(String message) {
            super(message);
        }
    }

    /** 404 */
    public static class NotFoundException extends RuntimeException {
        public NotFoundException(String message) {
            super(message);
        }
    }

    private static final class SectionData {
        String courseCode;
        String courseName;
        String sectionCode;
        int id;
        final int[] mask = new int[PackageGenerator.DAYS];
        final SortedSet<String> rooms = new TreeSet<>();
        final SortedSet<String> instructors = new TreeSet<>();
    }

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private SemesterRepository semesterRepository;

    public List<CoursePackageCourseDto> listCourses(String semester) {
        int semesterId = requireSemester(semester).getId();
        SortedMap<String, List<SectionData>> courses =
                byCourse(sections(courseRepository.findSectionHourRows(semesterId)).values());
        List<CoursePackageCourseDto> result = new ArrayList<>();
        for (Map.Entry<String, List<SectionData>> e : courses.entrySet()) {
            SectionData first = e.getValue().get(0);
            int hours = 0, longest = 0;
            for (int d = 0; d < PackageGenerator.DAYS; d++) {
                int m = first.mask[d];
                hours += Integer.bitCount(m);
                while (m != 0) {
                    int run = PackageGenerator.lowestRun(m);
                    longest = Math.max(longest, Integer.bitCount(run));
                    m ^= run;
                }
            }
            CoursePackageCourseDto dto = new CoursePackageCourseDto();
            dto.setCode(e.getKey());
            dto.setName(first.courseName);
            dto.setSectionCount(e.getValue().size());
            dto.setWeeklyHours(hours);
            dto.setLongestBlock(longest);
            result.add(dto);
        }
        return result;
    }

    public CoursePackageResponse generate(CoursePackageRequest request) {
        validate(request);
        Semester semester = requireSemester(request.getSemester());
        int semesterId = semester.getId();
        int reqL = request.getMaxConsecutiveHours();
        Map<String, Integer> caps = request.getSectionCaps() == null
                ? Collections.<String, Integer>emptyMap() : request.getSectionCaps();

        Set<String> codes = new LinkedHashSet<>();
        for (CoursePackageRequest.Group g : request.getGroups()) codes.addAll(g.getCourseCodes());
        List<String> codeList = new ArrayList<>(codes);
        Map<Integer, SectionData> data = sections(courseRepository.findSectionHourRowsByCodes(semesterId, codeList));
        SortedMap<String, List<SectionData>> courses = byCourse(data.values());
        for (CoursePackageRequest.Group g : request.getGroups()) {
            for (String code : g.getCourseCodes()) {
                if (!courses.containsKey(code)) {
                    throw new InvalidRequestException(name(g) + ": " + code + " bu dönem açılmamış.");
                }
            }
        }
        for (Object[] row : courseRepository.findSectionRoomRows(semesterId, codeList)) {
            SectionData s = data.get(number(row[0]));
            if (s != null) addName(s.rooms, row[1]);
        }
        for (Object[] row : courseRepository.findSectionInstructorRows(semesterId, codeList)) {
            SectionData s = data.get(number(row[0]));
            if (s != null) addName(s.instructors, row[1]);
        }

        List<PackageGenerator.Section> input = new ArrayList<>();
        Map<PackageGenerator.Section, SectionData> dataOf = new HashMap<>();
        for (List<SectionData> list : courses.values()) {
            for (SectionData s : list) {
                PackageGenerator.Section section = new PackageGenerator.Section(s.courseCode, s.sectionCode, s.mask);
                input.add(section);
                dataOf.put(section, s);
            }
        }
        List<PackageGenerator.Group> groups = new ArrayList<>();
        for (CoursePackageRequest.Group g : request.getGroups()) {
            groups.add(new PackageGenerator.Group(g.getKey(), g.getCourseCodes(),
                    g.getStudentCount(), g.getPackageCount()));
        }
        List<PackageGenerator.GroupResult> results = PackageGenerator.generate(input, groups, reqL, caps);

        CoursePackageResponse response = new CoursePackageResponse();
        response.setSemesterName(semester.getSemesterName());
        response.setMaxConsecutiveHours(reqL);
        Map<Integer, int[]> load = new HashMap<>(); // şube → [paket, öğrenci]
        SortedSet<String> usedCourses = new TreeSet<>();
        for (int i = 0; i < results.size(); i++) {
            CoursePackageRequest.Group asked = request.getGroups().get(i);
            PackageGenerator.GroupResult r = results.get(i);
            response.getGroups().add(toGroup(asked, r, reqL, dataOf, load));
            if (r.limit > 0) usedCourses.addAll(asked.getCourseCodes());
        }
        for (String code : usedCourses) {
            CoursePackageResponse.CourseUsage usage = new CoursePackageResponse.CourseUsage();
            usage.setCourseCode(code);
            usage.setCourseName(courses.get(code).get(0).courseName);
            usage.setCap(caps.get(code));
            int total = 0;
            for (SectionData s : courses.get(code)) {
                int[] l = load.get(s.id);
                CoursePackageResponse.SectionLoad sl = new CoursePackageResponse.SectionLoad();
                sl.setSectionCode(s.sectionCode);
                sl.setPackages(l == null ? 0 : l[0]);
                sl.setStudents(l == null ? 0 : l[1]);
                total += sl.getStudents();
                usage.getSections().add(sl);
            }
            usage.setTotalStudents(total);
            response.getSectionUsage().add(usage);
        }
        return response;
    }

    // ---- veri ----

    /** "yıl-kod" ilk "-" işaretinden bölünür. */
    private static String[] parseSemester(String value) {
        int dash = value == null ? -1 : value.indexOf('-');
        check(dash > 0 && dash < value.length() - 1, "Dönem seçilmedi.");
        return new String[]{value.substring(0, dash), value.substring(dash + 1)};
    }

    private Semester requireSemester(String value) {
        String[] yearAndCode = parseSemester(value);
        Semester semester = semesterRepository.findSemesterByYearAndCode(yearAndCode[0], yearAndCode[1]);
        if (semester == null) throw new NotFoundException("Dönem bulunamadı.");
        return semester;
    }

    /** Satır: ders kodu, ders adı, şube id, şube kodu, gün, başlangıç, bitiş (dahil). */
    private static Map<Integer, SectionData> sections(List<Object[]> rows) {
        Map<Integer, SectionData> result = new LinkedHashMap<>();
        for (Object[] row : rows) {
            if (row[0] == null || row[3] == null) continue;
            int id = number(row[2]);
            SectionData s = result.get(id);
            if (s == null) {
                s = new SectionData();
                s.id = id;
                s.courseCode = (String) row[0];
                s.courseName = row[1] == null ? "" : (String) row[1];
                s.sectionCode = (String) row[3];
                result.put(id, s);
            }
            // gün "" (saat bilinmiyor) listede yoktur, atlanır
            int day = Arrays.asList(DAY_NAMES).indexOf(row[4]);
            if (day < 0 || row[5] == null || row[6] == null) continue;
            int end = Math.min(23, number(row[6]));
            for (int h = Math.max(0, number(row[5])); h <= end; h++) s.mask[day] |= 1 << h;
        }
        return result;
    }

    /** Ders koduna göre; şubeler şube koduna göre sıralı. */
    private static SortedMap<String, List<SectionData>> byCourse(Collection<SectionData> sections) {
        SortedMap<String, List<SectionData>> result = new TreeMap<>();
        for (SectionData s : sections) {
            List<SectionData> list = result.get(s.courseCode);
            if (list == null) {
                list = new ArrayList<>();
                result.put(s.courseCode, list);
            }
            list.add(s);
        }
        for (List<SectionData> list : result.values()) {
            list.sort((a, b) -> {
                int c = a.sectionCode.compareTo(b.sectionCode);
                return c != 0 ? c : Integer.compare(a.id, b.id);
            });
        }
        return result;
    }

    private static int number(Object value) {
        return ((Number) value).intValue();
    }

    private static void addName(Set<String> names, Object value) {
        if (value == null) return;
        String name = value.toString().trim();
        if (!name.isEmpty()) names.add(name);
    }

    // ---- doğrulama ----

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static String name(CoursePackageRequest.Group g) {
        return blank(g.getLabel()) ? g.getKey() : g.getLabel();
    }

    private static boolean outside(Integer value, int min, int max) {
        return value == null || value < min || value > max;
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new InvalidRequestException(message);
    }

    private static void validate(CoursePackageRequest request) {
        check(request != null, "İstek boş.");
        parseSemester(request.getSemester());
        check(!outside(request.getMaxConsecutiveHours(), 1, 12),
                "Üst üste ders saati sınırı 1 ile 12 arasında olmalı.");
        List<CoursePackageRequest.Group> groups = request.getGroups();
        check(groups != null && !groups.isEmpty() && groups.size() <= 60, "Grup sayısı 1 ile 60 arasında olmalı.");

        Set<String> keys = new HashSet<>();
        int totalPackages = 0;
        for (int i = 0; i < groups.size(); i++) {
            CoursePackageRequest.Group g = groups.get(i);
            check(g != null, (i + 1) + ". grup boş.");
            String label = !blank(g.getLabel()) ? g.getLabel() : !blank(g.getKey()) ? g.getKey() : (i + 1) + ". grup";
            check(!blank(g.getKey()), label + ": grup anahtarı boş.");
            check(keys.add(g.getKey()), label + ": grup anahtarı birden fazla grupta kullanılmış.");
            check(!outside(g.getStudentCount(), 1, 5000), label + ": öğrenci sayısı 1 ile 5000 arasında olmalı.");
            check(!outside(g.getPackageCount(), 1, 100), label + ": paket sayısı 1 ile 100 arasında olmalı.");
            check(g.getPackageCount() <= g.getStudentCount(), label + ": paket sayısı öğrenci sayısından büyük olamaz.");
            totalPackages += g.getPackageCount();
            List<String> codes = g.getCourseCodes();
            check(codes != null && !codes.isEmpty() && codes.size() <= 15,
                    label + ": ders sayısı 1 ile 15 arasında olmalı.");
            Set<String> seen = new HashSet<>();
            for (String code : codes) {
                check(!blank(code), label + ": ders kodu boş olamaz.");
                check(seen.add(code), label + ": " + code + " birden fazla kez eklenmiş.");
            }
        }
        check(totalPackages <= 300, "Toplam paket sayısı en fazla 300 olabilir.");
        if (request.getSectionCaps() != null) {
            for (Map.Entry<String, Integer> e : request.getSectionCaps().entrySet()) {
                check(!outside(e.getValue(), 1, 5000), e.getKey() + ": şube kontenjanı 1 ile 5000 arasında olmalı.");
            }
        }
    }

    // ---- yanıt ----

    private static CoursePackageResponse.Group toGroup(CoursePackageRequest.Group asked,
                                                       PackageGenerator.GroupResult r, int reqL,
                                                       Map<PackageGenerator.Section, SectionData> dataOf,
                                                       Map<Integer, int[]> load) {
        CoursePackageResponse.Group group = new CoursePackageResponse.Group();
        group.setKey(asked.getKey());
        group.setLabel(name(asked));
        group.setStudentCount(asked.getStudentCount());
        group.setPackageCount(asked.getPackageCount());
        group.setStatus(r.status.name());
        group.setAppliedLimit(r.limit);

        Map<List<PackageGenerator.Section>, Integer> firstNo = new HashMap<>();
        for (PackageGenerator.Pack p : r.packages) {
            CoursePackageResponse.Pack pack = toPack(p, reqL, dataOf);
            Integer same = firstNo.get(p.sections);
            if (same == null) firstNo.put(p.sections, p.no);
            pack.setSameAs(same);
            group.getPackages().add(pack);
            for (PackageGenerator.Section section : p.sections) {
                int id = dataOf.get(section).id;
                int[] l = load.get(id);
                if (l == null) {
                    l = new int[2];
                    load.put(id, l);
                }
                l[0]++;
                l[1] += p.size;
            }
        }
        int unplacedStudents = 0;
        for (PackageGenerator.Unplaced u : r.unplaced) unplacedStudents += u.size;
        group.setUnplacedPackages(r.unplaced.size());
        group.setUnplacedStudents(unplacedStudents);
        group.setMessages(messages(asked, r, reqL, unplacedStudents));
        return group;
    }

    private static CoursePackageResponse.Pack toPack(PackageGenerator.Pack p, int reqL,
                                                     Map<PackageGenerator.Section, SectionData> dataOf) {
        CoursePackageResponse.Pack pack = new CoursePackageResponse.Pack();
        pack.setNo(p.no);
        pack.setStudentCount(p.size);
        int[] day = new int[PackageGenerator.DAYS];
        for (PackageGenerator.Section section : p.sections) {
            SectionData data = dataOf.get(section);
            CoursePackageResponse.Section s = new CoursePackageResponse.Section();
            s.setCourseCode(data.courseCode);
            s.setCourseName(data.courseName);
            s.setSectionCode(data.sectionCode);
            for (int d = 0; d < PackageGenerator.DAYS; d++) {
                day[d] |= data.mask[d];
                int m = data.mask[d];
                while (m != 0) {
                    int run = PackageGenerator.lowestRun(m);
                    s.getHours().add(new CoursePackageResponse.Hour(DAY_NAMES[d], start(run), end(run)));
                    m ^= run;
                }
            }
            s.setRooms(new ArrayList<>(data.rooms));
            s.setInstructors(new ArrayList<>(data.instructors));
            pack.getSections().add(s);
        }

        int dayCount = 0, idle = 0, longest = 0;
        for (int d = 0; d < PackageGenerator.DAYS; d++) {
            int m = day[d];
            if (m == 0) continue;
            dayCount++;
            idle += end(m) - start(m) - Integer.bitCount(m);
            while (m != 0) {
                int run = PackageGenerator.lowestRun(m);
                int length = Integer.bitCount(run);
                longest = Math.max(longest, length);
                if (length > reqL) {
                    CoursePackageResponse.LongRun lr = new CoursePackageResponse.LongRun();
                    lr.setDay(DAY_NAMES[d]);
                    lr.setStart(start(run));
                    lr.setEnd(end(run));
                    for (PackageGenerator.Section section : p.sections) {
                        if ((section.mask(d) & run) != 0) lr.getCourseCodes().add(section.course);
                        if ((section.mask(d) & run) == run) lr.setSingleBlock(true);
                    }
                    pack.getLongRuns().add(lr);
                }
                m ^= run;
            }
        }
        pack.setDayCount(dayCount);
        pack.setIdleHours(idle);
        pack.setLongestRun(longest);
        return pack;
    }

    private static int start(int mask) {
        return Integer.numberOfTrailingZeros(mask);
    }

    /** Son saatten sonrası (hariç). */
    private static int end(int mask) {
        return 32 - Integer.numberOfLeadingZeros(mask);
    }

    private static List<String> messages(CoursePackageRequest.Group asked, PackageGenerator.GroupResult r,
                                         int reqL, int unplacedStudents) {
        List<String> result = new ArrayList<>();
        if (r.status == PackageGenerator.Status.LIMIT_RAISED) {
            result.add("En fazla " + reqL + " ders saati üst üste kuralıyla bu derslerden program çıkmıyor. "
                    + "Paketler en fazla " + r.limit
                    + " saat üst üste olacak şekilde hazırlandı; sınırı aşan yerler işaretli.");
            if (!r.removable.isEmpty()) {
                result.add("Şu derslerden biri çıkarılırsa " + reqL + " saat sınırı tutuyor: "
                        + String.join(", ", r.removable) + ".");
            }
            if (!r.proven) {
                result.add("Seçenek sayısı çok fazla olduğu için daha düşük bir sınırın imkânsız olduğu "
                        + "kesinleştirilemedi.");
            }
        } else if (r.status == PackageGenerator.Status.CONFLICT) {
            result.add("Bu dersler birlikte alınamıyor, paket hazırlanamadı.");
            for (String[] pair : r.pairs) {
                result.add(pair[0] + " ile " + pair[1] + ", hangi şubeler seçilirse seçilsin çakışıyor.");
            }
            if (r.pairs.isEmpty()) {
                result.add("Dersler ikişer ikişer uyuyor ama hepsi birden çakışmadan yerleşmiyor.");
            }
            if (!r.removable.isEmpty()) {
                result.add("Şu derslerden biri çıkarılırsa paket hazırlanabilir: "
                        + String.join(", ", r.removable) + ".");
            }
        } else if (r.status == PackageGenerator.Status.GAVE_UP) {
            result.add("Seçenek sayısı çok fazla olduğu için sonuç bulunamadı. "
                    + "Ders sayısını azaltıp yeniden deneyin.");
        }
        if (!r.unplaced.isEmpty()) {
            List<String> full = new ArrayList<>();
            for (String code : asked.getCourseCodes()) {
                for (PackageGenerator.Unplaced u : r.unplaced) {
                    if (u.full.contains(code)) {
                        full.add(code);
                        break;
                    }
                }
            }
            String head = r.unplaced.size() + " paket (" + unplacedStudents + " öğrenci) yerleşmedi: ";
            result.add(full.isEmpty()
                    ? head + "yer kalan şubeler birbiriyle çakışıyor."
                    : head + String.join(", ", full) + " şubelerinde bir paketin tamamına yetecek yer kalmadı. Paketleri küçültmek ya da şube sınırını artırmak işe yarayabilir.");
        }
        return result;
    }
}
