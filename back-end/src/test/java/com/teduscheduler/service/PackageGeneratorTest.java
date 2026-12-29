package com.teduscheduler.service;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.Assert.*;

public class PackageGeneratorTest {

    private static final List<String> DAYS = Arrays.asList("Mo", "Tu", "We", "Th", "Fr", "Sat", "Sun");

    /** Saat biçimi "Mo 9-11" (bitiş hariç). */
    private static PackageGenerator.Section sec(String course, String code, String... hours) {
        int[] mask = new int[PackageGenerator.DAYS];
        for (String hour : hours) {
            String[] dayAndRange = hour.split(" ");
            String[] range = dayAndRange[1].split("-");
            for (int h = Integer.parseInt(range[0]); h < Integer.parseInt(range[1]); h++) {
                mask[DAYS.indexOf(dayAndRange[0])] |= 1 << h;
            }
        }
        return new PackageGenerator.Section(course, course + "_" + code, mask);
    }

    private static PackageGenerator.Group group(int students, int packages, String... courses) {
        return new PackageGenerator.Group("g", Arrays.asList(courses), students, packages);
    }

    private static PackageGenerator.GroupResult run(List<PackageGenerator.Section> sections,
                                                    PackageGenerator.Group group, int limit) {
        return PackageGenerator.generate(sections, Collections.singletonList(group), limit,
                Collections.<String, Integer>emptyMap()).get(0);
    }

    private static List<String> codes(PackageGenerator.Pack pack) {
        List<String> result = new ArrayList<>();
        for (PackageGenerator.Section s : pack.sections) result.add(s.code);
        return result;
    }

    @Test
    public void runOfExactlyTheLimitPasses() {
        PackageGenerator.GroupResult r = run(Arrays.asList(sec("A", "01", "Mo 9-11"), sec("B", "01", "Mo 11-12")),
                group(10, 1, "A", "B"), 3);
        assertEquals(PackageGenerator.Status.OK, r.status);
        assertEquals(3, r.limit);
        assertEquals(1, r.packages.size());
    }

    @Test
    public void oneHourOverTheLimitRaisesIt() {
        PackageGenerator.GroupResult r = run(Arrays.asList(sec("A", "01", "Mo 9-11"), sec("B", "01", "Mo 11-13")),
                group(10, 1, "A", "B"), 3);
        assertEquals(PackageGenerator.Status.LIMIT_RAISED, r.status);
        assertEquals(4, r.limit);
        assertTrue(r.proven);
        assertEquals(Arrays.asList("A", "B"), r.removable);
        assertEquals(1, r.packages.size());
    }

    @Test
    public void singleBlockLongerThanLimitIsAcceptedAlone() {
        PackageGenerator.GroupResult r = run(Collections.singletonList(sec("A", "01", "Mo 9-14")),
                group(10, 1, "A"), 3);
        assertEquals(PackageGenerator.Status.OK, r.status);
        assertEquals(3, r.limit);
        assertEquals(1, r.packages.size());
    }

    @Test
    public void nothingTouchesALongSingleBlock() {
        PackageGenerator.GroupResult free = run(Arrays.asList(sec("A", "01", "Mo 9-14"),
                sec("B", "01", "Mo 14-15"), sec("B", "02", "Mo 15-16")), group(10, 2, "A", "B"), 3);
        assertEquals(PackageGenerator.Status.OK, free.status);
        for (PackageGenerator.Pack p : free.packages) assertEquals(Arrays.asList("A_01", "B_02"), codes(p));

        PackageGenerator.GroupResult forced = run(Arrays.asList(sec("A", "01", "Mo 9-14"), sec("B", "01", "Mo 14-15")),
                group(10, 1, "A", "B"), 3);
        assertEquals(PackageGenerator.Status.LIMIT_RAISED, forced.status);
        assertEquals(6, forced.limit);
    }

    @Test
    public void hourlessSectionNeverConflicts() {
        PackageGenerator.GroupResult r = run(Arrays.asList(sec("A", "01"), sec("B", "01", "Mo 9-11")),
                group(10, 1, "B", "A"), 3);
        assertEquals(PackageGenerator.Status.OK, r.status);
        assertEquals(Arrays.asList("B_01", "A_01"), codes(r.packages.get(0)));
    }

    private static List<PackageGenerator.Section> mixed() {
        return Arrays.asList(
                sec("A", "01", "Mo 9-11"), sec("A", "02", "Tu 9-11"),
                sec("B", "01", "Mo 10-12"), sec("B", "02", "We 9-11"),
                sec("C", "01", "Tu 10-12"), sec("C", "02", "Mo 9-10"));
    }

    @Test
    public void packagesNeverOverlap() {
        PackageGenerator.GroupResult r = run(mixed(), group(60, 6, "A", "B", "C"), 3);
        assertEquals(6, r.packages.size());
        for (PackageGenerator.Pack p : r.packages) {
            assertEquals(3, p.sections.size());
            for (int d = 0; d < PackageGenerator.DAYS; d++) {
                int seen = 0;
                for (PackageGenerator.Section s : p.sections) {
                    assertEquals(0, seen & s.mask(d));
                    seen |= s.mask(d);
                }
            }
        }
    }

    @Test
    public void alwaysCollidingPairIsNamed() {
        PackageGenerator.GroupResult r = run(Arrays.asList(sec("A", "01", "Mo 9-11"), sec("B", "01", "Mo 10-12"),
                sec("C", "01", "Tu 9-10")), group(10, 2, "A", "B", "C"), 3);
        assertEquals(PackageGenerator.Status.CONFLICT, r.status);
        assertEquals(0, r.limit);
        assertEquals(1, r.pairs.size());
        assertArrayEquals(new String[]{"A", "B"}, r.pairs.get(0));
        assertEquals(Arrays.asList("A", "B"), r.removable);
        assertTrue(r.packages.isEmpty());
        assertTrue(r.unplaced.isEmpty());
    }

    @Test
    public void pairwiseFitButNotTogether() {
        List<PackageGenerator.Section> sections = new ArrayList<>();
        for (String course : Arrays.asList("A", "B", "C")) {
            sections.add(sec(course, "01", "Mo 9-10"));
            sections.add(sec(course, "02", "Tu 9-10"));
        }
        PackageGenerator.GroupResult r = run(sections, group(10, 1, "A", "B", "C"), 3);
        assertEquals(PackageGenerator.Status.CONFLICT, r.status);
        assertTrue(r.pairs.isEmpty());
        assertEquals(Arrays.asList("A", "B", "C"), r.removable);
    }

    @Test
    public void identicalHourSectionsShareTheLoad() {
        PackageGenerator.GroupResult r = run(Arrays.asList(sec("A", "01", "Mo 9-11"), sec("A", "02", "Mo 9-11")),
                group(20, 4, "A"), 3);
        Map<String, Integer> load = new HashMap<>();
        for (PackageGenerator.Pack p : r.packages) load.merge(p.sections.get(0).code, p.size, Integer::sum);
        assertEquals(Integer.valueOf(10), load.get("A_01"));
        assertEquals(Integer.valueOf(10), load.get("A_02"));
    }

    @Test
    public void capIsNeverExceededAndUnplacedReported() {
        PackageGenerator.GroupResult r = PackageGenerator.generate(
                Collections.singletonList(sec("A", "01", "Mo 9-11")),
                Collections.singletonList(group(30, 3, "A")), 3, Collections.singletonMap("A", 10)).get(0);
        assertEquals(1, r.packages.size());
        assertEquals(3, r.packages.get(0).no);
        assertEquals(10, r.packages.get(0).size);
        assertEquals(2, r.unplaced.size());
        assertEquals(1, r.unplaced.get(0).no);
        assertEquals(2, r.unplaced.get(1).no);
        assertEquals(Collections.singletonList("A"), r.unplaced.get(0).full);
    }

    @Test
    public void packageSizesDifferByAtMostOne() {
        PackageGenerator.GroupResult r = run(mixed(), group(23, 5, "A", "B"), 3);
        List<Integer> sizes = new ArrayList<>();
        for (PackageGenerator.Pack p : r.packages) sizes.add(p.size);
        assertEquals(Arrays.asList(5, 5, 5, 4, 4), sizes);
    }

    private static PackageGenerator.Group auto(String key, int students, int packages, int each, String... courses) {
        return new PackageGenerator.Group(key, Arrays.asList(courses), students, packages, each);
    }

    private static List<PackageGenerator.GroupResult> merged(List<PackageGenerator.Section> sections, int size,
                                                             Map<String, Integer> caps,
                                                             PackageGenerator.Group... groups) {
        return PackageGenerator.generate(sections, Arrays.asList(groups), 3, caps,
                new PackageGenerator.Options(true, size));
    }

    private static Map<String, Integer> none() {
        return Collections.<String, Integer>emptyMap();
    }

    private static List<Integer> sizes(PackageGenerator.GroupResult r) {
        List<Integer> sizes = new ArrayList<>();
        for (PackageGenerator.Pack p : r.packages) sizes.add(p.size);
        return sizes;
    }

    @Test
    public void mergeOffIsTheOldResult() {
        List<PackageGenerator.Group> groups = Arrays.asList(auto("a", 12, 1, 25, "A", "B"),
                auto("b", 10, 1, 25, "A", "B"));
        for (PackageGenerator.GroupResult r : PackageGenerator.generate(mixed(), groups, 3,
                Collections.singletonMap("A", 15), new PackageGenerator.Options(false, 25))) {
            for (PackageGenerator.Pack p : r.packages) assertNull(p.shared);
        }
        List<PackageGenerator.Group> typed = Arrays.asList(group(60, 6, "A", "B", "C"), group(31, 4, "C", "A"));
        StringBuilder out = new StringBuilder();
        for (PackageGenerator.GroupResult r : PackageGenerator.generate(mixed(), typed, 3,
                Collections.singletonMap("A", 50), new PackageGenerator.Options(false, 0))) {
            for (PackageGenerator.Pack p : r.packages) out.append(p.no).append(':').append(p.size).append(codes(p));
            out.append('|').append(r.unplaced.size()).append(';');
        }
        assertEquals(snapshot(), out.toString());
    }

    @Test
    public void halfCommonSmallGroupsShareOnePackage() {
        // B ve C çakışıyor: yalnız farklı üyelerin dersi oldukları için aynı pakette olabilirler
        List<PackageGenerator.GroupResult> r = merged(Arrays.asList(sec("A", "01", "Mo 9-11"),
                sec("A", "02", "Tu 9-11"), sec("B", "01", "We 9-11"), sec("C", "01", "We 9-11")), 25, none(),
                auto("a", 14, 1, 25, "A", "B"), auto("b", 10, 1, 25, "A", "C"));
        PackageGenerator.Pack a = r.get(0).packages.get(0);
        PackageGenerator.Pack b = r.get(1).packages.get(0);
        assertSame(a.shared, b.shared);
        assertEquals(1, a.shared.no);
        assertEquals(24, a.shared.students);
        assertEquals(Collections.singletonList("A"), a.shared.commonCourses);
        assertEquals("b", a.shared.members.get(1).key);
        assertEquals(14, a.size);
        assertEquals(10, b.size);
        assertEquals(codes(a).get(0), codes(b).get(0));
        assertEquals("B_01", codes(a).get(1));
        assertEquals("C_01", codes(b).get(1));
    }

    @Test
    public void overlapInsideOneMemberBlocksMerging() {
        // ortak ders A'nın iki şubesi: biri a'nın B'siyle, öteki b'nin C'siyle çakışıyor
        List<PackageGenerator.GroupResult> r = merged(Arrays.asList(sec("A", "01", "Mo 9-11"),
                sec("A", "02", "Tu 9-11"), sec("B", "01", "Mo 9-11"), sec("C", "01", "Tu 9-11")), 25, none(),
                auto("a", 14, 1, 25, "A", "B"), auto("b", 10, 1, 25, "A", "C"));
        assertNull(r.get(0).packages.get(0).shared);
        assertNull(r.get(1).packages.get(0).shared);
    }

    @Test
    public void notMergedWhenTooDifferentTooBigOtherLimitOrTyped() {
        List<PackageGenerator.Section> sections = Arrays.asList(sec("A", "01", "Mo 9-11"), sec("B", "01", "Tu 9-11"),
                sec("C", "01", "We 9-11"), sec("D", "01", "Th 9-11"), sec("E", "01", "Fr 9-11"),
                sec("F", "01", "Mo 11-13"));
        // üç dersten biri ortak: yarıdan az
        assertNull(merged(sections, 25, none(), auto("a", 5, 1, 25, "A", "B", "C"),
                auto("b", 5, 1, 25, "A", "D", "E")).get(0).packages.get(0).shared);
        assertNull(merged(sections, 25, none(), auto("a", 15, 1, 25, "A"), auto("b", 11, 1, 25, "A"))
                .get(0).packages.get(0).shared);
        // A ve F arka arkaya 4 saat: b'nin sınırı yükselir
        List<PackageGenerator.GroupResult> raised = merged(sections, 25, none(), auto("a", 5, 1, 25, "A"),
                auto("b", 5, 1, 25, "A", "F"));
        assertEquals(4, raised.get(1).limit);
        assertNull(raised.get(0).packages.get(0).shared);
        assertNull(merged(sections, 25, none(), auto("a", 5, 1, 25, "A"), group(5, 1, "A"))
                .get(0).packages.get(0).shared);
    }

    @Test
    public void guestJoinsTheLastPackageOfALargeGroup() {
        List<PackageGenerator.GroupResult> r = merged(Collections.singletonList(sec("A", "01", "Mo 9-11")), 25,
                none(), auto("a", 45, 2, 25, "A"), auto("b", 5, 1, 25, "A"));
        assertEquals(Arrays.asList(25, 20), sizes(r.get(0)));
        assertNull(r.get(0).packages.get(0).shared);
        assertEquals(2, r.get(0).packages.get(1).no);
        assertSame(r.get(0).packages.get(1).shared, r.get(1).packages.get(0).shared);
        assertEquals(25, r.get(1).packages.get(0).shared.students);
    }

    @Test
    public void mergeModeNeverRemovesAPackage() {
        List<PackageGenerator.GroupResult> r = merged(Collections.singletonList(sec("A", "01", "Mo 9-11")), 25,
                Collections.singletonMap("A", 10), auto("a", 30, 2, 25, "A"), group(20, 2, "A"));
        assertEquals(Arrays.asList(15, 15), sizes(r.get(0)));
        assertEquals(Arrays.asList(10, 10), sizes(r.get(1)));
        assertTrue(r.get(0).unplaced.isEmpty());
        assertTrue(r.get(1).unplaced.isEmpty());
    }

    @Test
    public void sameInputGivesSameOutput() {
        assertEquals(snapshot(), snapshot());
    }

    private static String snapshot() {
        StringBuilder out = new StringBuilder();
        List<PackageGenerator.Group> groups = Arrays.asList(group(60, 6, "A", "B", "C"), group(31, 4, "C", "A"));
        for (PackageGenerator.GroupResult r : PackageGenerator.generate(mixed(), groups, 3,
                Collections.singletonMap("A", 50))) {
            for (PackageGenerator.Pack p : r.packages) out.append(p.no).append(':').append(p.size).append(codes(p));
            out.append('|').append(r.unplaced.size()).append(';');
        }
        return out.toString();
    }

    // ---- boşluk sınırları ----

    private static int[] hour(int day, int hour) {
        int[] mask = new int[PackageGenerator.DAYS];
        mask[day] = 1 << hour;
        return mask;
    }

    @Test
    public void depthSearchFindsTheGapFreeProgrammeTheBoundSearchMisses() {
        List<PackageGenerator.Section> sections = new ArrayList<>();
        int[] anchor = new int[PackageGenerator.DAYS];
        for (int d = 0; d < 5; d++) anchor[d] = 1 << 6;
        sections.add(new PackageGenerator.Section("A", "A_1", anchor));
        List<String> courses = new ArrayList<>(Collections.singletonList("A"));
        for (int i = 0; i < 8; i++) {
            String course = "C" + i;
            courses.add(course);
            // hafta içi şubeler boşluk bırakır; yalnız cumartesiler bitişik ve en son denenir
            for (int d = 0; d < 5; d++) {
                sections.add(new PackageGenerator.Section(course, course + "_" + d, hour(d, 8 + 2 * i)));
            }
            sections.add(new PackageGenerator.Section(course, course + "_9", hour(5, 8 + i)));
        }
        PackageGenerator.GroupResult r = PackageGenerator.generate(sections,
                Collections.singletonList(new PackageGenerator.Group("g", courses, 10, 1)), 12,
                null, new PackageGenerator.Options(false, 0, 0, -1)).get(0);
        for (PackageGenerator.Section s : r.packages.get(0).sections) {
            if (!s.course.equals("A")) assertEquals(s.course + "_9", s.code);
        }
    }

    @Test
    public void gapLimitsNeverAddOverflowOrUnplacedPackages() {
        Random random = new Random(7);
        for (int run = 0; run < 400; run++) {
            List<PackageGenerator.Section> sections = new ArrayList<>();
            Map<String, Integer> stored = new HashMap<>();
            Map<String, Integer> typed = new HashMap<>();
            for (String course : new String[]{"A", "B", "C"}) {
                for (int i = 0, n = 1 + random.nextInt(3); i < n; i++) {
                    int cap = random.nextBoolean() ? -1 : 5 + random.nextInt(20);
                    PackageGenerator.Section s = new PackageGenerator.Section(course, course + "_" + i,
                            hour(random.nextInt(2), 9 + random.nextInt(6)), cap);
                    sections.add(s);
                    stored.put(s.code, cap);
                }
                if (random.nextInt(4) == 0) typed.put(course, 10 + random.nextInt(20));
            }
            List<PackageGenerator.Group> groups = Arrays.asList(
                    new PackageGenerator.Group("x", Arrays.asList("A", "B"), 30, 3),
                    new PackageGenerator.Group("y", Arrays.asList("A", "C"), 20, 2));
            int[] plain = measure(PackageGenerator.generate(sections, groups, 6, typed,
                    new PackageGenerator.Options(false, 0)), stored, typed);
            int[] limited = measure(PackageGenerator.generate(sections, groups, 6, typed,
                    new PackageGenerator.Options(false, 0, 0, 1)), stored, typed);
            assertTrue("açıkta " + run, limited[0] <= plain[0]);
            assertTrue("aşım " + run, limited[1] <= plain[1]);
        }
    }

    /** {açıkta kalan paket, sınırı aşan öğrenci} */
    private static int[] measure(List<PackageGenerator.GroupResult> results, Map<String, Integer> stored,
                                 Map<String, Integer> typed) {
        Map<String, Integer> load = new HashMap<>();
        int unplaced = 0;
        for (PackageGenerator.GroupResult r : results) {
            unplaced += r.unplaced.size();
            for (PackageGenerator.Pack p : r.packages) {
                for (PackageGenerator.Section s : p.sections) load.merge(s.code, p.size, Integer::sum);
            }
        }
        int over = 0;
        for (Map.Entry<String, Integer> e : load.entrySet()) {
            Integer cap = typed.get(e.getKey().substring(0, 1));
            if (cap == null) cap = stored.get(e.getKey());
            if (cap >= 0) over += Math.max(0, e.getValue() - cap);
        }
        return new int[]{unplaced, over};
    }
}
