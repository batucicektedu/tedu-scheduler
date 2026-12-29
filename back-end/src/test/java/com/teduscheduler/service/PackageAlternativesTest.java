package com.teduscheduler.service;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.Assert.*;

public class PackageAlternativesTest {

    private final List<PackageAlternatives.Section> all = new ArrayList<>();
    private final Map<String, PackageAlternatives.Section> byCode = new HashMap<>();
    private final Map<String, Integer> caps = new HashMap<>();

    /** hours: "Mo 9 11,Tu 13 14"; bitiş hariç. Şube kodu "A1" → ders "A". */
    private void section(String code, String hours, boolean usable) {
        int[] mask = new int[7];
        List<String> days = Arrays.asList("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su");
        for (String part : hours.split(",")) {
            String[] p = part.trim().split(" ");
            if (p.length < 3) continue;
            for (int h = Integer.parseInt(p[1]); h < Integer.parseInt(p[2]); h++) mask[days.indexOf(p[0])] |= 1 << h;
        }
        PackageAlternatives.Section s = new PackageAlternatives.Section(code.substring(0, 1), code, mask, usable);
        all.add(s);
        byCode.put(code, s);
    }

    private void section(String code, String hours) {
        section(code, hours, true);
    }

    private static PackageAlternatives.Member member(int students, String courses) {
        return new PackageAlternatives.Member(Arrays.asList(courses.split(" ")), students, 3);
    }

    private PackageAlternatives.Cohort cohort(String sections, PackageAlternatives.Member... members) {
        Map<String, PackageAlternatives.Section> map = new HashMap<>();
        for (String code : sections.split(" ")) map.put(code.substring(0, 1), byCode.get(code));
        return new PackageAlternatives.Cohort(Arrays.asList(members), map);
    }

    private PackageAlternatives.Cohort single(int students, String sections) {
        String courses = String.join(" ", sections.replaceAll("[0-9]", "").split(" "));
        return cohort(sections, member(students, courses));
    }

    private List<String> run(PackageAlternatives.Cohort... cohorts) {
        Set<String> requested = new HashSet<>();
        for (PackageAlternatives.Section s : all) requested.add(s.course);
        return run(requested, cohorts);
    }

    /** "SWAP 1 A=A2" biçiminde; SOLO'da karşı paket -1. */
    private List<String> run(Set<String> requested, PackageAlternatives.Cohort... cohorts) {
        List<String> result = new ArrayList<>();
        for (PackageAlternatives.Scenario s : PackageAlternatives.suggest(all, Arrays.asList(cohorts), 0,
                requested, caps)) {
            StringBuilder b = new StringBuilder(s.type + " " + s.other);
            for (Map.Entry<String, PackageAlternatives.Section> e : s.target.entrySet()) {
                b.append(' ').append(e.getKey()).append('=').append(e.getValue().code);
            }
            if (s.extraCourse != null) {
                b.append(" +").append(s.extraIn).append(' ').append(s.extraCourse).append('=').append(s.extra.code);
            } else {
                assertNull(s.extraIn);
                assertNull(s.extra);
            }
            result.add(b.toString());
        }
        return result;
    }

    private static List<String> swaps(List<String> found) {
        List<String> result = new ArrayList<>(found);
        result.removeIf(x -> !x.startsWith("SWAP"));
        return result;
    }

    private static List<String> solos(List<String> found) {
        List<String> result = new ArrayList<>(found);
        result.removeIf(x -> !x.startsWith("SOLO"));
        return result;
    }

    @Test
    public void swapThatFits() {
        section("A1", "Mo 9 10");
        section("A2", "Tu 9 10");
        section("B1", "We 9 10");
        section("C1", "Th 9 10");
        assertEquals(Collections.singletonList("SWAP 1 A=A2"),
                swaps(run(single(10, "A1 B1"), single(10, "A2 C1"))));
    }

    @Test
    public void swapRejectedByTheOtherSidesOverlap() {
        section("A1", "Mo 9 10");
        section("A2", "Tu 9 10");
        section("B1", "We 9 10");
        section("C1", "Mo 9 10");
        assertTrue(swaps(run(single(10, "A1 B1"), single(10, "A2 C1"))).isEmpty());
    }

    @Test
    public void runLimitRejectsButOwnBlockIsAllowed() {
        section("A1", "Mo 9 10");
        section("A2", "Tu 12 13");
        section("B1", "Tu 9 12");
        section("C1", "We 9 10");
        assertTrue(run(single(10, "A1 B1"), single(10, "A2 C1")).isEmpty());

        all.clear();
        section("A1", "Mo 9 10");
        section("A2", "Tu 9 13");
        section("C1", "We 9 10");
        assertEquals(Collections.singletonList("SWAP 1 A=A2"), swaps(run(single(10, "A1"), single(10, "A2 C1"))));
    }

    @Test
    public void pureExchangeIsDroppedButAPartialOneKept() {
        section("A1", "Mo 9 10");
        section("A2", "Tu 9 10");
        section("B1", "We 9 10");
        section("B2", "Th 9 10");
        List<String> found = swaps(run(single(10, "A1 B1"), single(10, "A2 B2")));
        assertEquals(Arrays.asList("SWAP 1 A=A2", "SWAP 1 B=B2"), found);
    }

    @Test
    public void soloTakesTheLeastLoadedSectionOfTheSameHours() {
        section("A1", "Mo 9 10");
        section("A2", "Tu 9 10");
        section("A3", "Tu 9 10");
        List<String> found = run(single(5, "A1"), single(20, "A1"), single(8, "A2"));
        assertEquals(Collections.singletonList("SOLO -1 A=A3"), solos(found));
    }

    @Test
    public void soloMayNotBuildANewHeaviestSection() {
        section("A1", "Mo 9 10");
        section("A2", "Tu 9 10");
        assertTrue(solos(run(single(10, "A1"), single(20, "A2"))).isEmpty());
        // yük en ağır şubeyi geçmiyorsa olur
        assertEquals(1, solos(run(single(10, "A1"), single(20, "A1"), single(20, "A2"))).size());
    }

    @Test
    public void capRules() {
        section("A1", "Mo 9 10");
        section("A2", "Tu 9 10");
        PackageAlternatives.Cohort[] cohorts = {single(10, "A1"), single(20, "A1"), single(15, "A2")};
        caps.put("A", 30); // A1 30: sınırda, A2 25'e çıkar
        assertEquals(1, solos(run(cohorts)).size());
        caps.put("A", 25); // A1 30 > 25: yükü değişemez
        assertTrue(run(cohorts).isEmpty());
        caps.put("A", 24);
        assertTrue(run(cohorts).isEmpty());
        // aşılmış şubede eşit büyüklükte takas yükü değiştirmez
        section("B1", "We 9 10");
        caps.put("A", 5);
        assertEquals(Collections.singletonList("SWAP 1 A=A2"),
                swaps(run(single(10, "A1 B1"), single(10, "A2"))));
    }

    @Test
    public void capRejectsOnlyWhenItWouldBeCrossed() {
        section("A1", "Mo 9 10");
        section("A2", "Tu 9 10");
        section("A3", "We 9 10");
        PackageAlternatives.Cohort[] cohorts = {single(10, "A1"), single(15, "A2"), single(40, "A3")};
        caps.put("A", 25);
        assertEquals(Collections.singletonList("SOLO -1 A=A2"), run(cohorts));
        caps.put("A", 24);
        assertTrue(run(cohorts).isEmpty());

        // eşit olmayan takas: A2 18'den 28'e çıkar
        section("B1", "Th 9 10");
        cohorts = new PackageAlternatives.Cohort[]{single(20, "A1 B1"), single(10, "A2"), single(8, "A2")};
        caps.put("A", 28);
        assertEquals(Collections.singletonList("SWAP 1 A=A2"), swaps(run(cohorts)));
        caps.put("A", 27);
        assertTrue(swaps(run(cohorts)).isEmpty());
    }

    @Test
    public void sharedCohortIsCheckedPerMember() {
        section("A1", "Mo 9 10");
        section("A2", "Tu 9 10");
        section("B1", "Tu 9 10");
        section("C1", "We 9 10");
        // ortak pakette B ve C'yi farklı üyeler alır: A2, B alan üye yüzünden olmaz
        PackageAlternatives.Cohort shared = cohort("A1 B1 C1", member(10, "A B"), member(10, "A C"));
        assertTrue(run(shared, single(10, "A2")).isEmpty());
        // B'yi yalnız A almayan üye alırsa çakışma sayılmaz
        shared = cohort("A1 B1 C1", member(10, "A C"), member(10, "B"));
        assertEquals(Collections.singletonList("SWAP 1 A=A2"), swaps(run(shared, single(10, "A2"))));
    }

    @Test
    public void coursesTheRequestedPackageDoesNotTakeAreNotOffered() {
        section("A1", "Mo 9 10");
        section("B1", "We 9 10");
        section("B2", "Th 9 10");
        PackageAlternatives.Cohort shared = cohort("A1 B1", member(10, "A"), member(10, "B"));
        assertTrue(run(Collections.singleton("A"), shared, single(10, "B2")).isEmpty());
    }

    @Test
    public void timeWindowRestrictsSoloTargets() {
        section("A1", "Mo 9 10");
        section("A2", "Sa 9 10", false);
        section("A3", "Tu 9 10");
        assertEquals(Collections.singletonList("SOLO -1 A=A3"), run(single(10, "A1")));
    }

    @Test
    public void ranksFourSwapsAndTwoSolosThenRefills() {
        section("A1", "Mo 9 10");
        section("B1", "Mo 11 12");
        for (int i = 2; i <= 9; i++) section("A" + i, "Tu " + (i + 6) + " " + (i + 7));
        section("B2", "Mo 10 11"); // A1 ile bitişik: boş saati kaldırır
        section("B3", "Mo 13 14");
        section("B4", "Mo 14 15");
        List<PackageAlternatives.Cohort> cohorts = new ArrayList<>();
        cohorts.add(single(10, "A1 B1"));
        for (int i = 2; i <= 9; i++) cohorts.add(single(10, "A" + i));
        PackageAlternatives.Cohort[] array = cohorts.toArray(new PackageAlternatives.Cohort[0]);

        List<String> found = run(array);
        assertEquals(6, found.size());
        assertEquals(4, swaps(found).size());
        assertEquals(2, solos(found).size());
        // en iyi öneri başta
        assertEquals("SOLO -1 B=B2", found.get(0));
        assertEquals(found, run(array));

        // yalnız bir takas karşılığı kalınca boş yerler SOLO ile dolar
        found = run(array[0], array[1]);
        assertEquals(1, swaps(found).size());
        assertEquals(5, solos(found).size());
    }

    @Test
    public void nothingToOffer() {
        section("A1", "Mo 9 10");
        section("A2", "Mo 9 10");
        assertTrue(run(single(10, "A1"), single(10, "A2")).isEmpty());
    }

    /** Hedef A1+B1, karşı A2+C1; A takas edilince hedefte A2, B1 ile çakışır. */
    private PackageAlternatives.Cohort[] targetDoesNotFit() {
        section("A1", "Mo 9 10");
        section("A2", "Tu 9 10");
        section("B1", "Tu 9 10");
        section("B2", "We 9 10");
        section("C1", "Th 9 10");
        return new PackageAlternatives.Cohort[]{single(10, "A1 B1"), single(10, "A2 C1")};
    }

    @Test
    public void extraMoveOnTheTargetSide() {
        PackageAlternatives.Cohort[] cohorts = targetDoesNotFit();
        List<String> found = swaps(run(cohorts));
        assertEquals(Collections.singletonList("SWAP 1 A=A2 +TARGET B=B2"), found);
        assertEquals(run(cohorts), run(cohorts));
    }

    @Test
    public void extraMoveOnTheOtherSide() {
        section("A1", "Mo 9 10");
        section("A2", "Tu 9 10");
        section("C1", "Mo 9 10");
        section("C2", "We 9 10");
        assertEquals(Collections.singletonList("SWAP 1 A=A2 +OTHER C=C2"),
                swaps(run(single(10, "A1"), single(10, "A2 C1"))));
    }

    @Test
    public void noScenarioWhenBothSidesDoNotFit() {
        section("A1", "Mo 9 10");
        section("A2", "Tu 9 10");
        section("B1", "Tu 9 10");
        section("B2", "We 9 10");
        section("C1", "Mo 9 10");
        section("C2", "We 9 10");
        assertTrue(swaps(run(single(10, "A1 B1"), single(10, "A2 C1"))).isEmpty());
    }

    @Test
    public void extraMoveFollowsTheLoadAndCapRules() {
        PackageAlternatives.Cohort[] cohorts = targetDoesNotFit();
        caps.put("B", 5); // B1 aşılmış: yükü değişemez
        assertTrue(swaps(run(cohorts)).isEmpty());
        caps.clear();
        // B2 en ağır şubeyi geçecek
        cohorts = new PackageAlternatives.Cohort[]{cohorts[0], cohorts[1], single(20, "B1"), single(25, "B2")};
        assertTrue(run(cohorts).stream().noneMatch(x -> x.contains("+TARGET B=")));
    }

    @Test
    public void plainSwapIsPreferredAndNotExtended() {
        section("A1", "Mo 9 10");
        section("A2", "Tu 9 10");
        section("B1", "We 9 10");
        section("B2", "Fr 9 10");
        section("C1", "Th 9 10");
        List<String> found = swaps(run(single(10, "A1 B1"), single(10, "A2 C1")));
        assertEquals(Collections.singletonList("SWAP 1 A=A2"), found);
    }

    @Test
    public void noExtensionWhenFourPlainSwapsExist() {
        section("A1", "Mo 9 10");
        section("B1", "Tu 9 10");
        section("B2", "We 16 17");
        List<PackageAlternatives.Cohort> cohorts = new ArrayList<>();
        cohorts.add(single(10, "A1 B1"));
        for (int i = 2; i <= 5; i++) {
            section("A" + i, "Th " + (i + 7) + " " + (i + 8));
            cohorts.add(single(10, "A" + i));
        }
        section("A6", "Tu 9 10"); // yalnız ek hamleyle alınabilir
        cohorts.add(single(10, "A6"));
        List<String> found = run(cohorts.toArray(new PackageAlternatives.Cohort[0]));
        assertEquals(4, swaps(found).stream().filter(x -> !x.contains("+")).count());
        assertTrue(found.stream().noneMatch(x -> x.contains("+")));

        // üç düz takas kalınca ek hamleli de gelir
        cohorts.remove(1);
        assertTrue(run(cohorts.toArray(new PackageAlternatives.Cohort[0])).contains("SWAP 4 A=A6 +TARGET B=B2"));
    }

    @Test
    public void plainSwapsComeBeforeBetterExtendedOnes() {
        section("A1", "Mo 9 10");
        section("B1", "Mo 10 11");
        List<PackageAlternatives.Cohort> cohorts = new ArrayList<>();
        cohorts.add(single(10, "A1 B1"));
        // düz takaslar A'yı başka güne atar: pahalı
        for (int i = 2; i <= 4; i++) {
            section("A" + i, "Tu " + (i + 7) + " " + (i + 8));
            cohorts.add(single(10, "A" + i));
        }
        // ek hamleliler B1'in saatine gelen A'yı alıp B'yi onun yanına koyar: ucuz
        section("A5", "Mo 10 11");
        section("B2", "Mo 9 10");
        section("B3", "Mo 11 12");
        section("B4", "Mo 8 9");
        section("B5", "Mo 12 13");
        cohorts.add(single(10, "A5"));
        List<String> found = run(cohorts.toArray(new PackageAlternatives.Cohort[0]));
        List<String> swaps = swaps(found);
        assertEquals(3, swaps.stream().filter(x -> !x.contains("+")).count());
        assertEquals(1, swaps.stream().filter(x -> x.contains("+")).count());
        // ek hamleli öneri daha ucuz: listede düz takasların önünde
        List<String> order = swaps(found);
        assertTrue(order.get(0).contains("+TARGET"));
    }

    /** En kötü durum: hiçbir düz takas hedefe uymaz, her biri için pek çok ek hamle uyar. */
    @Test
    public void largeExtendedSearchIsFast() {
        String courses = "ABCDEFGHIJKLMNO"; // saatler 24.ü aşar; çekirdek için sakıncası yok
        String[] days = {"Tu", "We", "Th", "Fr"};
        StringBuilder mine = new StringBuilder();
        for (int c = 0; c < courses.length(); c++) {
            String course = courses.substring(c, c + 1);
            section(course + 0, "Mo " + 2 * c + " " + (2 * c + 1));
            section(course + 1, "Mo " + (2 * c + 1) + " " + (2 * c + 2));
            for (int i = 2; i < 30; i++) {
                section(course + i, days[i % 4] + " " + (i / 4 * 3 + c % 2) + " " + (i / 4 * 3 + c % 2 + 1));
            }
            mine.append(course).append(0).append(' ');
        }
        List<PackageAlternatives.Cohort> cohorts = new ArrayList<>();
        cohorts.add(cohort(mine.toString().trim(),
                new PackageAlternatives.Member(Arrays.asList(courses.split("")), 1, 1)));
        String theirs = mine.toString().trim().replace("0", "1");
        for (int k = 1; k < 300; k++) {
            cohorts.add(cohort(theirs, new PackageAlternatives.Member(Arrays.asList(courses.split("")), 10, 24)));
        }
        long start = System.currentTimeMillis();
        List<String> found = run(cohorts.toArray(new PackageAlternatives.Cohort[0]));
        long took = System.currentTimeMillis() - start;
        System.out.println("extended search " + took + " ms");
        assertTrue(found.stream().anyMatch(x -> x.contains("+TARGET")));
        assertTrue(took < 2000);
    }

    @Test
    public void largeInputIsFast() {
        List<PackageAlternatives.Cohort> cohorts = new ArrayList<>();
        String courses = "ABCDEFGHIJKLMNO";
        String[] days = {"Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"};
        for (int c = 0; c < courses.length(); c++) {
            for (int i = 0; i < 30; i++) {
                // her dersin kendi saati var: hiçbir kombinasyon çakışmaz, hepsi sıralamaya girer
                section(courses.charAt(c) + "" + i, days[i % 7] + " " + c + " " + (c + 1));
            }
        }
        for (int k = 0; k < 300; k++) {
            StringBuilder sections = new StringBuilder();
            for (int c = 0; c < 15; c++) sections.append(courses.charAt(c)).append((k + c * 2) % 30).append(' ');
            cohorts.add(cohort(sections.toString().trim(),
                    new PackageAlternatives.Member(Arrays.asList(courses.split("")), 10 + k % 7, 24)));
        }
        long start = System.currentTimeMillis();
        assertEquals(6, run(cohorts.toArray(new PackageAlternatives.Cohort[0])).size());
        assertTrue(System.currentTimeMillis() - start < 2000);
    }

    // ---- kayıtlı şube kapasitesi ----

    private void section(String code, String hours, int capacity) {
        int[] mask = new int[7];
        for (int d = 0; d < 7; d++) mask[d] = maskOf(hours, d);
        PackageAlternatives.Section s =
                new PackageAlternatives.Section(code.substring(0, 1), code, mask, true, capacity);
        all.add(s);
        byCode.put(code, s);
    }

    private static int maskOf(String hours, int day) {
        int mask = 0;
        List<String> days = Arrays.asList("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su");
        for (String part : hours.split(",")) {
            String[] p = part.trim().split(" ");
            if (days.indexOf(p[0]) != day) continue;
            for (int h = Integer.parseInt(p[1]); h < Integer.parseInt(p[2]); h++) mask |= 1 << h;
        }
        return mask;
    }

    @Test
    public void storedCapacityAllowsEnteringOnlyUpToIt() {
        section("A1", "Mo 9 11", 30);
        section("A2", "Tu 9 11", 10);
        assertEquals(Collections.singletonList("SOLO -1 A=A2"), run(single(10, "A1")));
        assertEquals(Collections.<String>emptyList(), run(single(11, "A1")));
    }

    @Test
    public void storedCapacityAlwaysAllowsLeavingAnOverFullSection() {
        section("A1", "Mo 9 11", 5);
        section("A2", "Tu 9 11", 10);
        assertEquals(Collections.singletonList("SOLO -1 A=A2"), run(single(10, "A1")));
    }

    @Test
    public void storedCapacitySwapMayNotCreateOrGrowAnOverflow() {
        section("A1", "Mo 9 11", 25);
        section("A2", "Tu 9 11", 15);
        section("B1", "Th 9 11");
        // A2 20 kişiyle aşık; takasla 10 kişiye iner, A1 kapasitesinde kalır
        assertEquals(1, swaps(run(single(20, "A2"), single(10, "A1 B1"))).size());
        // aşımı başka şubeye taşıyan takas olmaz
        section("A3", "We 9 11", 15);
        assertTrue(swaps(run(single(20, "A2"), single(10, "A3 B1"))).isEmpty());
        // zaten aşık şube büyüyemez
        assertTrue(swaps(run(single(10, "A3 B1"), single(20, "A2"))).isEmpty());
    }

    @Test
    public void fullSectionDoesNotHideAnotherAtTheSameHours() {
        section("A1", "Mo 9 11", 100);
        section("A2", "Tu 9 11", 5);
        section("A3", "Tu 9 11", 40);
        List<String> found = solos(run(single(10, "A1"), single(30, "A1"), single(8, "A3")));
        assertEquals(Collections.singletonList("SOLO -1 A=A3"), found);
    }

    @Test
    public void typedCapReplacesStoredCapacity() {
        section("A1", "Mo 9 11", 30);
        section("A2", "Tu 9 11", 5);
        caps.put("A", 10);
        assertEquals(Collections.singletonList("SOLO -1 A=A2"), run(single(10, "A1")));
    }

    // ---- boşluk sınırları ----

    private List<String> runWithGaps(int gap, int idle, PackageAlternatives.Cohort... cohorts) {
        List<String> result = new ArrayList<>();
        for (PackageAlternatives.Scenario s : PackageAlternatives.suggest(all, Arrays.asList(cohorts), 0,
                new HashSet<>(Arrays.asList("A", "B")), caps, gap, idle)) {
            result.add(s.type + " " + s.target.values().iterator().next().code);
        }
        return result;
    }

    @Test
    public void swapMayNotPushTheOtherPackageOverTheLimit() {
        section("A1", "Mo 9 10");
        section("A2", "Mo 14 15");
        section("B1", "Mo 10 11");
        section("C1", "Mo 15 16");
        // takas hedefi 3 saat, karşı paketi (A1 + C1) 5 saat aralı bırakır
        assertTrue(swaps(runWithGaps(5, -1, single(10, "A1 B1"), single(10, "A2 C1"))).contains("SWAP A2"));
        assertTrue(swaps(runWithGaps(4, -1, single(10, "A1 B1"), single(10, "A2 C1"))).isEmpty());
    }

    @Test
    public void gapViolationsMayNotGrow() {
        section("A1", "Mo 9 10");
        section("A2", "Mo 14 15");
        section("A3", "Mo 11 12");
        section("A4", "Mo 16 17");
        section("B1", "Mo 10 11");
        // sınır içinde kalan tek geçiş A3 (1 saat ara)
        assertEquals(Collections.singletonList("SOLO A3"), runWithGaps(1, -1, single(10, "A1 B1")));
        assertEquals(Collections.singletonList("SOLO A3"), runWithGaps(-1, 1, single(10, "A1 B1")));
        // zaten aşan paket (3 saat) daha az aşana geçebilir, daha çok aşana geçemez
        List<String> found = runWithGaps(1, -1, single(10, "A2 B1"));
        assertTrue(found.contains("SOLO A1"));
        assertTrue(found.contains("SOLO A3"));
        assertFalse(found.contains("SOLO A4"));
    }
}
