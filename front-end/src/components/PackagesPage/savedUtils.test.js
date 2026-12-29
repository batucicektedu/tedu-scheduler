import {
    accusative, changedText, defaultName, freeName, linkedKeys, payloadProblem, pickPackages, toggleSelection,
} from "./savedUtils";
import { parseStorage } from "./packagesUtils";

const shared = { no: 1, totalStudents: 18, commonCourses: ["ENG 101"], members: [] }
const sec = (course, no) => ({ courseCode: course, sectionCode: `${course}_${no}`, hours: [] })
const pack = (no, studentCount, sections, extra = {}) => ({ no, studentCount, sections, shared: null, ...extra })
const group = (key, packages) => ({
    key, label: `Program ${key.toUpperCase()} (${key.toUpperCase()}) · 2025 · 1. yarıyıl`, packages,
    packageCount: packages.length, studentCount: 99, messages: ["x"], notes: ["y"], unplacedPackages: 1,
})
const usage = (course, ...sections) => ({
    courseCode: course, totalStudents: 99,
    sections: sections.map(no => ({ sectionCode: `${course}_${no}`, students: 99, packages: 9, capacity: 30 })),
})
const result = {
    semesterName: "Güz",
    groups: [
        group("a", [pack(1, 10, [sec("ENG 101", "01")], { shared }), pack(2, 20, [sec("ENG 101", "02")])]),
        group("b", [pack(1, 8, [sec("ENG 101", "01"), sec("MATH 101", "01")], { shared })]),
        group("c", [pack(1, 5, [sec("PHYS 101", "01")])]),
    ],
    sectionUsage: [usage("ENG 101", "01", "02"), usage("MATH 101", "01"), usage("PHYS 101", "01")],
}

test("seçilen paketler: ortak paket birlikte gelir, sayılar ve şube yükleri yeniden hesaplanır", () => {
    const copy = JSON.parse(JSON.stringify(result))
    const picked = pickPackages(result, ["a|1"])
    expect(picked.partial).toBe(true)
    expect(picked.semesterName).toBe("Güz")
    expect(picked.groups.map(g => [g.key, g.packageCount, g.studentCount, g.unplacedPackages, g.messages, g.notes]))
        .toEqual([["a", 1, 10, 0, [], []], ["b", 1, 8, 0, [], []]])
    expect(picked.sectionUsage.map(r => [r.courseCode, r.totalStudents])).toEqual([["ENG 101", 18], ["MATH 101", 8]])
    expect(picked.sectionUsage[0].sections.map(s => [s.students, s.packages, s.capacity]))
        .toEqual([[18, 1, 30], [0, 0, 30]])
    expect(result).toEqual(copy)
    const twin = { ...result, groups: [group("a", [pack(1, 10, []), pack(2, 20, [], { sameAs: 1 })])] }
    expect(pickPackages(twin, ["a|2"]).groups[0].packages[0].sameAs).toBeNull()
})

test("ortak paketin üyeleri birlikte işaretlenir ve kaldırılır", () => {
    expect(linkedKeys(result, "b|1")).toEqual(["a|1", "b|1"])
    const on = toggleSelection(result, new Set(["a|2"]), "b|1", true)
    expect(Array.from(on).sort()).toEqual(["a|1", "a|2", "b|1"])
    expect(Array.from(toggleSelection(result, on, "a|1", false))).toEqual(["a|2"])
})

test("önerilen ad, tarih ve ek", () => {
    const date = new Date(2026, 11, 29)
    expect(defaultName({ groups: [group("cmpe", [])] }, date)).toBe("CMPE 1. yarıyıl · 29.12.2026")
    const many = { groups: ["cmpe", "seng", "a", "b", "c"].map(k => group(k, [])) }
    expect(defaultName(many, date)).toBe("CMPE, SENG +3 · 29.12.2026")
    const one = { partial: true, groups: [group("cmpe", [pack(3, 20, [])])] }
    expect(defaultName(one, date)).toBe("CMPE 1. yarıyıl Paket 3 · 29.12.2026")
    expect([freeName("Ad", []), freeName("IĞDIR", ["ığdır", "Iğdır (2)"])]).toEqual(["Ad", "IĞDIR (3)"])
    expect(changedText("2026-12-29T14:05:09")).toBe("29.12.2026 14:05")
    expect(changedText(undefined)).toBe("")
    expect([1, 2, 3, 6, 9, 10, 20, 40, 100].map(accusative))
        .toEqual(["1'i", "2'yi", "3'ü", "6'yı", "9'u", "10'u", "20'yi", "40'ı", "100'ü"])
})

test("kayıttaki girdiler geri okunur; bilinmeyen sürüm açılmaz", () => {
    const inputs = {
        semesterKey: "2026-001", limit: "4", groupSize: "30", caps: { "ENG 101": "20" }, mergeSmall: true,
        useCapacities: false, maxGap: "2", maxIdle: "",
        rows: [{ planId: 1, term: 1, students: "40", packageCount: "", added: [], removed: [], swapped: [] }],
        timeWindow: { days: ["Mo"], start: 9, end: 17, blocked: [] },
    }
    expect(parseStorage(JSON.stringify(inputs))).toEqual(inputs)
    const payload = { version: 1, inputs, result: { groups: [] } }
    expect(payloadProblem(payload)).toBe("")
    expect(payloadProblem({ ...payload, version: 2 })).toBe("Bu kayıt daha yeni bir sürümle yapılmış, açılamıyor.")
    expect(payloadProblem({ version: 1 })).toBe("Sunucudan anlaşılamayan bir yanıt geldi.")
    expect(payloadProblem(undefined)).toBe("Sunucudan anlaşılamayan bir yanıt geldi.")
})
