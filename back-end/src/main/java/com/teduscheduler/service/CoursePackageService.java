package com.teduscheduler.service;

import com.teduscheduler.dto.CoursePackageAlternatives;
import com.teduscheduler.dto.CoursePackageAlternativesRequest;
import com.teduscheduler.dto.CoursePackageCourseDto;
import com.teduscheduler.dto.CoursePackageRequest;
import com.teduscheduler.dto.CoursePackageResponse;
import com.teduscheduler.dto.CoursePackageTimeWindow;
import com.teduscheduler.model.SectionCapacity;
import com.teduscheduler.model.Semester;
import com.teduscheduler.repository.CourseRepository;
import com.teduscheduler.repository.SectionCapacityRepository;
import com.teduscheduler.repository.SemesterRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;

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
        boolean outsideWindow;
        Integer capacity; // yalnız kapasiteler kullanılırken dolu
        final int[] mask = new int[PackageGenerator.DAYS];
        final SortedSet<String> rooms = new TreeSet<>();
        final SortedSet<String> instructors = new TreeSet<>();
    }

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private SemesterRepository semesterRepository;

    @Autowired
    private SectionCapacityRepository capacityRepository;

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
        addNames(semesterId, codeList, data);
        CoursePackageTimeWindow window = request.getTimeWindow();
        if (window != null) markOutside(window, data.values());
        boolean useCapacities = Boolean.TRUE.equals(request.getUseCapacities());
        if (useCapacities) addCapacities(semesterId, data.values());

        List<PackageGenerator.Section> input = new ArrayList<>();
        Map<PackageGenerator.Section, SectionData> dataOf = new HashMap<>();
        for (List<SectionData> list : courses.values()) {
            // Aralığa uyan şubesi hiç olmayan ders düşürülmez, bütün şubeleriyle verilir
            boolean anyInside = outsideCount(list) < list.size();
            for (SectionData s : list) {
                if (anyInside && s.outsideWindow) continue;
                PackageGenerator.Section section = new PackageGenerator.Section(s.courseCode, s.sectionCode, s.mask,
                        s.capacity == null ? -1 : s.capacity);
                input.add(section);
                dataOf.put(section, s);
            }
        }
        boolean merge = Boolean.TRUE.equals(request.getMergeSmall());
        int packageSize = merge ? request.getPackageSize() : 0;
        Map<String, Integer> usable = new HashMap<>();
        for (PackageGenerator.Section section : input) usable.merge(section.course, 1, Integer::sum);
        // ders → kullanılabilir şubelerin geçerli sınırı (null: sınırsız)
        Map<String, List<Integer>> effective = new HashMap<>();
        for (PackageGenerator.Section section : input) {
            Integer typed = caps.get(section.course);
            effective.computeIfAbsent(section.course, x -> new ArrayList<>())
                    .add(typed != null ? typed : dataOf.get(section).capacity);
        }
        List<PackageGenerator.Group> groups = new ArrayList<>();
        List<String> countNotes = new ArrayList<>();
        int totalPackages = 0;
        for (CoursePackageRequest.Group g : request.getGroups()) {
            PackageGenerator.Group group;
            String note = null;
            if (merge && g.getPackageCount() == null) {
                // otomatik sayı: yalnız bölünerek tutturulabilecek sınırlar paketi küçültür
                int n = g.getStudentCount();
                int each = packageSize;
                String decider = null;
                for (String code : g.getCourseCodes()) {
                    if (useCapacities) {
                        int size = fittingSize(effective.get(code), n, packageSize);
                        if (size < each) {
                            each = size;
                            decider = code;
                        }
                        continue;
                    }
                    Integer cap = caps.get(code);
                    if (cap != null && cap < each && parts(n, cap) <= usable.get(code)) {
                        each = cap;
                        decider = code;
                    }
                }
                int k = parts(n, each);
                check(k <= 100, name(g) + ": 100'den çok paket çıkıyor.");
                if (k > parts(n, packageSize)) {
                    note = "Paket sayısını " + decider + " belirledi: "
                            + (caps.get(decider) != null ? "şube başına en çok " + each + " öğrenci"
                            : "en uygun şube kapasitesi " + each)
                            + " olduğu için " + n + " öğrenci " + k + " pakete bölündü.";
                }
                group = new PackageGenerator.Group(g.getKey(), g.getCourseCodes(), n, k, each);
            } else {
                group = new PackageGenerator.Group(g.getKey(), g.getCourseCodes(),
                        g.getStudentCount(), g.getPackageCount());
            }
            totalPackages += group.packages;
            groups.add(group);
            countNotes.add(note);
        }
        check(totalPackages <= 300, "Toplam paket sayısı en fazla 300 olabilir.");
        List<PackageGenerator.GroupResult> results = PackageGenerator.generate(input, groups, reqL, caps,
                new PackageGenerator.Options(merge, packageSize,
                        limit(request.getMaxGapHours()), limit(request.getMaxIdleHours())));
        boolean gapLimits = request.getMaxGapHours() != null || request.getMaxIdleHours() != null;

        CoursePackageResponse response = new CoursePackageResponse();
        response.setSemesterName(semester.getSemesterName());
        response.setMaxConsecutiveHours(reqL);
        response.setTimeWindow(window);
        response.setUseCapacities(useCapacities);
        response.setMaxGapHours(request.getMaxGapHours());
        response.setMaxIdleHours(request.getMaxIdleHours());
        if (merge) {
            response.setMergeSmall(true);
            response.setPackageSize(packageSize);
        }
        Map<String, String> labels = new HashMap<>();
        for (CoursePackageRequest.Group g : request.getGroups()) labels.put(g.getKey(), name(g));
        Map<PackageGenerator.Shared, Set<Integer>> counted = new HashMap<>();
        Map<Integer, int[]> load = new HashMap<>(); // şube → [paket, öğrenci]
        SortedSet<String> usedCourses = new TreeSet<>();
        for (int i = 0; i < results.size(); i++) {
            CoursePackageRequest.Group asked = request.getGroups().get(i);
            PackageGenerator.GroupResult r = results.get(i);
            CoursePackageResponse.Group group =
                    toGroup(asked, groups.get(i).packages, r, reqL, dataOf, load, labels, counted);
            if (gapLimits) {
                for (CoursePackageResponse.Pack pack : group.getPackages()) addLongestGap(pack);
            }
            addWindowTexts(group, asked, r, courses);
            if (r.limit > 0 && countNotes.get(i) != null) group.getNotes().add(countNotes.get(i));
            response.getGroups().add(group);
            if (r.limit > 0) usedCourses.addAll(asked.getCourseCodes());
        }
        // sınır aşımı ancak bütün grupların yükü toplanınca bilinir
        if (merge) {
            for (int i = 0; i < results.size(); i++) {
                addCapText(response.getGroups().get(i), request.getGroups().get(i), results.get(i),
                        courses, dataOf, load, caps);
            }
        }
        for (String code : usedCourses) {
            response.getSectionUsage().add(usage(code, courses.get(code), caps.get(code), x -> load.get(x.id)));
        }
        return response;
    }

    // ---- alternatifler ----

    private static final String STALE = "Ekrandaki paketler güncel ders listesine uymuyor. Paketleri yeniden üretin.";
    private static final String NO_PACKAGE = "Önerilecek paket bulunamadı.";

    /** Gösterilen sonuçtaki bir paket ve grubu. */
    private static final class Shown {
        final CoursePackageResponse.Group group;
        final CoursePackageResponse.Pack pack;
        final List<SectionData> sections = new ArrayList<>(); // paketteki sırayla
        final List<String> courses = new ArrayList<>();
        int cohort;

        Shown(CoursePackageResponse.Group group, CoursePackageResponse.Pack pack) {
            this.group = group;
            this.pack = pack;
        }
    }

    public CoursePackageAlternatives alternatives(CoursePackageAlternativesRequest request) {
        check(request != null, "İstek boş.");
        parseSemester(request.getSemester());
        CoursePackageResponse result = request.getResult();
        List<Shown> shown = new ArrayList<>();
        Shown target = null;
        SortedSet<String> codes = new TreeSet<>();
        if (result != null && result.getGroups() != null) {
            for (CoursePackageResponse.Group g : result.getGroups()) {
                if (g == null || g.getPackages() == null) continue;
                for (CoursePackageResponse.Pack p : g.getPackages()) {
                    if (p == null) continue;
                    Shown item = new Shown(g, p);
                    shown.add(item);
                    if (target == null && g.getKey() != null && g.getKey().equals(request.getGroupKey())
                            && request.getPackageNo() != null && request.getPackageNo() == p.getNo()) {
                        target = item;
                    }
                    if (p.getSections() == null) continue;
                    for (CoursePackageResponse.Section section : p.getSections()) {
                        if (section != null && !blank(section.getCourseCode())) codes.add(section.getCourseCode());
                    }
                }
            }
        }
        check(target != null && target.pack.getSections() != null && !target.pack.getSections().isEmpty(),
                NO_PACKAGE);
        check(!outside(result.getMaxConsecutiveHours(), 1, 12),
                "Üst üste ders saati sınırı 1 ile 12 arasında olmalı.");
        CoursePackageTimeWindow window = result.getTimeWindow();
        if (window != null) validate(window);
        validateGaps(result.getMaxGapHours(), result.getMaxIdleHours());

        int semesterId = requireSemester(request.getSemester()).getId();
        check(!codes.isEmpty(), STALE);
        List<String> codeList = new ArrayList<>(codes);
        Map<Integer, SectionData> data = sections(courseRepository.findSectionHourRowsByCodes(semesterId, codeList));
        addNames(semesterId, codeList, data);
        if (window != null) markOutside(window, data.values());
        if (result.isUseCapacities()) addCapacities(result, data.values());

        SortedMap<String, List<SectionData>> courses = byCourse(data.values());
        Map<String, SectionData> byCode = new HashMap<>();
        Map<SectionData, PackageAlternatives.Section> input = new LinkedHashMap<>();
        Map<PackageAlternatives.Section, SectionData> dataOfInput = new HashMap<>();
        Map<SectionData, PackageGenerator.Section> built = new HashMap<>();
        Map<PackageGenerator.Section, SectionData> dataOf = new HashMap<>();
        for (List<SectionData> list : courses.values()) {
            boolean anyInside = outsideCount(list) < list.size();
            for (SectionData s : list) {
                byCode.putIfAbsent(s.sectionCode, s);
                PackageAlternatives.Section section = new PackageAlternatives.Section(s.courseCode, s.sectionCode,
                        s.mask, !anyInside || !s.outsideWindow, s.capacity == null ? -1 : s.capacity);
                input.put(s, section);
                dataOfInput.put(section, s);
                PackageGenerator.Section packed =
                        new PackageGenerator.Section(s.courseCode, s.sectionCode, s.mask);
                built.put(s, packed);
                dataOf.put(packed, s);
            }
        }

        List<List<Shown>> cohorts = cohorts(shown, byCode);
        List<PackageAlternatives.Cohort> units = new ArrayList<>();
        for (List<Shown> cohort : cohorts) {
            List<PackageAlternatives.Member> members = new ArrayList<>();
            Map<String, PackageAlternatives.Section> taken = new HashMap<>();
            for (Shown item : cohort) {
                members.add(new PackageAlternatives.Member(item.courses, item.pack.getStudentCount(),
                        item.group.getAppliedLimit()));
                for (SectionData s : item.sections) {
                    PackageAlternatives.Section section = input.get(s);
                    PackageAlternatives.Section previous = taken.put(s.courseCode, section);
                    check(previous == null || previous == section, STALE);
                }
            }
            units.add(new PackageAlternatives.Cohort(members, taken));
        }
        Map<String, Integer> caps = new HashMap<>();
        if (result.getSectionUsage() != null) {
            for (CoursePackageResponse.CourseUsage usage : result.getSectionUsage()) {
                if (usage != null && usage.getCap() != null) caps.put(usage.getCourseCode(), usage.getCap());
            }
        }

        CoursePackageAlternatives response = new CoursePackageAlternatives();
        response.setGroupKey(request.getGroupKey());
        response.setPackageNo(request.getPackageNo());
        for (PackageAlternatives.Scenario found : PackageAlternatives.suggest(new ArrayList<>(input.values()),
                units, target.cohort, new HashSet<>(target.courses), caps,
                limit(result.getMaxGapHours()), limit(result.getMaxIdleHours()))) {
            // paket sırası → yeni şubeler; takasta karşı paket hedefin eskilerini alır
            Map<String, SectionData> mine = new HashMap<>();
            Map<String, SectionData> theirs = new HashMap<>();
            for (Map.Entry<String, PackageAlternatives.Section> e : found.target.entrySet()) {
                mine.put(e.getKey(), dataOfInput.get(e.getValue()));
                for (Shown item : cohorts.get(target.cohort)) {
                    int at = item.courses.indexOf(e.getKey());
                    if (at >= 0) theirs.put(e.getKey(), item.sections.get(at));
                }
            }
            List<String> touched = new ArrayList<>(found.courses);
            if (found.extra != null) {
                (found.extraIn == PackageAlternatives.Side.TARGET ? mine : theirs)
                        .put(found.extraCourse, dataOfInput.get(found.extra));
                touched.add(found.extraCourse);
            }
            Map<Integer, Map<String, SectionData>> changed = new HashMap<>();
            changed.put(target.cohort, mine);
            if (found.other >= 0) changed.put(found.other, theirs);

            CoursePackageAlternatives.Scenario scenario = new CoursePackageAlternatives.Scenario();
            scenario.setNo(response.getScenarios().size() + 1);
            scenario.setType(found.type.name());
            scenario.setCourseCodes(new ArrayList<>(found.courses));
            if (found.extra != null) {
                scenario.getExtraCourses().add(found.extraCourse);
                scenario.setExtraIn(found.extraIn.name());
            }
            List<Shown> order = new ArrayList<>();
            order.add(target);
            for (Shown item : cohorts.get(target.cohort)) {
                if (item != target) order.add(item);
            }
            if (found.other >= 0) order.addAll(cohorts.get(found.other));
            for (Shown item : order) {
                CoursePackageAlternatives.Change change =
                        change(item, changed.get(item.cohort), result.getMaxConsecutiveHours(), built, dataOf);
                if (change.getChangedCourses().isEmpty()) continue;
                if (result.getMaxGapHours() != null || result.getMaxIdleHours() != null) {
                    addLongestGap(change.getBefore());
                    addLongestGap(change.getAfter());
                }
                change.setTarget(item == target);
                scenario.getChanges().add(change);
            }
            for (String code : touched) {
                scenario.getSectionUsage().add(usageAfter(code, courses.get(code), cohorts, changed, caps.get(code)));
            }
            response.getScenarios().add(scenario);
        }
        return response;
    }

    /** Alternatiflerde kapasite ekrandaki sonuçtan gelir: öneriler gösterilen sayılarla tutarlı kalsın. */
    private static void addCapacities(CoursePackageResponse result, Collection<SectionData> sections) {
        Map<String, Integer> posted = new HashMap<>();
        if (result.getSectionUsage() != null) {
            for (CoursePackageResponse.CourseUsage usage : result.getSectionUsage()) {
                if (usage == null || usage.getSections() == null) continue;
                for (CoursePackageResponse.SectionLoad s : usage.getSections()) {
                    if (s != null) posted.put(s.getSectionCode(), s.getCapacity());
                }
            }
        }
        for (SectionData s : sections) s.capacity = posted.get(s.sectionCode);
    }

    /** Ortak paketin üyeleri bir arada; sıra, ilk üyenin sonuçtaki yeri. Paket şubeleri de burada eşlenir. */
    private static List<List<Shown>> cohorts(List<Shown> shown, Map<String, SectionData> byCode) {
        List<List<Shown>> result = new ArrayList<>();
        Map<Integer, Integer> shared = new HashMap<>();
        for (Shown item : shown) {
            check(item.pack.getSections() != null, STALE);
            for (CoursePackageResponse.Section section : item.pack.getSections()) {
                SectionData s = section == null ? null : byCode.get(section.getSectionCode());
                check(s != null && s.courseCode.equals(section.getCourseCode())
                        && !item.courses.contains(s.courseCode), STALE);
                item.sections.add(s);
                item.courses.add(s.courseCode);
            }
            CoursePackageResponse.Shared of = item.pack.getShared();
            Integer index = of == null ? null : shared.get(of.getNo());
            if (index == null) {
                index = result.size();
                result.add(new ArrayList<>());
                if (of != null) shared.put(of.getNo(), index);
            }
            item.cohort = index;
            result.get(index).add(item);
        }
        // aynı numara ilgisiz paketlerde yinelenmesin: üye listesi paketlerle birebir olmalı
        for (List<Shown> cohort : result) {
            if (cohort.get(0).pack.getShared() == null) continue;
            Set<String> present = new HashSet<>();
            for (Shown item : cohort) present.add(item.group.getKey() + "\n" + item.pack.getNo());
            for (Shown item : cohort) {
                List<CoursePackageResponse.Member> members = item.pack.getShared().getMembers();
                check(members != null && members.size() == cohort.size(), STALE);
                Set<String> listed = new HashSet<>();
                for (CoursePackageResponse.Member m : members) {
                    check(m != null, STALE);
                    listed.add(m.getKey() + "\n" + m.getPackageNo());
                }
                check(listed.equals(present), STALE);
            }
        }
        return result;
    }

    private static CoursePackageAlternatives.Change change(Shown item, Map<String, SectionData> replaced, int reqL,
                                                           Map<SectionData, PackageGenerator.Section> built,
                                                           Map<PackageGenerator.Section, SectionData> dataOf) {
        CoursePackageAlternatives.Change change = new CoursePackageAlternatives.Change();
        change.setGroupKey(item.group.getKey());
        change.setLabel(item.group.getLabel());
        change.setPackageNo(item.pack.getNo());
        List<PackageGenerator.Section> before = new ArrayList<>();
        List<PackageGenerator.Section> after = new ArrayList<>();
        for (SectionData s : item.sections) {
            SectionData next = replaced.get(s.courseCode);
            before.add(built.get(s));
            after.add(built.get(next == null ? s : next));
            if (next != null) change.getChangedCourses().add(s.courseCode);
        }
        change.setBefore(shownPack(item.pack, before, reqL, dataOf));
        change.setAfter(shownPack(item.pack, after, reqL, dataOf));
        return change;
    }

    private static CoursePackageResponse.Pack shownPack(CoursePackageResponse.Pack posted,
                                                        List<PackageGenerator.Section> sections, int reqL,
                                                        Map<PackageGenerator.Section, SectionData> dataOf) {
        CoursePackageResponse.Pack pack = toPack(
                new PackageGenerator.Pack(posted.getNo(), posted.getStudentCount(), sections, null), reqL, dataOf);
        pack.setShared(posted.getShared());
        return pack;
    }

    /** Öneri uygulanınca dersin şube yükleri; ortak paket şube başına bir kez sayılır. */
    private static CoursePackageResponse.CourseUsage usageAfter(String code, List<SectionData> sections,
                                                                List<List<Shown>> cohorts,
                                                                Map<Integer, Map<String, SectionData>> changed,
                                                                Integer cap) {
        Map<SectionData, int[]> load = new HashMap<>(); // şube → [paket, öğrenci]
        for (int c = 0; c < cohorts.size(); c++) {
            Map<String, SectionData> replaced = changed.get(c);
            Set<SectionData> counted = new HashSet<>();
            for (Shown item : cohorts.get(c)) {
                int at = item.courses.indexOf(code);
                if (at < 0) continue;
                SectionData s = replaced != null && replaced.containsKey(code)
                        ? replaced.get(code) : item.sections.get(at);
                int[] l = load.computeIfAbsent(s, x -> new int[2]);
                if (counted.add(s)) l[0]++;
                l[1] += item.pack.getStudentCount();
            }
        }
        return usage(code, sections, cap, load::get);
    }

    private static CoursePackageResponse.CourseUsage usage(String code, List<SectionData> sections, Integer cap,
                                                           Function<SectionData, int[]> load) {
        CoursePackageResponse.CourseUsage usage = new CoursePackageResponse.CourseUsage();
        usage.setCourseCode(code);
        usage.setCourseName(sections.get(0).courseName);
        usage.setCap(cap);
        int total = 0;
        for (SectionData s : sections) {
            int[] l = load.apply(s);
            CoursePackageResponse.SectionLoad sl = new CoursePackageResponse.SectionLoad();
            sl.setSectionCode(s.sectionCode);
            sl.setPackages(l == null ? 0 : l[0]);
            sl.setStudents(l == null ? 0 : l[1]);
            sl.setOutsideWindow(s.outsideWindow);
            sl.setCapacity(s.capacity);
            total += sl.getStudents();
            usage.getSections().add(sl);
        }
        usage.setTotalStudents(total);
        return usage;
    }

    // ---- zaman aralığı ----

    private static void markOutside(CoursePackageTimeWindow window, Collection<SectionData> sections) {
        int[] allowed = allowedMask(window);
        for (SectionData s : sections) {
            for (int d = 0; d < PackageGenerator.DAYS; d++) {
                if ((s.mask[d] & ~allowed[d]) != 0) s.outsideWindow = true;
            }
        }
    }

    /** Gün başına izin verilen saatler; bit h = h saati. */
    private static int[] allowedMask(CoursePackageTimeWindow window) {
        int[] allowed = new int[PackageGenerator.DAYS];
        for (String day : window.getDays()) {
            allowed[Arrays.asList(DAY_NAMES).indexOf(day)] = hourBits(window.getStart(), window.getEnd());
        }
        if (window.getBlocked() != null) {
            for (CoursePackageTimeWindow.Blocked b : window.getBlocked()) {
                allowed[Arrays.asList(DAY_NAMES).indexOf(b.getDay())] &= ~hourBits(b.getStart(), b.getEnd());
            }
        }
        return allowed;
    }

    /** [start, end) saatlerinin bitleri. */
    private static int hourBits(int start, int end) {
        return ((1 << end) - 1) & ~((1 << start) - 1);
    }

    private static int outsideCount(List<SectionData> sections) {
        int count = 0;
        for (SectionData s : sections) {
            if (s.outsideWindow) count++;
        }
        return count;
    }

    private static void addWindowTexts(CoursePackageResponse.Group group, CoursePackageRequest.Group asked,
                                       PackageGenerator.GroupResult r,
                                       Map<String, List<SectionData>> courses) {
        List<String> onlyOutside = new ArrayList<>();
        List<String> excluded = new ArrayList<>();
        for (String code : asked.getCourseCodes()) {
            List<SectionData> list = courses.get(code);
            int count = outsideCount(list);
            if (count == list.size()) onlyOutside.add(code);
            else if (count > 0) excluded.add(code + " (" + count + ")");
        }
        if (r.limit > 0 && !onlyOutside.isEmpty()) {
            group.getNotes().add("Yalnız belirlediğiniz ders saatlerinin dışında açılmış: "
                    + String.join(", ", onlyOutside)
                    + ". Pakete yine de kondu ve işaretlendi; istemezseniz dersi listeden çıkarın.");
        }
        if ((r.status != PackageGenerator.Status.OK || !r.unplaced.isEmpty()) && !excluded.isEmpty()) {
            group.getMessages().add("Ders saatlerinin dışında kaldığı için kullanılmayan şubeler var: "
                    + String.join(", ", excluded) + ". Saat aralığını genişletmek işe yarayabilir.");
        }
    }

    private static int limit(Integer hours) {
        return hours == null ? -1 : hours;
    }

    /** Paketteki en uzun ders arası; saatler gösterilen şubelerden. */
    private static void addLongestGap(CoursePackageResponse.Pack pack) {
        int[] day = new int[PackageGenerator.DAYS];
        for (CoursePackageResponse.Section s : pack.getSections()) {
            for (CoursePackageResponse.Hour h : s.getHours()) {
                day[Arrays.asList(DAY_NAMES).indexOf(h.getDay())] |= hourBits(h.getStart(), h.getEnd());
            }
        }
        int longest = 0;
        for (int m : day) {
            int previousEnd = -1;
            while (m != 0) {
                int run = PackageGenerator.lowestRun(m);
                if (previousEnd >= 0) longest = Math.max(longest, start(run) - previousEnd);
                previousEnd = end(run);
                m ^= run;
            }
        }
        pack.setLongestGap(longest);
    }

    private static void validateGaps(Integer gap, Integer idle) {
        check(gap == null || !outside(gap, 0, 12), "Üst üste boşluk sınırı 0 ile 12 saat arasında olmalı.");
        check(idle == null || !outside(idle, 0, 60), "Haftalık toplam boşluk sınırı 0 ile 60 saat arasında olmalı.");
    }

    private static int parts(int students, int size) {
        return (students + size - 1) / size;
    }

    /** n öğrencinin paketlere bölünüp şubelere sığabildiği en büyük paket boyu; yoksa size (ders paketi küçültmez). */
    private static int fittingSize(List<Integer> caps, int students, int size) {
        SortedSet<Integer> candidates = new TreeSet<>(Collections.reverseOrder());
        candidates.add(size);
        for (Integer cap : caps) {
            if (cap != null && cap <= size) candidates.add(cap);
        }
        for (int z : candidates) {
            long slots = 0;
            for (Integer cap : caps) slots += cap == null ? students : cap / z;
            if (slots >= parts(students, z)) return z;
        }
        return size;
    }

    private static void addCapText(CoursePackageResponse.Group group, CoursePackageRequest.Group asked,
                                   PackageGenerator.GroupResult r, Map<String, List<SectionData>> courses,
                                   Map<PackageGenerator.Section, SectionData> dataOf,
                                   Map<Integer, int[]> load, Map<String, Integer> caps) {
        Set<Integer> used = new HashSet<>();
        for (PackageGenerator.Pack p : r.packages) {
            for (PackageGenerator.Section section : p.sections) used.add(dataOf.get(section).id);
        }
        List<String> over = new ArrayList<>();
        for (String code : asked.getCourseCodes()) {
            Integer cap = caps.get(code);
            if (cap == null) continue;
            for (SectionData s : courses.get(code)) {
                if (used.contains(s.id) && load.get(s.id)[1] > cap) {
                    over.add(s.sectionCode + " (" + load.get(s.id)[1] + " öğrenci, sınır " + cap + ")");
                }
            }
        }
        if (!over.isEmpty()) {
            group.getMessages().add("Şube sınırı aşıldı: " + String.join(", ", over)
                    + ". Bölüm bölünmesin diye paket sayısı artırılmadı.");
        }
    }

    // ---- veri ----

    /** "yıl-kod" ilk "-" işaretinden bölünür. */
    static String[] parseSemester(String value) {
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

    private void addCapacities(int semesterId, Collection<SectionData> sections) {
        Map<String, Integer> stored = new HashMap<>();
        for (SectionCapacity c : capacityRepository.findBySemesterId(semesterId)) {
            stored.put(c.getSectionCode(), c.getCapacity());
        }
        for (SectionData s : sections) s.capacity = stored.get(SectionCapacityParser.normalize(s.sectionCode));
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

    private void addNames(int semesterId, List<String> codeList, Map<Integer, SectionData> data) {
        for (Object[] row : courseRepository.findSectionRoomRows(semesterId, codeList)) {
            SectionData s = data.get(number(row[0]));
            if (s != null) addName(s.rooms, row[1]);
        }
        for (Object[] row : courseRepository.findSectionInstructorRows(semesterId, codeList)) {
            SectionData s = data.get(number(row[0]));
            if (s != null) addName(s.instructors, row[1]);
        }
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

    private static void validate(CoursePackageTimeWindow window) {
        List<String> known = Arrays.asList(DAY_NAMES);
        List<String> days = window.getDays();
        check(days != null && !days.isEmpty() && known.containsAll(days)
                && new HashSet<>(days).size() == days.size(), "Derslerin konulabildiği en az bir gün seçin.");
        check(validHours(window.getStart(), window.getEnd()), "Ders saatlerinin bitişi başlangıcından sonra olmalı.");
        List<CoursePackageTimeWindow.Blocked> blocked = window.getBlocked();
        if (blocked == null) return;
        check(blocked.size() <= 50, "Ders konmayan aralık sayısı en fazla 50 olabilir.");
        for (CoursePackageTimeWindow.Blocked b : blocked) {
            check(b != null && known.contains(b.getDay()) && validHours(b.getStart(), b.getEnd()),
                    "Ders konmayan aralığın bitişi başlangıcından sonra olmalı.");
        }
    }

    private static boolean validHours(Integer start, Integer end) {
        return start != null && end != null && start >= 0 && start < end && end <= 24;
    }

    private static void validate(CoursePackageRequest request) {
        check(request != null, "İstek boş.");
        parseSemester(request.getSemester());
        check(!outside(request.getMaxConsecutiveHours(), 1, 12),
                "Üst üste ders saati sınırı 1 ile 12 arasında olmalı.");
        if (request.getTimeWindow() != null) validate(request.getTimeWindow());
        validateGaps(request.getMaxGapHours(), request.getMaxIdleHours());
        List<CoursePackageRequest.Group> groups = request.getGroups();
        check(groups != null && !groups.isEmpty() && groups.size() <= 60, "Grup sayısı 1 ile 60 arasında olmalı.");

        boolean merge = Boolean.TRUE.equals(request.getMergeSmall());
        if (merge) {
            check(!outside(request.getPackageSize(), 1, 5000),
                    "Bir paketteki öğrenci sayısı 1 ile 5000 arasında olmalı.");
        }
        Set<String> keys = new HashSet<>();
        int totalPackages = 0;
        for (int i = 0; i < groups.size(); i++) {
            CoursePackageRequest.Group g = groups.get(i);
            check(g != null, (i + 1) + ". grup boş.");
            String label = !blank(g.getLabel()) ? g.getLabel() : !blank(g.getKey()) ? g.getKey() : (i + 1) + ". grup";
            check(!blank(g.getKey()), label + ": grup anahtarı boş.");
            check(keys.add(g.getKey()), label + ": grup anahtarı birden fazla grupta kullanılmış.");
            check(!outside(g.getStudentCount(), 1, 5000), label + ": öğrenci sayısı 1 ile 5000 arasında olmalı.");
            // birleştirmede boş paket sayısı "otomatik" demek; o sayı veriler okununca hesaplanır
            if (!merge || g.getPackageCount() != null) {
                check(!outside(g.getPackageCount(), 1, 100), label + ": paket sayısı 1 ile 100 arasında olmalı.");
                check(g.getPackageCount() <= g.getStudentCount(),
                        label + ": paket sayısı öğrenci sayısından büyük olamaz.");
                totalPackages += g.getPackageCount();
            }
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

    private static CoursePackageResponse.Group toGroup(CoursePackageRequest.Group asked, int packageCount,
                                                       PackageGenerator.GroupResult r, int reqL,
                                                       Map<PackageGenerator.Section, SectionData> dataOf,
                                                       Map<Integer, int[]> load, Map<String, String> labels,
                                                       Map<PackageGenerator.Shared, Set<Integer>> counted) {
        CoursePackageResponse.Group group = new CoursePackageResponse.Group();
        group.setKey(asked.getKey());
        group.setLabel(name(asked));
        group.setStudentCount(asked.getStudentCount());
        group.setPackageCount(packageCount);
        group.setStatus(r.status.name());
        group.setAppliedLimit(r.limit);

        Map<List<PackageGenerator.Section>, Integer> firstNo = new HashMap<>();
        for (PackageGenerator.Pack p : r.packages) {
            CoursePackageResponse.Pack pack = toPack(p, reqL, dataOf);
            Integer same = firstNo.get(p.sections);
            if (same == null) firstNo.put(p.sections, p.no);
            pack.setSameAs(same);
            if (p.shared != null) pack.setShared(toShared(p.shared, labels));
            group.getPackages().add(pack);
            for (PackageGenerator.Section section : p.sections) {
                int id = dataOf.get(section).id;
                int[] l = load.get(id);
                if (l == null) {
                    l = new int[2];
                    load.put(id, l);
                }
                // ortak paket şube başına bir kez sayılır, öğrencileri üye üye eklenir
                if (p.shared == null || counted.computeIfAbsent(p.shared, x -> new HashSet<>()).add(id)) l[0]++;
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

    private static CoursePackageResponse.Shared toShared(PackageGenerator.Shared shared,
                                                         Map<String, String> labels) {
        CoursePackageResponse.Shared result = new CoursePackageResponse.Shared();
        result.setNo(shared.no);
        result.setTotalStudents(shared.students);
        result.setCommonCourses(new ArrayList<>(shared.commonCourses));
        for (PackageGenerator.Member m : shared.members) {
            CoursePackageResponse.Member member = new CoursePackageResponse.Member();
            member.setKey(m.key);
            member.setLabel(labels.get(m.key));
            member.setStudentCount(m.students);
            member.setPackageNo(m.packageNo);
            result.getMembers().add(member);
        }
        return result;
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
            s.setOutsideWindow(data.outsideWindow);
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
