package com.teduscheduler.service;

import java.util.*;

/**
 * Gösterilen bir paket için alternatif programlar: başka bir paketle ders takası (SWAP) ya da tek başına
 * şube değiştirme (SOLO). Hiçbir şey yeniden üretilmez. Rastgelelik yok: aynı girdi aynı çıktıyı verir.
 */
public final class PackageAlternatives {

    private static final int MAX = 6, SWAPS = 4, SOLOS = 2, MAX_SWAP = 3;

    private PackageAlternatives() {
    }

    public enum Type { SWAP, SOLO }

    /** Takastaki ek hamlenin yapıldığı taraf. */
    public enum Side { TARGET, OTHER }

    public static final class Section {
        public final String course;
        public final String code;
        private final int[] mask;
        /** Zaman aralığı kuralına göre bir pakete yeni verilebilir mi. */
        private final boolean usable;
        /** Kayıtlı şube kapasitesi; -1: yok. Derse elle sınır girildiyse bakılmaz. */
        private final int capacity;

        public Section(String course, String code, int[] mask, boolean usable) {
            this(course, code, mask, usable, -1);
        }

        public Section(String course, String code, int[] mask, boolean usable, int capacity) {
            this.capacity = capacity;
            this.course = course;
            this.code = code;
            this.mask = mask.clone();
            this.usable = usable;
        }
    }

    public static final class Member {
        private final List<String> courses;
        private final int students;
        private final int limit;

        public Member(List<String> courses, int students, int limit) {
            this.courses = courses;
            this.students = students;
            this.limit = limit;
        }
    }

    /** Tek paket ya da bir ortak paketin bütün üyeleri; ders başına tek şube. */
    public static final class Cohort {
        private final List<Member> members;
        private final Map<String, Section> sections;

        /** sections: üyelerin aldığı her dersin şubesi (suggest'e verilen nesnelerden). */
        public Cohort(List<Member> members, Map<String, Section> sections) {
            this.members = members;
            this.sections = sections;
        }
    }

    public static final class Scenario {
        public final Type type;
        /** Değişen dersler, sıralı. */
        public final List<String> courses;
        /** Takas edilen paketin sırası; SOLO'da -1. */
        public final int other;
        /** Hedefin yeni şubeleri (yalnız değişen dersler); SWAP'ta karşı paket hedefin eskilerini alır. */
        public final Map<String, Section> target;

        /** Takasa eklenen tek hamle; yoksa üçü de null. */
        public final String extraCourse;
        public final Side extraIn;
        public final Section extra;

        Scenario(Type type, List<String> courses, int other, Map<String, Section> target,
                 String extraCourse, Side extraIn, Section extra) {
            this.extraCourse = extraCourse;
            this.extraIn = extraIn;
            this.extra = extra;
            this.type = type;
            this.courses = courses;
            this.other = other;
            this.target = target;
        }
    }

    private static final class Coh {
        final int[] sec; // ders → şube, -1: almıyor
        final int[] takers; // ders → bu dersi alan öğrenci
        final int[] courses; // sıralı
        final int[][] members; // üye → dersleri
        final int[] limits;
        final int[][] sets; // farklı ders kümeleri
        final int[] maxGap; // üye → izin verilen en uzun boşluk (sınır ya da değişiklikten önceki)
        final int[] maxIdle;
        int value;

        Coh(int courseCount, int memberCount) {
            sec = new int[courseCount];
            Arrays.fill(sec, -1);
            takers = new int[courseCount];
            members = new int[memberCount][];
            limits = new int[memberCount];
            maxGap = new int[memberCount];
            maxIdle = new int[memberCount];
            courses = null;
            sets = null;
        }

        Coh(Coh from, int[] courses, int[][] sets) {
            sec = from.sec;
            takers = from.takers;
            members = from.members;
            limits = from.limits;
            maxGap = from.maxGap;
            maxIdle = from.maxIdle;
            this.courses = courses;
            this.sets = sets;
        }
    }

    private static final class Candidate {
        final Type type;
        final int score;
        final int position; // karşı paketin (SOLO'da hedefin) sonuçtaki sırası
        final int[] courses;
        final int[] sections; // hedefin yeni şubeleri
        int extraCourse = -1; // ek hamle; -1: düz öneri
        int extraSection;
        Side extraIn;

        Candidate(Type type, int score, int position, int[] courses, int[] sections) {
            this.type = type;
            this.score = score;
            this.position = position;
            this.courses = courses;
            this.sections = sections;
        }
    }

    private static final Comparator<Candidate> ORDER = (a, b) -> {
        int c = Integer.compare(a.score, b.score);
        if (c == 0) c = Boolean.compare(a.extraCourse >= 0, b.extraCourse >= 0); // eşitlikte düz takas önce
        if (c == 0) c = Integer.compare(a.courses.length, b.courses.length);
        if (c == 0) c = Integer.compare(a.position, b.position);
        for (int i = 0; c == 0 && i < a.courses.length; i++) c = Integer.compare(a.courses[i], b.courses[i]);
        for (int i = 0; c == 0 && i < a.sections.length; i++) c = Integer.compare(a.sections[i], b.sections[i]);
        if (c == 0 && a.extraCourse >= 0) {
            c = a.extraIn.compareTo(b.extraIn);
            if (c == 0) c = Integer.compare(a.extraCourse, b.extraCourse);
            if (c == 0) c = Integer.compare(a.extraSection, b.extraSection);
        }
        return c;
    };

    private static final class Search {
        Section[] sections;
        String[] courseNames;
        int[][] byCourse; // ders → şubeleri, koda göre
        int[] courseCap; // -1: sınır yok
        int[] hours; // şube → aynı ders içinde saatleri aynı olanların ortak numarası
        int[] load;
        final int[] day = new int[PackageGenerator.DAYS];
        final List<Candidate> found = new ArrayList<>();
        final List<Integer> blockers = new ArrayList<>(); // ilk ihlale karışan dersler
        int[][] rest = new int[0][]; // üye → oynatılan ders dışındaki saatleri
        int gapLimit = -1; // -1: sınır yok
        int idleLimit = -1;

        /** Üyenin şimdiki programında {en uzun boşluk, toplam boşluk}. */
        int[] gaps(Coh cohort, int member) {
            int longest = 0, total = 0;
            for (int d = 0; d < PackageGenerator.DAYS; d++) {
                int bits = 0;
                for (int c : cohort.members[member]) bits |= sections[cohort.sec[c]].mask[d];
                int previousEnd = -1;
                while (bits != 0) {
                    int run = PackageGenerator.lowestRun(bits);
                    if (previousEnd >= 0) {
                        int gap = Integer.numberOfTrailingZeros(run) - previousEnd;
                        longest = Math.max(longest, gap);
                        total += gap;
                    }
                    previousEnd = 32 - Integer.numberOfLeadingZeros(run);
                    bits ^= run;
                }
            }
            return new int[]{longest, total};
        }

        /** Hiçbir üyenin boşluk sınırı aşımı değişiklikten öncekinden büyük değil. */
        boolean gapsOk(Coh cohort) {
            if (gapLimit < 0 && idleLimit < 0) return true;
            for (int m = 0; m < cohort.members.length; m++) {
                int[] now = gaps(cohort, m);
                if (gapLimit >= 0 && now[0] > cohort.maxGap[m]) return false;
                if (idleLimit >= 0 && now[1] > cohort.maxIdle[m]) return false;
            }
            return true;
        }

        boolean capOk(int course, int section, int before, int after) {
            int cap = courseCap[course];
            if (before == after) return true;
            if (cap >= 0) return before <= cap && after <= cap; // aşılmış sınır aynı kalmalı ki gösterilen uyarı doğru olsun
            // kayıtlı kapasite: aşım büyümesin; dolu şubeden çıkmak her zaman serbest
            int capacity = sections[section].capacity;
            return capacity < 0 || Math.max(0, after - capacity) <= Math.max(0, before - capacity);
        }

        boolean valid(Coh cohort) {
            for (int m = 0; m < cohort.members.length; m++) {
                Arrays.fill(day, 0);
                for (int c : cohort.members[m]) {
                    int[] mask = sections[cohort.sec[c]].mask;
                    for (int d = 0; d < day.length; d++) {
                        if ((day[d] & mask[d]) != 0) return false;
                        day[d] |= mask[d];
                    }
                }
                for (int d = 0; d < day.length; d++) {
                    int bits = day[d];
                    while (bits != 0) {
                        int run = PackageGenerator.lowestRun(bits);
                        if (Integer.bitCount(run) > cohort.limits[m] && !ownBlock(cohort, m, d, run)) return false;
                        bits ^= run;
                    }
                }
            }
            return true;
        }

        /** Geçersiz programda ilk çakışmaya ya da uzun bloğa karışan dersler; başkasını oynatmak onu düzeltemez. */
        void findBlockers(Coh cohort) {
            blockers.clear();
            for (int m = 0; m < cohort.members.length; m++) {
                int[] courses = cohort.members[m];
                for (int i = 0; i < courses.length; i++) {
                    for (int j = i + 1; j < courses.length; j++) {
                        int[] x = sections[cohort.sec[courses[i]]].mask, y = sections[cohort.sec[courses[j]]].mask;
                        for (int d = 0; d < day.length; d++) {
                            if ((x[d] & y[d]) != 0) {
                                blockers.add(courses[i]);
                                blockers.add(courses[j]);
                                return;
                            }
                        }
                    }
                }
                for (int d = 0; d < day.length; d++) {
                    int bits = 0;
                    for (int c : courses) bits |= sections[cohort.sec[c]].mask[d];
                    while (bits != 0) {
                        int run = PackageGenerator.lowestRun(bits);
                        if (Integer.bitCount(run) > cohort.limits[m] && !ownBlock(cohort, m, d, run)) {
                            for (int c : courses) {
                                if ((sections[cohort.sec[c]].mask[d] & run) != 0) blockers.add(c);
                            }
                            return;
                        }
                        bits ^= run;
                    }
                }
            }
        }

        /**
         * Tek dersi (course) oynatmaya hazırlık: öbür derslerin saatleri bir kez toplanır ve denetlenir.
         * false: öbür dersler kendi başına da geçersiz, hangi şubeye gidilirse gidilsin düzelmez.
         */
        boolean prepareProbe(Coh cohort, int course) {
            int members = cohort.members.length;
            if (rest.length < members) rest = new int[members][PackageGenerator.DAYS];
            for (int m = 0; m < members; m++) {
                int[] union = rest[m];
                Arrays.fill(union, 0);
                for (int c : cohort.members[m]) {
                    if (c == course) continue;
                    int[] mask = sections[cohort.sec[c]].mask;
                    for (int d = 0; d < union.length; d++) {
                        if ((union[d] & mask[d]) != 0) return false;
                        union[d] |= mask[d];
                    }
                }
                for (int d = 0; d < union.length; d++) {
                    if (!runsOk(cohort, m, d, union[d], course, 0)) return false;
                }
            }
            return true;
        }

        /** prepareProbe'daki ders için bu şube uyar mı; yalnız şubenin dokunduğu günlere bakılır. */
        boolean probe(Coh cohort, int course, int section) {
            int[] mask = sections[section].mask;
            for (int m = 0; m < cohort.members.length; m++) {
                if (Arrays.binarySearch(cohort.members[m], course) < 0) continue;
                for (int d = 0; d < mask.length; d++) {
                    if (mask[d] == 0) continue;
                    if ((rest[m][d] & mask[d]) != 0) return false;
                    if (!runsOk(cohort, m, d, rest[m][d] | mask[d], course, mask[d])) return false;
                }
            }
            return true;
        }

        private boolean runsOk(Coh cohort, int member, int d, int bits, int skipped, int added) {
            while (bits != 0) {
                int run = PackageGenerator.lowestRun(bits);
                if (Integer.bitCount(run) > cohort.limits[member] && (added & run) != run) {
                    boolean own = false;
                    for (int c : cohort.members[member]) {
                        if (c != skipped && (sections[cohort.sec[c]].mask[d] & run) == run) own = true;
                    }
                    if (!own) return false;
                }
                bits ^= run;
            }
            return true;
        }

        private boolean ownBlock(Coh cohort, int member, int d, int run) {
            for (int c : cohort.members[member]) {
                if ((sections[cohort.sec[c]].mask[d] & run) == run) return true;
            }
            return false;
        }

        int value(Coh cohort) {
            int value = 0;
            for (int[] set : cohort.sets) {
                for (int d = 0; d < day.length; d++) {
                    int bits = 0;
                    for (int c : set) bits |= sections[cohort.sec[c]].mask[d];
                    if (bits == 0) continue;
                    value += 32 - Integer.numberOfLeadingZeros(bits) - Integer.numberOfTrailingZeros(bits)
                            - Integer.bitCount(bits) + 2;
                }
            }
            return value;
        }
    }

    public static List<Scenario> suggest(List<Section> input, List<Cohort> cohorts, int target,
                                         Set<String> requested, Map<String, Integer> caps) {
        return suggest(input, cohorts, target, requested, caps, -1, -1);
    }

    public static List<Scenario> suggest(List<Section> input, List<Cohort> cohorts, int target,
                                         Set<String> requested, Map<String, Integer> caps,
                                         int maxGap, int maxIdle) {
        Search s = new Search();
        s.gapLimit = maxGap;
        s.idleLimit = maxIdle;
        s.sections = input.toArray(new Section[0]);
        Arrays.sort(s.sections, (a, b) -> {
            int c = a.course.compareTo(b.course);
            return c != 0 ? c : a.code.compareTo(b.code);
        });
        Map<String, Integer> courseIndex = new HashMap<>();
        Map<Section, Integer> sectionIndex = new IdentityHashMap<>();
        List<List<Integer>> grouped = new ArrayList<>();
        List<String> names = new ArrayList<>();
        s.hours = new int[s.sections.length];
        Map<String, Integer> hourIds = new HashMap<>();
        for (int i = 0; i < s.sections.length; i++) {
            Section section = s.sections[i];
            Integer c = courseIndex.get(section.course);
            if (c == null) {
                c = grouped.size();
                courseIndex.put(section.course, c);
                grouped.add(new ArrayList<>());
                names.add(section.course);
            }
            grouped.get(c).add(i);
            sectionIndex.put(section, i);
            String key = c + Arrays.toString(section.mask);
            Integer id = hourIds.get(key);
            if (id == null) {
                id = hourIds.size();
                hourIds.put(key, id);
            }
            s.hours[i] = id;
        }
        int courseCount = grouped.size();
        s.courseNames = names.toArray(new String[0]);
        s.byCourse = new int[courseCount][];
        s.courseCap = new int[courseCount];
        for (int c = 0; c < courseCount; c++) {
            s.byCourse[c] = toArray(grouped.get(c));
            Integer cap = caps.get(s.courseNames[c]);
            s.courseCap[c] = cap == null ? -1 : cap;
        }

        s.load = new int[s.sections.length];
        Coh[] all = new Coh[cohorts.size()];
        for (int k = 0; k < all.length; k++) {
            all[k] = prepare(cohorts.get(k), courseCount, courseIndex, sectionIndex);
            for (int c : all[k].courses) s.load[all[k].sec[c]] += all[k].takers[c];
            all[k].value = s.value(all[k]);
            for (int m = 0; m < all[k].members.length; m++) {
                int[] now = s.gaps(all[k], m);
                all[k].maxGap[m] = Math.max(maxGap, now[0]);
                all[k].maxIdle[m] = Math.max(maxIdle, now[1]);
            }
        }

        // istenen paketin almadığı dersleri değiştiren öneri onun programını değiştirmez
        boolean[] wanted = new boolean[courseCount];
        for (String course : requested) {
            Integer c = courseIndex.get(course);
            if (c != null) wanted[c] = true;
        }
        Coh a = all[target];
        for (int k = 0; k < all.length; k++) {
            if (k != target) swaps(s, a, all[k], k, wanted, null);
        }
        solos(s, a, target, wanted);
        Selection selection = select(s, a);
        // düz takas yetmiyorsa tek ek hamleli takaslar da havuza girer
        if (selection.swaps.size() < SWAPS) {
            Extension extension = new Extension(s, a, courseCount);
            for (int k = 0; k < all.length; k++) {
                if (k != target) swaps(s, a, all[k], k, wanted, extension);
            }
            s.found.addAll(extension.found);
            selection = select(s, a);
        }
        return scenarios(s, selection);
    }

    /** Ek hamle aramasının bir çağrı boyunca süren verisi. */
    private static final class Extension {
        final int[][] targetMoves;
        int[][] otherMoves;
        int[] otherSec; // karşı paketin takastan önceki şubeleri
        final Search search;
        final Coh target;
        final List<Candidate> found = new ArrayList<>();
        // eldeki her öneri en çok bir ek hamleliyi gölgeler; bu kadar farklı program tutmak hiçbir şey kaybettirmez
        final int keep;
        int worst = Integer.MAX_VALUE; // bundan pahalı aday artık listeye giremez

        Extension(Search search, Coh target, int courseCount) {
            this.search = search;
            this.target = target;
            targetMoves = new int[courseCount][];
            keep = search.found.size() + 1000;
        }

        void add(Candidate candidate) {
            found.add(candidate);
            if (found.size() < 2 * keep) return;
            found.sort(ORDER);
            Set<String> seen = new HashSet<>();
            int[] after = new int[target.courses.length];
            List<Candidate> kept = new ArrayList<>();
            for (Candidate c : found) {
                if (kept.size() == keep) break;
                if (seen.add(signature(search, target, c, after))) kept.add(c);
            }
            found.clear();
            found.addAll(kept);
            if (kept.size() == keep) worst = kept.get(keep - 1).score;
        }

        void start(Coh other) {
            otherMoves = new int[targetMoves.length][];
            otherSec = other.sec.clone();
        }

        int[] moves(Side side, Coh cohort, int course) {
            int[][] cache = side == Side.TARGET ? targetMoves : otherMoves;
            if (cache[course] == null) cache[course] = PackageAlternatives.moves(search, cohort, course);
            return cache[course];
        }
    }

    private static Coh prepare(Cohort cohort, int courseCount, Map<String, Integer> courseIndex,
                               Map<Section, Integer> sectionIndex) {
        Coh result = new Coh(courseCount, cohort.members.size());
        SortedSet<Integer> union = new TreeSet<>();
        Map<String, int[]> sets = new LinkedHashMap<>();
        for (int m = 0; m < cohort.members.size(); m++) {
            Member member = cohort.members.get(m);
            int[] courses = new int[member.courses.size()];
            for (int i = 0; i < courses.length; i++) {
                String code = member.courses.get(i);
                int c = courseIndex.get(code);
                courses[i] = c;
                union.add(c);
                result.takers[c] += member.students;
                result.sec[c] = sectionIndex.get(cohort.sections.get(code));
            }
            Arrays.sort(courses);
            result.members[m] = courses;
            result.limits[m] = member.limit;
            sets.put(Arrays.toString(courses), courses);
        }
        return new Coh(result, toArray(union), sets.values().toArray(new int[0][]));
    }

    private static int[] toArray(Collection<Integer> values) {
        int[] result = new int[values.size()];
        int i = 0;
        for (int v : values) result[i++] = v;
        return result;
    }

    /** extension null: düz takaslar; değilse yalnız ek hamleliler. */
    private static void swaps(Search s, Coh a, Coh b, int position, boolean[] wanted, Extension extension) {
        int[] open = new int[a.courses.length];
        int n = 0, differing = 0;
        for (int c : a.courses) {
            int mine = a.sec[c], theirs = b.sec[c];
            if (theirs < 0 || s.hours[mine] == s.hours[theirs]) continue;
            differing++;
            if (!s.sections[mine].usable || !s.sections[theirs].usable) continue;
            // yük koşulu ders başına bağımsızdır, kombinasyonlardan önce elenir
            int moved = b.takers[c] - a.takers[c];
            if (s.capOk(c, mine, s.load[mine], s.load[mine] + moved)
                    && s.capOk(c, theirs, s.load[theirs], s.load[theirs] - moved)) {
                open[n++] = c;
            }
        }
        if (n == 0) return;
        boolean sameCourses = Arrays.equals(a.courses, b.courses);
        if (extension != null) extension.start(b);
        swapFrom(s, a, b, position, wanted, open, n, 0, new int[MAX_SWAP], 0, sameCourses ? differing : -1,
                extension);
    }

    private static void swapFrom(Search s, Coh a, Coh b, int position, boolean[] wanted, int[] open, int n,
                                 int from, int[] chosen, int size, int pure, Extension extension) {
        for (int i = from; i < n; i++) {
            chosen[size] = open[i];
            int count = size + 1;
            if (extension != null) {
                exchange(a, b, chosen, count);
                extend(s, a, b, position, wanted, chosen, count, pure >= 0, extension);
                exchange(a, b, chosen, count);
            } else if (count != pure && any(wanted, chosen, count)) {
                // farklı saatlerin hepsi takas edilirse ve ders kümeleri aynıysa yalnız programlar yer değiştirir
                exchange(a, b, chosen, count);
                if (s.valid(a) && s.valid(b) && s.gapsOk(a) && s.gapsOk(b)) s.found.add(swap(s, a, b, position, chosen, count));
                exchange(a, b, chosen, count);
            }
            if (count < MAX_SWAP) {
                swapFrom(s, a, b, position, wanted, open, n, i + 1, chosen, count, pure, extension);
            }
        }
    }

    /** a ve b takas edilmiş haldeyken. */
    private static Candidate swap(Search s, Coh a, Coh b, int position, int[] chosen, int count) {
        int score = s.value(a) - a.value + s.value(b) - b.value;
        return candidate(a, position, chosen, count, score);
    }

    private static Candidate candidate(Coh a, int position, int[] chosen, int count, int score) {
        int[] courses = Arrays.copyOf(chosen, count);
        int[] sections = new int[count];
        for (int j = 0; j < count; j++) sections[j] = a.sec[courses[j]];
        return new Candidate(Type.SWAP, score, position, courses, sections);
    }

    private static void extend(Search s, Coh a, Coh b, int position, boolean[] wanted, int[] chosen, int count,
                               boolean sameCourses, Extension extension) {
        boolean mine = s.valid(a), theirs = s.valid(b);
        if (mine == theirs) return; // ikisi de uyuyorsa düz takas, ikisi de uymuyorsa öneri yok
        Side side = mine ? Side.OTHER : Side.TARGET;
        Coh cohort = mine ? b : a;
        boolean changesRequested = any(wanted, chosen, count);
        // karşı taraftaki hamle hedefi değiştirmez: hedefin saatleri B'nin eskisiyse ya da istenen ders yoksa boşuna
        if (side == Side.OTHER && (!changesRequested || sameCourses && sameHours(s, a, extension.otherSec))) return;
        s.findBlockers(cohort);
        // hamle yapmayan tarafın bedeli bütün adaylarda aynı
        Coh still = side == Side.TARGET ? b : a;
        if (!s.gapsOk(still)) return;
        int stillScore = s.value(still) - still.value;
        Candidate best = null;
        for (int c : s.blockers) {
            if (contains(chosen, count, c)) continue;
            int old = cohort.sec[c];
            if (!(changesRequested || wanted[c]) || !s.prepareProbe(cohort, c)) continue;
            for (int section : extension.moves(side, side == Side.TARGET ? extension.target : b, c)) {
                boolean fits = s.probe(cohort, c, section);
                cohort.sec[c] = section;
                if (fits && s.gapsOk(cohort)
                        && !(side == Side.TARGET && sameCourses && sameHours(s, a, extension.otherSec))) {
                    int score = stillScore + s.value(cohort) - cohort.value;
                    // karşı taraftaki hamlelerde hedefin programı aynı: yalnız en iyisi gerekir
                    if (score <= extension.worst && (side == Side.TARGET || best == null || score < best.score)) {
                        Candidate candidate = candidate(a, position, chosen, count, score);
                        candidate.extraCourse = c;
                        candidate.extraSection = section;
                        candidate.extraIn = side;
                        if (side == Side.TARGET) extension.add(candidate);
                        else best = candidate;
                    }
                }
                cohort.sec[c] = old;
            }
        }
        if (best != null) extension.add(best);
    }

    private static boolean sameHours(Search s, Coh a, int[] sec) {
        for (int c : a.courses) {
            if (s.hours[a.sec[c]] != s.hours[sec[c]]) return false;
        }
        return true;
    }

    private static boolean contains(int[] chosen, int count, int course) {
        for (int j = 0; j < count; j++) {
            if (chosen[j] == course) return true;
        }
        return false;
    }

    private static boolean any(boolean[] wanted, int[] chosen, int count) {
        for (int j = 0; j < count; j++) {
            if (wanted[chosen[j]]) return true;
        }
        return false;
    }

    private static void exchange(Coh a, Coh b, int[] courses, int count) {
        for (int j = 0; j < count; j++) {
            int c = courses[j];
            int keep = a.sec[c];
            a.sec[c] = b.sec[c];
            b.sec[c] = keep;
        }
    }

    private static void solos(Search s, Coh a, int position, boolean[] wanted) {
        int[][] options = new int[a.courses.length][];
        for (int i = 0; i < a.courses.length; i++) options[i] = moves(s, a, a.courses[i]);
        for (int i = 0; i < a.courses.length; i++) {
            int first = a.courses[i];
            int old = a.sec[first];
            for (int x : options[i]) {
                a.sec[first] = x;
                if (wanted[first] && s.valid(a) && s.gapsOk(a)) {
                    s.found.add(new Candidate(Type.SOLO, s.value(a) - a.value, position,
                            new int[]{first}, new int[]{x}));
                }
                for (int j = i + 1; j < a.courses.length; j++) {
                    int second = a.courses[j];
                    if (!wanted[first] && !wanted[second]) continue;
                    int kept = a.sec[second];
                    for (int y : options[j]) {
                        a.sec[second] = y;
                        if (s.valid(a) && s.gapsOk(a)) {
                            s.found.add(new Candidate(Type.SOLO, s.value(a) - a.value, position,
                                    new int[]{first, second}, new int[]{x, y}));
                        }
                    }
                    a.sec[second] = kept;
                }
            }
            a.sec[first] = old;
        }
    }

    /** Dersin geçilebilecek şubeleri: her farklı saat için en az yüklü olan (eşitse kodu küçük). */
    private static int[] moves(Search s, Coh a, int course) {
        int current = a.sec[course];
        int moved = a.takers[course];
        int heaviest = 0;
        Map<Integer, Integer> best = new LinkedHashMap<>();
        for (int i : s.byCourse[course]) {
            heaviest = Math.max(heaviest, s.load[i]);
            if (!s.sections[i].usable || s.hours[i] == s.hours[current]) continue;
            // yeri olmayan şube, aynı saatteki başka bir şubenin önüne geçmesin
            if (!s.capOk(course, i, s.load[i], s.load[i] + moved)) continue;
            Integer other = best.get(s.hours[i]);
            if (other == null || s.load[i] < s.load[other]) best.put(s.hours[i], i);
        }
        if (!s.capOk(course, current, s.load[current], s.load[current] - moved)) return new int[0];
        int ceiling = Math.max(heaviest, moved);
        List<Integer> result = new ArrayList<>();
        for (int i : best.values()) {
            if (s.load[i] + moved <= ceiling) result.add(i);
        }
        return toArray(result);
    }

    private static final class Selection {
        final List<Candidate> swaps = new ArrayList<>(); // önce düz takaslar
        final List<Candidate> solos = new ArrayList<>();
    }

    private static Selection select(Search s, Coh a) {
        s.found.sort(ORDER);
        Selection selection = new Selection();
        List<Candidate> plain = selection.swaps, solos = selection.solos, extended = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int[] after = new int[a.courses.length];
        for (Candidate candidate : s.found) {
            if (plain.size() >= MAX && solos.size() >= MAX) break;
            // hedefin ders ders saatleri daha iyi bir öneriyle aynıysa atılır
            if (!seen.add(signature(s, a, candidate, after))) continue;
            List<Candidate> list = candidate.type == Type.SOLO ? solos
                    : candidate.extraCourse < 0 ? plain : extended;
            if (list.size() < MAX) list.add(candidate);
        }
        selection.swaps.addAll(extended);
        return selection;
    }

    /** Hedefin öneriden sonraki saatleri; a takastan önceki halindeyken de sırasında da aynı sonucu vermeli. */
    private static String signature(Search s, Coh a, Candidate candidate, int[] after) {
        for (int i = 0; i < a.courses.length; i++) {
            int c = a.courses[i];
            int section = a.sec[c];
            int at = Arrays.binarySearch(candidate.courses, c);
            if (at >= 0) section = candidate.sections[at];
            else if (candidate.extraIn == Side.TARGET && candidate.extraCourse == c) section = candidate.extraSection;
            after[i] = s.hours[section];
        }
        return Arrays.toString(after);
    }

    private static List<Scenario> scenarios(Search s, Selection selection) {
        List<Candidate> swaps = selection.swaps, solos = selection.solos;
        int swapCount = Math.min(SWAPS, swaps.size()), soloCount = Math.min(SOLOS, solos.size());
        swapCount += Math.min(MAX - swapCount - soloCount, swaps.size() - swapCount);
        soloCount += Math.min(MAX - swapCount - soloCount, solos.size() - soloCount);
        List<Candidate> chosen = new ArrayList<>(swaps.subList(0, swapCount));
        chosen.addAll(solos.subList(0, soloCount));
        chosen.sort(ORDER);

        List<Scenario> result = new ArrayList<>();
        for (Candidate candidate : chosen) {
            List<String> courses = new ArrayList<>();
            Map<String, Section> sections = new LinkedHashMap<>();
            for (int i = 0; i < candidate.courses.length; i++) {
                String name = s.courseNames[candidate.courses[i]];
                courses.add(name);
                sections.put(name, s.sections[candidate.sections[i]]);
            }
            boolean extra = candidate.extraCourse >= 0;
            result.add(new Scenario(candidate.type, courses,
                    candidate.type == Type.SWAP ? candidate.position : -1, sections,
                    extra ? s.courseNames[candidate.extraCourse] : null, candidate.extraIn,
                    extra ? s.sections[candidate.extraSection] : null));
        }
        return result;
    }
}
