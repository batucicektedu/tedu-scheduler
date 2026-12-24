import {
    capsText, fairShare,
    addCourse, autoPackageCount, buildRequest, courseColors, errorText, gridRange, hoursText, inLongRun,
    inputSignature, isBadCap, longRunText, mergedBlocks, newRow, offeredMap, parseStorage, removeCourse,
    rowCourses, rowProblems, summaryCounts, swapCourse,
} from "./packagesUtils"

const offered = offeredMap(["CMPE 113", "TUR 101", "TUR 150", "ELL 403-O"]
    .map(code => ({ code, name: code, sectionCount: 2 })))
const items = [
    { itemType: "COURSE", code: "CMPE 113" },
    { itemType: "COURSE", code: "TUR 101", alternativeCode: "TUR 150" },
    { itemType: "COURSE", code: "ELL 403" },
    { itemType: "COURSE", code: "MATH 210" },
    { itemType: "ELECTIVE", name: "Serbest Seçmeli" },
]
const codes = (row) => rowCourses(items, offered, row).chosen.map(c => c.code)

test("paket sayısı yukarı yuvarlanır", () => {
    expect(autoPackageCount("136", "25")).toBe(6)
    expect(autoPackageCount("25", "25")).toBe(1)
    expect(autoPackageCount("", "25")).toBeNull()
})

test("açılan, açılmayan ve seçmeli dersler ayrılır", () => {
    const result = rowCourses(items, offered, newRow(1, 1))
    expect(result.chosen.map(c => c.code)).toEqual(["CMPE 113", "TUR 101"])
    expect(result.chosen[1].swapTo).toBe("TUR 150")
    expect(result.notOffered).toEqual(["ELL 403 (ELL 403-O açık, gerekirse ekleyin)", "MATH 210"])
    expect(result.electives).toEqual(["Serbest Seçmeli"])
})

test("değiştirme, çıkarma ve geri ekleme", () => {
    let row = swapCourse(newRow(1, 1), "TUR 101")
    expect(codes(row)).toEqual(["CMPE 113", "TUR 150"])
    row = removeCourse(row, rowCourses(items, offered, row).chosen[1])
    expect(codes(row)).toEqual(["CMPE 113"])
    row = addCourse(row, items, "TUR 101")
    expect(codes(row)).toEqual(["CMPE 113", "TUR 101"])
    row = addCourse(row, items, "ELL 403-O")
    expect(codes(row)).toEqual(["CMPE 113", "TUR 101", "ELL 403-O"])
    expect(rowCourses(items, offered, row).notOffered).toEqual(["MATH 210"])
})

test("elle eklenen ders açılmıyorsa açılmamış diye yazılır", () => {
    const result = rowCourses([], offered, { ...newRow(1, 1), added: ["YOK 100"] })
    expect(result.chosen).toEqual([])
    expect(result.notOffered).toEqual(["YOK 100"])
})

test("şube sınırı ve paket sayısı denetimi", () => {
    expect(["", undefined, "1", "26"].some(isBadCap)).toBe(false)
    expect(["0", "-1", "2.5", "a"].every(isBadCap)).toBe(true)
    const row = { ...newRow(1, 1), students: "3", packageCount: "4" }
    expect(rowProblems(row, ["A"], "25").packageCount).toBe("Öğrenci sayısından fazla olamaz")
    expect(rowProblems({ ...row, packageCount: "3" }, ["A"], "25")).toEqual({})
})

test("saat yazısı ve birleşen bloklar (bitiş hariç)", () => {
    expect(hoursText([{ day: "Mo", start: 9, end: 11 }, { day: "We", start: 13, end: 15 }]))
        .toBe("Pzt 09–11, Çar 13–15")
    expect(hoursText([])).toBe("Saati belli değil")
    const section = {
        courseCode: "MATH 101", sectionCode: "MATH 101_02",
        hours: [{ day: "Mo", start: 10, end: 11 }, { day: "Mo", start: 9, end: 10 }, { day: "Sat", start: 14, end: 15 }],
    }
    expect(mergedBlocks([section]).map(b => [b.day, b.start, b.end])).toEqual([["Mo", 9, 11], ["Sat", 14, 15]])
    expect(gridRange([{ sections: [section] }])).toEqual({ days: ["Mo", "Tu", "We", "Th", "Fr", "Sat"], start: 9, end: 15 })
    expect(gridRange([{ sections: [{ hours: [] }] }])).toBeNull()
})

test("uzun dizi yazısı ve işaretlenen bloklar", () => {
    const run = { day: "Tu", start: 9, end: 14, courseCodes: ["PSY 203", "PSY 217"], singleBlock: false }
    expect(longRunText(run)).toBe("Sal 09–14: PSY 203 + PSY 217, 5 saat üst üste; sınırı aşıyor")
    expect(longRunText({ day: "Tu", start: 9, end: 13, courseCodes: ["ARCH 111"], singleBlock: true }))
        .toBe("Sal 09–13: ARCH 111 tek başına 4 saat, bölünemez")
    expect(inLongRun({ day: "Tu", start: 9, end: 11, courseCode: "PSY 203" }, [run])).toBe(true)
    expect(inLongRun({ day: "Mo", start: 9, end: 11, courseCode: "PSY 203" }, [run])).toBe(false)
})

test("aynı ders her pakette aynı renk", () => {
    const colors = courseColors([{ sections: [{ courseCode: "A" }, { courseCode: "B" }] },
        { sections: [{ courseCode: "B" }, { courseCode: "A" }] }])
    expect(Object.keys(colors)).toEqual(["A", "B"])
    expect(colors.A).not.toBe(colors.B)
})

test("istek ve değişiklik özeti", () => {
    const input = {
        semesterKey: "2026-001", limit: "3", groupSize: "25",
        rows: [{ key: "64-1", label: "L", students: "136", packageCount: "", codes: ["MATH 101"] }],
        caps: { "MATH 101": "26", "ENG 101": "10" },
    }
    const request = buildRequest(input)
    expect(request).toEqual({
        semester: "2026-001", maxConsecutiveHours: 3,
        groups: [{ key: "64-1", label: "L", studentCount: 136, packageCount: 6, courseCodes: ["MATH 101"] }],
        sectionCaps: { "MATH 101": 26 },
    })
    const changed = buildRequest({ ...input, limit: "4" })
    expect(inputSignature(request, "25")).not.toBe(inputSignature(changed, "25"))
    expect(inputSignature(request, "25")).toBe(inputSignature(buildRequest(input), "25"))
})

test("bozuk kayıt sayfayı bozmaz", () => {
    expect(parseStorage("{bozuk")).toBeNull()
    expect(parseStorage(null)).toBeNull()
    expect(parseStorage("[1]")).toBeNull()
    const saved = parseStorage(JSON.stringify({
        semesterKey: "x", limit: 5, rows: [null, { planId: 1, term: 9 }, { planId: 1, term: 1, added: [2, "A"] },
            { planId: 1, term: 1 }], caps: { A: "5", B: {} },
    }))
    expect(saved.semesterKey).toBeNull()
    const stored = parseStorage('{"semesterKey":"2026-001","caps":{"A":"0"}}')
    expect(stored.semesterKey).toBe("2026-001")
    expect(stored.caps).toEqual({})
    expect(saved.limit).toBe("3")
    expect(saved.rows).toHaveLength(1)
    expect(saved.rows[0].added).toEqual(["A"])
    expect(saved.caps).toEqual({ A: "5" })
})

test("hata yazıları", () => {
    expect(errorText(undefined)).toBe("Sunucuya ulaşılamadı.")
    expect(errorText(400, "Aktarılacak paket yok.")).toBe("Aktarılacak paket yok.")
    expect(errorText(500, "x")).toBe("Beklenmeyen hata (500).")
})

test("özet sayıları", () => {
    const result = {
        groups: [
            { status: "LIMIT_RAISED", unplacedPackages: 1, packages: [{ studentCount: 23 }, { studentCount: 22 }] },
            { status: "CONFLICT", unplacedPackages: 0, packages: [] },
        ],
    }
    expect(summaryCounts(result)).toEqual({ packages: 2, students: 45, limitRaised: 1, failed: 1, unplaced: 1 })
})

test("capsText", () => {
    expect(capsText({ "ENG 101": 30, "LIBE 110": 60 })).toBe("ENG 101 en çok 30, LIBE 110 en çok 60")
    expect(capsText({})).toBe("")
})

test("fairShare", () => {
    const sections = (...counts) => counts.map(packages => ({ packages }))
    expect(fairShare(sections(2, 1, 1, 2))).toBe(2)
    expect(fairShare(sections(1, 0, 0))).toBe(1)
    expect(fairShare([])).toBe(0)
})
