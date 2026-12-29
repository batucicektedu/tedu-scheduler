package com.teduscheduler.service;

import java.util.*;

/**
 * Paket üretici çekirdek. Rastgelelik yok: aynı girdi aynı çıktıyı verir.
 * Gün maskesinde bit h = hh:00-hh:50 dersi; gün 0..6 = Mo..Sun.
 */
public final class PackageGenerator {

    public static final int DAYS = 7;
    private static final int NO_LIMIT = 24;
    private static final int EXISTS_NODE_CAP = 2000000;
    private static final int SEARCH_NODE_CAP = 400000;
    private static final long IMPROVE_NODE_BUDGET = 40000000L;
    private static final int MERGE_NODE_CAP = 200000;
    private static final int MAX_PASSES = 8;
    private static final double W_LOAD = 3, W_OVER = 8, W_OWN = 4, CAP_BASE = 1e6, CAP_PER_STUDENT = 1e3, EPS = 1e-6;

    private PackageGenerator() {
    }

    public enum Status { OK, LIMIT_RAISED, CONFLICT, GAVE_UP }

    public static final class Section {
        public final String course;
        public final String code;
        private final int[] mask;
        /** Kayıtlı şube kapasitesi; -1: yok. Aşılmamaya çalışılır, paket açıkta bırakmaz. */
        private final int cap;

        public Section(String course, String code, int[] mask) {
            this(course, code, mask, -1);
        }

        public Section(String course, String code, int[] mask, int cap) {
            this.cap = cap;
            this.course = course;
            this.code = code;
            this.mask = mask.clone();
        }

        public int mask(int day) {
            return mask[day];
        }
    }

    public static final class Group {
        public final String key;
        public final List<String> courses;
        public final int students;
        public final int packages;
        /** Paket sayısı otomatik bulunan grupta paket başına en çok öğrenci; 0 = sayı elle verildi, birleştirilmez. */
        public final int each;

        public Group(String key, List<String> courses, int students, int packages) {
            this(key, courses, students, packages, 0);
        }

        public Group(String key, List<String> courses, int students, int packages, int each) {
            this.key = key;
            this.courses = courses;
            this.students = students;
            this.packages = packages;
            this.each = each;
        }
    }

    public static final class Options {
        public final boolean mergeSmall;
        public final int packageSize;

        public Options(boolean mergeSmall, int packageSize) {
            this.mergeSmall = mergeSmall;
            this.packageSize = packageSize;
        }
    }

    public static final class Member {
        public final String key;
        public final int students;
        public final int packageNo;

        Member(String key, int students, int packageNo) {
            this.key = key;
            this.students = students;
            this.packageNo = packageNo;
        }
    }

    /** Ortak paket; bütün üyelerin Pack'i aynı nesneyi gösterir. */
    public static final class Shared {
        public final int no;
        public final int students;
        /** En az iki üyenin aldığı dersler, sıralı. */
        public final List<String> commonCourses;
        /** İstek sırasıyla. */
        public final List<Member> members;

        Shared(int no, int students, List<String> commonCourses, List<Member> members) {
            this.no = no;
            this.students = students;
            this.commonCourses = commonCourses;
            this.members = members;
        }
    }

    public static final class Pack {
        public final int no;
        public final int size;
        /** İstekteki ders sırasıyla. */
        public final List<Section> sections;
        /** Paket başka gruplarla ortak değilse null. */
        public final Shared shared;

        Pack(int no, int size, List<Section> sections, Shared shared) {
            this.no = no;
            this.size = size;
            this.sections = sections;
            this.shared = shared;
        }
    }

    public static final class Unplaced {
        public final int no;
        public final int size;
        /** Hiçbir şubesinde yer kalmayan dersler. */
        public final List<String> full;

        Unplaced(int no, int size, List<String> full) {
            this.no = no;
            this.size = size;
            this.full = full;
        }
    }

    public static final class GroupResult {
        public final String key;
        public Status status = Status.OK;
        public int limit;
        public boolean proven = true;
        public final List<String[]> pairs = new ArrayList<>();
        public final List<String> removable = new ArrayList<>();
        public final List<Pack> packages = new ArrayList<>();
        public final List<Unplaced> unplaced = new ArrayList<>();

        GroupResult(String key, int limit) {
            this.key = key;
            this.limit = limit;
        }
    }

    private static final class Sec {
        final Section src;
        final int id;
        final int[] mask;
        final int cap; // -1: kontenjan yok
        final boolean hard; // elle girilen sınır: paket açıkta kalabilir
        final double weight; // aşım bedelinin çarpanı
        final int students; // ortak pakette bu dersi alanlar; 0: paketin tamamı

        Sec(Section src, int id, int cap, boolean hard, double weight, int[] mask, int students) {
            this.src = src;
            this.id = id;
            this.mask = mask;
            this.cap = cap;
            this.hard = hard;
            this.weight = weight;
            this.students = students;
        }

        int count(int packageSize) {
            return students == 0 ? packageSize : students;
        }
    }

    private static final class Domain {
        final String course;
        final Sec[] all;
        /** Saatleri aynı olan şubeler, ilk görülme sırasıyla. */
        final Sec[][] same;

        Domain(List<Sec> sections) {
            course = sections.get(0).src.course;
            all = sections.toArray(new Sec[0]);
            Map<String, List<Sec>> byHours = new LinkedHashMap<>();
            for (Sec s : all) {
                String key = Arrays.toString(s.mask);
                List<Sec> list = byHours.get(key);
                if (list == null) {
                    list = new ArrayList<>();
                    byHours.put(key, list);
                }
                list.add(s);
            }
            same = new Sec[byHours.size()][];
            int i = 0;
            for (List<Sec> list : byHours.values()) same[i++] = list.toArray(new Sec[0]);
        }
    }

    private static final class Work {
        final int gi;
        final Group group;
        final Domain[] domains;
        final GroupResult out;
        Sec[] witness;
        /** Yalnız ortak pakette dolu. */
        List<Part> members;
        Shared shared;

        Work(int gi, Group group, Domain[] domains, GroupResult out) {
            this.gi = gi;
            this.group = group;
            this.domains = domains;
            this.out = out;
        }
    }

    /** Bir grubun ortak pakete girebilecek paketi. */
    private static final class Part {
        final Work work;
        final int no;
        int size;

        Part(Work work, int no, int size) {
            this.work = work;
            this.no = no;
            this.size = size;
        }
    }

    private static final class Bin {
        final List<Part> parts = new ArrayList<>();
        final Part host; // büyük grubun son paketi; küçüklerle açılanda null
        int total;

        Bin(Part first, boolean hosted) {
            host = hosted ? first : null;
            add(first);
        }

        void add(Part part) {
            parts.add(part);
            total += part.size;
        }
    }

    private static final class Pk {
        final Work work;
        final int no;
        final int size;
        final double combos;
        Sec[] pick;

        Pk(Work work, int no, int size, double combos) {
            this.work = work;
            this.no = no;
            this.size = size;
            this.combos = combos;
        }
    }

    private static final class State {
        final int[] load;
        final double ref;
        final int reqL;
        long nodes;

        State(int sections, double ref, int reqL) {
            this.load = new int[sections];
            this.ref = ref;
            this.reqL = reqL;
        }
    }

    public static List<GroupResult> generate(List<Section> sections, List<Group> groups, int reqL,
                                             Map<String, Integer> caps) {
        return generate(sections, groups, reqL, caps, new Options(false, 0));
    }

    public static List<GroupResult> generate(List<Section> sections, List<Group> groups, int reqL,
                                             Map<String, Integer> caps, Options options) {
        List<Section> sorted = new ArrayList<>(sections);
        sorted.sort((a, b) -> {
            int c = a.course.compareTo(b.course);
            return c != 0 ? c : a.code.compareTo(b.code);
        });
        // kesin sınır ile kayıtlı kapasite birlikteyse kesin sınırın aşımı çok daha pahalı olmalı
        boolean stored = false;
        for (Section s : sorted) stored |= s.cap >= 0 && (caps == null || caps.get(s.course) == null);
        double hardWeight = stored && !options.mergeSmall ? 1e3 : 1;
        Map<String, List<Sec>> byCourse = new HashMap<>();
        for (int i = 0; i < sorted.size(); i++) {
            Section s = sorted.get(i);
            Integer cap = caps == null ? null : caps.get(s.course);
            List<Sec> list = byCourse.get(s.course);
            if (list == null) {
                list = new ArrayList<>();
                byCourse.put(s.course, list);
            }
            list.add(cap == null ? new Sec(s, i, s.cap, false, 1, s.mask, 0)
                    : new Sec(s, i, cap, true, hardWeight, s.mask, 0));
        }

        List<Work> works = new ArrayList<>();
        for (int gi = 0; gi < groups.size(); gi++) {
            works.add(prepare(gi, groups.get(gi), byCourse, reqL));
        }

        List<Bin> bins = options.mergeSmall
                ? merge(works, byCourse, largestCaps(byCourse), options.packageSize) : Collections.<Bin>emptyList();
        Part[] merged = new Part[works.size()];
        for (Bin bin : bins) {
            for (Part part : bin.parts) merged[part.work.gi] = part;
        }

        List<Pk> pk = new ArrayList<>();
        for (Work w : works) {
            if (w.out.limit == 0) continue;
            double combos = combos(w);
            Part part = merged[w.gi];
            // ortak pakete giden paket ayrı kurulur; kalan öğrenciler diğer paketlere bölünür
            int count = w.group.packages - (part == null ? 0 : 1);
            int students = w.group.students - (part == null ? 0 : part.size);
            for (int i = 0; i < count; i++) {
                int size = students / count + (i < students % count ? 1 : 0);
                pk.add(new Pk(w, i + 1, size, combos));
            }
        }
        int sharedNo = 0;
        for (Bin bin : bins) {
            Work w = sharedWork(bin.parts, byCourse, bin.parts.get(0).work.out.limit, ++sharedNo);
            pk.add(new Pk(w, bin.parts.get(0).no, bin.total, combos(w)));
        }
        long total = 0;
        for (Pk p : pk) total += p.size;
        State st = new State(sorted.size(), Math.max(1.0, (double) total / Math.max(1, pk.size())), reqL);

        // en az seçeneği olan önce yerleşir
        pk.sort((a, b) -> {
            int c = Double.compare(a.combos, b.combos);
            if (c != 0) return c;
            c = Integer.compare(a.work.gi, b.work.gi);
            return c != 0 ? c : Integer.compare(a.no, b.no);
        });
        for (Pk p : pk) {
            CheapestSearch b = cheapest(p.work, p.size, st, Double.POSITIVE_INFINITY, false);
            p.pick = b != null ? b.out : p.work.witness;
            put(st, p, 1);
        }

        improve(pk, st);
        // bölümler bölünmesin istendiğinde sınır yüzünden paket çıkarılmaz
        if (!options.mergeSmall) enforceCaps(pk, st);
        collect(pk, st);

        List<GroupResult> result = new ArrayList<>();
        for (Work w : works) {
            w.out.packages.sort((a, b) -> Integer.compare(a.no, b.no));
            w.out.unplaced.sort((a, b) -> Integer.compare(a.no, b.no));
            result.add(w.out);
        }
        return result;
    }

    private static Work prepare(int gi, Group g, Map<String, List<Sec>> byCourse, int reqL) {
        Domain[] domains = new Domain[g.courses.size()];
        for (int i = 0; i < domains.length; i++) {
            List<Sec> list = byCourse.get(g.courses.get(i));
            if (list == null) throw new IllegalArgumentException("No section for course " + g.courses.get(i));
            domains[i] = new Domain(list);
        }
        sortDomains(domains);
        Work w = new Work(gi, g, domains, new GroupResult(g.key, reqL));
        GroupResult r = w.out;

        Found e = exists(domains, reqL, w);
        if (e == Found.FOUND) return w;
        if (e == Found.UNKNOWN) r.proven = false;
        Found any = exists(domains, NO_LIMIT, null);
        if (any != Found.FOUND) {
            r.status = any == Found.UNKNOWN ? Status.GAVE_UP : Status.CONFLICT;
            r.limit = 0;
            for (int i = 0; i < domains.length; i++) {
                for (int j = i + 1; j < domains.length; j++) {
                    if (alwaysOverlap(domains[i], domains[j])) {
                        r.pairs.add(new String[]{domains[i].course, domains[j].course});
                    }
                }
            }
        } else {
            r.status = Status.LIMIT_RAISED;
            int L = reqL + 1;
            for (; ; L++) {
                Found x = exists(domains, L, w);
                if (x == Found.FOUND) break;
                if (x == Found.UNKNOWN) r.proven = false;
            }
            r.limit = L;
        }
        if (domains.length > 1) {
            for (int i = 0; i < domains.length; i++) {
                Domain[] rest = new Domain[domains.length - 1];
                for (int j = 0, n = 0; j < domains.length; j++) {
                    if (j != i) rest[n++] = domains[j];
                }
                if (exists(rest, reqL, null) == Found.FOUND) r.removable.add(domains[i].course);
            }
        }
        return w;
    }

    private static double combos(Work w) {
        double combos = 1;
        for (Domain d : w.domains) combos *= d.same.length;
        return combos;
    }

    // ---- küçük grupları ortak pakete toplama ----

    /** Ders başına en büyük şube sınırı (ortak paket bir şubeye sığmalı); sınırsız şubesi olan ders yoktur. */
    private static Map<String, Integer> largestCaps(Map<String, List<Sec>> byCourse) {
        Map<String, Integer> result = new HashMap<>();
        for (Map.Entry<String, List<Sec>> e : byCourse.entrySet()) {
            int max = -1;
            for (Sec s : e.getValue()) {
                if (s.cap < 0) {
                    max = -1;
                    break;
                }
                max = Math.max(max, s.cap);
            }
            if (max >= 0) result.put(e.getKey(), max);
        }
        return result;
    }

    /** Yalnız en az iki üyeli kutular döner; ilk üyenin istek sırasıyla, üyeler de istek sırasıyla. */
    private static List<Bin> merge(List<Work> works, Map<String, List<Sec>> byCourse, Map<String, Integer> caps,
                                   int packageSize) {
        List<Bin> bins = new ArrayList<>();
        List<Work> small = new ArrayList<>();
        for (Work w : works) {
            if (w.group.each == 0 || w.out.limit == 0) continue;
            int k = w.group.packages;
            if (k == 1) small.add(w);
            else bins.add(new Bin(new Part(w, k, w.group.students - (k - 1) * w.group.each), true));
        }
        small.sort((a, b) -> Integer.compare(b.group.students, a.group.students));
        for (Work w : small) {
            Part part = new Part(w, 1, w.group.students);
            List<Bin> allowed = new ArrayList<>();
            for (Bin bin : bins) {
                if (fits(bin, w, caps, packageSize)) allowed.add(bin);
            }
            // sıralama kararlı: eşitlikte eski kutu önde
            allowed.sort((a, b) -> {
                int c = Integer.compare(commonWithUnion(b, w), commonWithUnion(a, w));
                return c != 0 ? c : Integer.compare(b.total, a.total);
            });
            Bin chosen = null;
            for (Bin bin : allowed) {
                List<Part> parts = new ArrayList<>(bin.parts);
                parts.add(part);
                if (sharedWork(parts, byCourse, w.out.limit, 0) != null) {
                    chosen = bin;
                    break;
                }
            }
            if (chosen != null) chosen.add(part);
            else bins.add(new Bin(part, false));
        }
        List<Bin> result = new ArrayList<>();
        for (Bin bin : bins) {
            if (bin.parts.size() < 2) continue;
            if (bin.host != null) resizeHost(bin, caps, packageSize);
            bin.parts.sort((a, b) -> Integer.compare(a.work.gi, b.work.gi));
            result.add(bin);
        }
        result.sort((a, b) -> Integer.compare(a.parts.get(0).work.gi, b.parts.get(0).work.gi));
        return result;
    }

    private static boolean fits(Bin bin, Work w, Map<String, Integer> caps, int packageSize) {
        if (bin.total + w.group.students > packageSize) return false;
        for (Part part : bin.parts) {
            List<String> other = part.work.group.courses;
            int common = 0;
            for (String course : w.group.courses) {
                if (other.contains(course)) common++;
            }
            if (common == 0 || 2 * common < Math.min(other.size(), w.group.courses.size())) return false;
            if (part.work.out.limit != w.out.limit) return false;
        }
        for (String course : w.group.courses) {
            Integer cap = caps.get(course);
            if (cap == null) continue;
            int takers = takers(bin.parts, course);
            if (takers > 0 && takers + w.group.students > cap) return false;
        }
        return true;
    }

    private static int takers(List<Part> parts, String course) {
        int count = 0;
        for (Part part : parts) {
            if (part.work.group.courses.contains(course)) count += part.size;
        }
        return count;
    }

    private static int commonWithUnion(Bin bin, Work w) {
        int count = 0;
        for (String course : w.group.courses) {
            if (takers(bin.parts, course) > 0) count++;
        }
        return count;
    }

    // misafir alan büyük grubun son paketi küçülür, boşalanlar diğer paketlerine gider
    private static void resizeHost(Bin bin, Map<String, Integer> caps, int packageSize) {
        Part host = bin.host;
        Group g = host.work.group;
        int guests = bin.total - host.size;
        int last = Math.min(g.students / g.packages, packageSize - guests);
        for (String course : g.courses) {
            Integer cap = caps.get(course);
            if (cap == null) continue;
            int guestTakers = takers(bin.parts, course) - host.size;
            if (guestTakers > 0) last = Math.min(last, cap - guestTakers);
        }
        host.size = Math.max(1, last);
        bin.total = guests + host.size;
    }

    /**
     * Ortak paketin araması. Her farklı ders kümesine ayrı bir sanal hafta verilir: çakışma ve üst üste
     * sınırı üye bazında tutar, ortak ders herkes için aynı şube olur. Program yoksa null.
     */
    private static Work sharedWork(List<Part> parts, Map<String, List<Sec>> byCourse, int limit, int sharedNo) {
        List<Set<String>> sets = new ArrayList<>();
        Set<String> union = new TreeSet<>();
        Set<String> common = new TreeSet<>();
        for (Part part : parts) {
            Set<String> set = new HashSet<>(part.work.group.courses);
            if (!sets.contains(set)) sets.add(set);
            for (String course : set) {
                if (!union.add(course)) common.add(course);
            }
        }
        Domain[] domains = new Domain[union.size()];
        int i = 0;
        for (String course : union) {
            int students = takers(parts, course);
            List<Sec> list = new ArrayList<>();
            for (Sec s : byCourse.get(course)) {
                int[] mask = new int[DAYS * sets.size()];
                for (int w = 0; w < sets.size(); w++) {
                    if (sets.get(w).contains(course)) System.arraycopy(s.mask, 0, mask, DAYS * w, DAYS);
                }
                list.add(new Sec(s.src, s.id, s.cap, s.hard, s.weight, mask, students));
            }
            domains[i++] = new Domain(list);
        }
        sortDomains(domains);

        int total = 0;
        List<Member> members = new ArrayList<>();
        for (Part part : parts) {
            total += part.size;
            members.add(new Member(part.work.group.key, part.size, part.no));
        }
        Work first = parts.get(0).work;
        Work work = new Work(first.gi, new Group(first.group.key, new ArrayList<>(union), total, 1), domains,
                new GroupResult(first.group.key, limit));
        if (exists(domains, limit, work, MERGE_NODE_CAP) != Found.FOUND) return null;
        work.members = parts;
        work.shared = new Shared(sharedNo, total, new ArrayList<>(common), members);
        return work;
    }

    private static void sortDomains(Domain[] domains) {
        Arrays.sort(domains, (a, b) -> a.all.length != b.all.length
                ? Integer.compare(a.all.length, b.all.length)
                : a.course.compareTo(b.course));
    }

    private static boolean alwaysOverlap(Domain a, Domain b) {
        for (Sec x : a.all) {
            for (Sec y : b.all) {
                if (!overlaps(x.mask, y)) return false;
            }
        }
        return true;
    }

    private static void improve(List<Pk> pk, State st) {
        int pass = 0;
        boolean changed = true;
        while (changed && pass < MAX_PASSES && st.nodes < IMPROVE_NODE_BUDGET) {
            changed = false;
            pass++;
            for (Pk p : pk) {
                if (p.pick == null || st.nodes >= IMPROVE_NODE_BUDGET) continue;
                put(st, p, -1);
                CheapestSearch b = cheapest(p.work, p.size, st, costNow(p, st), false);
                if (b != null) {
                    p.pick = b.out;
                    changed = true;
                }
                put(st, p, 1);
            }
        }
    }

    // kontenjan kesin: en çok aşımı gideren paketi çıkar, sonra boş yer kaldıysa yeniden dene
    private static void enforceCaps(List<Pk> pk, State st) {
        for (; ; ) {
            Pk worst = null;
            int worstGain = 0;
            for (Pk p : pk) {
                if (p.pick == null) continue;
                int gain = 0;
                for (Sec s : p.pick) {
                    int over = s.hard ? Math.max(0, st.load[s.id] - s.cap) : 0;
                    gain += Math.min(over, p.size);
                }
                if (gain > worstGain) {
                    worstGain = gain;
                    worst = p;
                }
            }
            if (worst == null) break;
            put(st, worst, -1);
            worst.pick = null;
        }
        for (Pk p : pk) {
            if (p.pick != null) continue;
            CheapestSearch b = cheapest(p.work, p.size, st, Double.POSITIVE_INFINITY, true);
            if (b != null) {
                p.pick = b.out;
                put(st, p, 1);
            }
        }
    }

    private static void collect(List<Pk> pk, State st) {
        for (Pk p : pk) {
            if (p.pick != null) {
                if (p.work.members == null) {
                    p.work.out.packages.add(new Pack(p.no, p.size, chosen(p.pick, p.work.group), null));
                } else {
                    for (Part part : p.work.members) {
                        part.work.out.packages.add(new Pack(part.no, part.size,
                                chosen(p.pick, part.work.group), p.work.shared));
                    }
                }
            } else {
                List<String> full = new ArrayList<>();
                for (Domain d : p.work.domains) {
                    boolean isFull = true;
                    for (Sec s : d.all) {
                        if (!s.hard || st.load[s.id] + p.size <= s.cap) {
                            isFull = false;
                            break;
                        }
                    }
                    if (isFull) full.add(d.course);
                }
                p.work.out.unplaced.add(new Unplaced(p.no, p.size, full));
            }
        }
    }

    /** Grubun kendi dersleri, istekteki sırayla. */
    private static List<Section> chosen(Sec[] pick, Group group) {
        List<Section> result = new ArrayList<>();
        for (String course : group.courses) {
            for (Sec s : pick) {
                if (s.src.course.equals(course)) {
                    result.add(s.src);
                    break;
                }
            }
        }
        return result;
    }

    private static void put(State st, Pk p, int sign) {
        for (Sec s : p.pick) st.load[s.id] += sign * s.count(p.size);
    }

    private static double costNow(Pk p, State st) {
        double c = 0;
        int[] day = new int[p.pick[0].mask.length];
        for (Sec s : p.pick) {
            c += sectionCost(s, st.load[s.id], s.count(p.size), st.ref);
            add(day, s);
        }
        return c + scheduleCost(day, p.pick, p.pick.length, st.reqL);
    }

    // ---- maske işlemleri (sıcak yol: nesne üretmez) ----

    private static void add(int[] day, Sec s) {
        for (int d = 0; d < s.mask.length; d++) day[d] |= s.mask[d];
    }

    private static void remove(int[] day, Sec s) {
        for (int d = 0; d < s.mask.length; d++) day[d] &= ~s.mask[d];
    }

    private static boolean overlaps(int[] day, Sec s) {
        for (int d = 0; d < s.mask.length; d++) {
            if ((day[d] & s.mask[d]) != 0) return true;
        }
        return false;
    }

    /** m maskesinin en alttaki kesintisiz koşusu. */
    static int lowestRun(int m) {
        return m & ~(m + (m & -m));
    }

    // koşu tek şubenin kendi bloğu mu
    private static boolean ownBlock(Sec[] picked, int n, int d, int run) {
        for (int j = 0; j < n; j++) {
            if ((picked[j].mask[d] & run) == run) return true;
        }
        return false;
    }

    // eklenen şubenin günlerinde sınır aşılıyor mu
    private static boolean limitOk(int[] day, Sec[] picked, int n, Sec added, int L) {
        for (int d = 0; d < added.mask.length; d++) {
            if (added.mask[d] == 0) continue;
            int m = day[d];
            while (m != 0) {
                int run = lowestRun(m);
                if (Integer.bitCount(run) > L && !ownBlock(picked, n, d, run)) return false;
                m ^= run;
            }
        }
        return true;
    }

    // boş saat bedeli: 1 saat 1, 2 saat 3, 3 saat 6, 4+ saat 2.5 x saat
    private static double idleCost(int mask) {
        double c = 0;
        int previousEnd = -1;
        int m = mask;
        while (m != 0) {
            int run = lowestRun(m);
            if (previousEnd >= 0) {
                int gap = Integer.numberOfTrailingZeros(run) - previousEnd;
                c += gap == 1 ? 1 : gap == 2 ? 3 : gap == 3 ? 6 : 2.5 * gap;
            }
            previousEnd = 32 - Integer.numberOfLeadingZeros(run);
            m ^= run;
        }
        return c;
    }

    // programın kendi bedeli: boş saatler + İSTENEN sınırı aşan koşular
    private static double scheduleCost(int[] day, Sec[] picked, int n, int reqL) {
        double c = 0;
        for (int d = 0; d < day.length; d++) {
            if (day[d] == 0) continue;
            c += idleCost(day[d]);
            int m = day[d];
            while (m != 0) {
                int run = lowestRun(m);
                int length = Integer.bitCount(run);
                if (length > reqL) c += (ownBlock(picked, n, d, run) ? W_OWN : W_OVER) * (length - reqL);
                m ^= run;
            }
        }
        return c;
    }

    private static double sectionCost(Sec s, int load, int size, double ref) {
        double cost = W_LOAD * (2.0 * load * size + (double) size * size) / (ref * ref);
        if (s.cap >= 0) {
            int before = Math.max(0, load - s.cap);
            int after = Math.max(0, load + size - s.cap);
            if (after > before) cost += s.weight * (CAP_BASE + CAP_PER_STUDENT * (after - before));
        }
        return cost;
    }

    // ---- kesin arama: sınır L ile tek bir geçerli program var mı ----

    private enum Found { FOUND, NONE, UNKNOWN }

    private static final class ExistsSearch {
        final Sec[][] dom;
        final int limit;
        final int nodeCap;
        final int[] day;
        final Sec[] pick;
        int nodes;
        boolean capped;

        ExistsSearch(Sec[][] dom, int limit, int nodeCap) {
            this.dom = dom;
            this.limit = limit;
            this.nodeCap = nodeCap;
            this.day = new int[dom[0][0].mask.length];
            this.pick = new Sec[dom.length];
        }

        boolean rec(int i) {
            if (i == dom.length) return true;
            for (Sec s : dom[i]) {
                if (capped) return false;
                if (++nodes > nodeCap) {
                    capped = true;
                    return false;
                }
                if (overlaps(day, s)) continue;
                add(day, s);
                pick[i] = s;
                if (limitOk(day, pick, i + 1, s, limit) && rec(i + 1)) return true;
                remove(day, s);
            }
            return false;
        }
    }

    private static Found exists(Domain[] domains, int limit, Work witnessTarget) {
        return exists(domains, limit, witnessTarget, EXISTS_NODE_CAP);
    }

    private static Found exists(Domain[] domains, int limit, Work witnessTarget, int nodeCap) {
        Sec[][] dom = new Sec[domains.length][];
        for (int i = 0; i < domains.length; i++) {
            dom[i] = new Sec[domains[i].same.length];
            for (int j = 0; j < dom[i].length; j++) dom[i][j] = domains[i].same[j][0];
        }
        Arrays.sort(dom, (a, b) -> Integer.compare(a.length, b.length));
        ExistsSearch search = new ExistsSearch(dom, limit, nodeCap);
        if (search.rec(0)) {
            if (witnessTarget != null) witnessTarget.witness = search.pick.clone();
            return Found.FOUND;
        }
        return search.capped ? Found.UNKNOWN : Found.NONE;
    }

    // ---- en ucuz geçerli program (dal-sınır) ----

    private static final class CheapestSearch {
        final Sec[][] dom;
        final double[][] cost;
        final double[] lowerBound;
        final int limit;
        final int reqL;
        final int[] day;
        final Sec[] pick;
        final Sec[] out;
        double best;
        boolean found;
        int nodes;

        CheapestSearch(Sec[][] dom, double[][] cost, int limit, int reqL, double bound) {
            this.dom = dom;
            this.cost = cost;
            this.limit = limit;
            this.reqL = reqL;
            this.best = bound;
            this.day = new int[dom[0][0].mask.length];
            this.pick = new Sec[dom.length];
            this.out = new Sec[dom.length];
            this.lowerBound = new double[dom.length + 1];
            for (int i = dom.length - 1; i >= 0; i--) lowerBound[i] = lowerBound[i + 1] + cost[i][0];
        }

        void rec(int i, double soFar) {
            if (i == dom.length) {
                double c = soFar + scheduleCost(day, pick, dom.length, reqL);
                if (c < best - EPS) {
                    best = c;
                    found = true;
                    System.arraycopy(pick, 0, out, 0, pick.length);
                }
                return;
            }
            for (int j = 0; j < dom[i].length; j++) {
                Sec s = dom[i][j];
                double c = cost[i][j];
                if (soFar + c + lowerBound[i + 1] >= best - EPS) break;
                if (nodes >= SEARCH_NODE_CAP) return;
                nodes++;
                if (overlaps(day, s)) continue;
                add(day, s);
                pick[i] = s;
                if (limitOk(day, pick, i + 1, s, limit)) rec(i + 1, soFar + c);
                remove(day, s);
            }
        }
    }

    /**
     * bound'dan ucuz program yoksa null. hard=true: kontenjanı aşacak şube hiç denenmez.
     */
    private static CheapestSearch cheapest(Work w, int size, State st, double bound, boolean hard) {
        int k = w.domains.length;
        Sec[][] dom = new Sec[k][];
        double[][] cost = new double[k][];
        for (int i = 0; i < k; i++) {
            Sec[][] same = w.domains[i].same;
            Sec[] choice = new Sec[same.length];
            double[] price = new double[same.length];
            int n = 0;
            for (Sec[] group : same) {
                Sec best = null;
                double bestCost = 0;
                for (Sec s : group) {
                    if (hard && s.hard && st.load[s.id] + size > s.cap) continue;
                    double c = sectionCost(s, st.load[s.id], s.count(size), st.ref);
                    if (best == null || c < bestCost - EPS) {
                        best = s;
                        bestCost = c;
                    }
                }
                if (best == null) continue;
                // (bedel, id) sırasına araya ekleme
                int at = n;
                while (at > 0 && (price[at - 1] > bestCost
                        || (price[at - 1] == bestCost && choice[at - 1].id > best.id))) {
                    choice[at] = choice[at - 1];
                    price[at] = price[at - 1];
                    at--;
                }
                choice[at] = best;
                price[at] = bestCost;
                n++;
            }
            if (n == 0) return null;
            dom[i] = n == choice.length ? choice : Arrays.copyOf(choice, n);
            cost[i] = price;
        }
        CheapestSearch search = new CheapestSearch(dom, cost, w.out.limit, st.reqL, bound);
        search.rec(0, 0);
        st.nodes += search.nodes;
        return search.found ? search : null;
    }
}
