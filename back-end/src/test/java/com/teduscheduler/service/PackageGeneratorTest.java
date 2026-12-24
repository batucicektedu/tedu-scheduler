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
}
