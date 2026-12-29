import {
    capsText, cardColumns, cardMinWidth, fairShare,
    addCourse, autoPackageCount, buildRequest, courseColors, errorText, gridRange, hoursText, inLongRun,
    inputSignature, isBadCap, longRunText, mergedBlocks, newRow, offeredMap, parseStorage, removeCourse,
    rowCourses, rowProblems, summaryCounts, swapCourse,
    addBlocked, blockText, clockText, DEFAULT_WINDOW, isAllowed, normalizeWindow, removeBlocked, toggleDay,
    windowProblem, sharedPackages,
    capacityLists, capacityPlaceholder, capacityStatusText, isExcelName, overCapacity, usageLabel,
    isBadLimit, overGaps,
    applyScenario, changeLines, markSame, metricChanges, scenarioPacks, scenarioTitle,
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
    expect(summaryCounts(result)).toEqual({ packages: 2, students: 45, limitRaised: 1, failed: 1, unplaced: 1, shared: 0 })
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

test("cardColumns: satırlar olabildiğince dolu", () => {
    expect([0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11].map(cardColumns)).toEqual([1, 1, 2, 3, 4, 3, 3, 4, 4, 3, 4, 4])
    expect(cardMinWidth(6)).toBe("max(340px, calc((100% - 33px) / 3))")
})

test("saat ve aralık yazısı", () => {
    expect(clockText(9)).toBe("09:00")
    expect(clockText(18)).toBe("18:00")
    expect(blockText({ day: "Fr", start: 12, end: 14 })).toBe("Cuma 12:00–14:00")
})

test("gün açıp kapatma sırayı korur", () => {
    const off = toggleDay(DEFAULT_WINDOW, "Tu")
    expect(off.days).toEqual(["Mo", "We", "Th", "Fr"])
    expect(toggleDay(toggleDay(off, "Sat"), "Tu").days).toEqual(["Mo", "Tu", "We", "Th", "Fr", "Sat"])
    expect(DEFAULT_WINDOW.days).toEqual(["Mo", "Tu", "We", "Th", "Fr"])
})

test("aralık ekleme birleştirir ve sıralar; silme", () => {
    const blocked = (...list) => list.reduce((w, [day, start, end]) => addBlocked(w, { day, start, end }),
        { ...DEFAULT_WINDOW, blocked: [] }).blocked.map(b => [b.day, b.start, b.end])
    expect(blocked(["Fr", 12, 14], ["Fr", 12, 14])).toEqual([["Fr", 12, 14]])
    expect(blocked(["Fr", 12, 14], ["Fr", 14, 15])).toEqual([["Fr", 12, 15]])
    expect(blocked(["Fr", 9, 10], ["Fr", 12, 13], ["Fr", 10, 12])).toEqual([["Fr", 9, 13]])
    expect(blocked(["Fr", 15, 16], ["Mo", 12, 13], ["Fr", 9, 10])).toEqual([["Mo", 12, 13], ["Fr", 9, 10], ["Fr", 15, 16]])
    expect(blocked(["Fr", 14, 14])).toEqual([])
    expect(removeBlocked(DEFAULT_WINDOW, 0).blocked).toEqual([])
    expect(DEFAULT_WINDOW.blocked).toHaveLength(1)
})

test("saat penceresi denetimi ve izinli saatler", () => {
    expect(windowProblem(DEFAULT_WINDOW)).toBe("")
    expect(windowProblem({ ...DEFAULT_WINDOW, days: [] })).toBe("En az bir gün seçin.")
    expect(windowProblem({ ...DEFAULT_WINDOW, end: 9 })).toBe("Bitiş başlangıçtan sonra olmalı.")
    expect([11, 12, 13, 14].map(h => isAllowed(DEFAULT_WINDOW, "Fr", h))).toEqual([true, false, false, true])
    expect([8, 9, 17, 18].map(h => isAllowed(DEFAULT_WINDOW, "Mo", h))).toEqual([false, true, true, false])
    expect(isAllowed(DEFAULT_WINDOW, "Sat", 10)).toBe(false)
    expect(isAllowed(null, "Sun", 3)).toBe(true)
})

test("bozuk saat penceresi varsayılana döner", () => {
    const bad = [undefined, null, "x", {}, { ...DEFAULT_WINDOW, days: [] }, { ...DEFAULT_WINDOW, days: ["Xx"] },
        { ...DEFAULT_WINDOW, start: "9" }, { ...DEFAULT_WINDOW, end: 9 }, { ...DEFAULT_WINDOW, start: 3 },
        { ...DEFAULT_WINDOW, blocked: [null] }, { ...DEFAULT_WINDOW, blocked: "x" }]
    bad.forEach(raw => expect(normalizeWindow(raw)).toEqual(DEFAULT_WINDOW))
    expect(normalizeWindow({ days: ["Sat", "Mo"], start: 8, end: 20, blocked: null }))
        .toEqual({ days: ["Mo", "Sat"], start: 8, end: 20, blocked: [] })
})

test("saat penceresi olmayan eski kayıt öteki alanları korur", () => {
    const saved = parseStorage(JSON.stringify({
        semesterKey: "2026-001", limit: "4", rows: [{ planId: 1, term: 1, students: "40" }], caps: { A: "5" },
    }))
    expect(saved.timeWindow).toEqual(DEFAULT_WINDOW)
    expect(saved.limit).toBe("4")
    expect(saved.rows).toHaveLength(1)
    expect(saved.rows[0].students).toBe("40")
    expect(saved.caps).toEqual({ A: "5" })
})

test("istek saat penceresini taşır, değişince özet değişir", () => {
    const input = { semesterKey: "2026-001", limit: "3", groupSize: "25", rows: [], caps: {} }
    const request = buildRequest({ ...input, timeWindow: DEFAULT_WINDOW })
    expect(request.timeWindow).toEqual(DEFAULT_WINDOW)
    const changed = buildRequest({ ...input, timeWindow: toggleDay(DEFAULT_WINDOW, "Sat") })
    expect(inputSignature(request, "25")).not.toBe(inputSignature(changed, "25"))
})

test("küçükleri birleştirme: istek yalnız açıkken değişir", () => {
    const row = (key, students, packageCount) => ({ key, label: key, students, packageCount, codes: ["A 1"] })
    const input = {
        semesterKey: "2026-001", limit: "3", groupSize: "25", caps: {}, timeWindow: DEFAULT_WINDOW,
        rows: [row("a", "45", ""), row("b", "40", "4")],
    }
    const off = buildRequest(input)
    expect(Object.keys(buildRequest({ ...input, mergeSmall: false }))).toEqual(Object.keys(off))
    expect("mergeSmall" in off || "packageSize" in off).toBe(false)
    expect(off.groups.map(g => g.packageCount)).toEqual([2, 4])
    const on = buildRequest({ ...input, mergeSmall: true })
    expect(on.mergeSmall).toBe(true)
    expect(on.packageSize).toBe(25)
    expect(on.groups.map(g => g.packageCount)).toEqual([null, 4])
    expect(inputSignature(on, "25")).not.toBe(inputSignature(off, "25"))
})

test("birleştirme seçimi saklanır, bozuk değer kapalıdır", () => {
    expect(parseStorage('{"mergeSmall":true}').mergeSmall).toBe(true)
    expect(parseStorage('{"mergeSmall":"true"}').mergeSmall).toBe(false)
    expect(parseStorage("{}").mergeSmall).toBe(false)
})

test("ortak paket bir kez sayılır, numarasına göre sıralanır", () => {
    const first = { no: 1, totalStudents: 24, commonCourses: ["ENG 101"], members: [] }
    const second = { no: 2, totalStudents: 20, commonCourses: [], members: [] }
    const group = (...packages) => ({ status: "OK", packages })
    const result = {
        groups: [
            group({ studentCount: 25, shared: null }, { studentCount: 10, shared: second }),
            group({ studentCount: 14, shared: first }),
            group({ studentCount: 10, shared: { ...first } }, { studentCount: 10, shared: { ...second } }),
        ],
    }
    expect(sharedPackages(result).map(s => s.no)).toEqual([1, 2])
    expect(summaryCounts(result)).toMatchObject({ packages: 3, students: 69, shared: 2 })
    expect(sharedPackages({ groups: [group({ studentCount: 5 })] })).toEqual([])
    expect(sharedPackages(null)).toEqual([])
})

const section = (courseCode, no, start = 9, extra = {}) => ({
    courseCode, courseName: courseCode, sectionCode: `${courseCode}_${no}`,
    hours: [{ day: "Tu", start, end: start + 2 }], rooms: [], ...extra,
})
const pack = (no, sections, extra = {}) => ({
    no, studentCount: 10, dayCount: 3, idleHours: 4, longestRun: 2, sameAs: null, longRuns: [], shared: null,
    sections, ...extra,
})
const change = (groupKey, before, after, target = false) => ({
    groupKey, label: `Program ${groupKey}`, packageNo: before.no, target, changedCourses: ["ENG 101"], before, after,
})

test("aynı program ilk paketin numarasıyla işaretlenir", () => {
    const list = [
        pack(1, [section("ENG 101", "01")], { sameAs: 3 }),
        pack(3, [section("ENG 101", "02")]),
        pack(4, [section("ENG 101", "01")]),
    ]
    expect(markSame(list).map(p => p.sameAs)).toEqual([null, null, 1])
})

test("öneri uygulanır: gruplarda paketler ve kullanım satırları değişir, girdi aynı kalır", () => {
    const shared = { no: 1, totalStudents: 20, commonCourses: ["ENG 101"], members: [] }
    const a1 = pack(1, [section("ENG 101", "01")])
    const a2 = pack(2, [section("ENG 101", "02")])
    const b1 = pack(1, [section("ENG 101", "01")], { shared })
    const c1 = pack(1, [section("ENG 101", "01")], { shared })
    const result = {
        semesterName: "Güz",
        groups: [
            { key: "a", packages: [a1, a2] }, { key: "b", packages: [b1] }, { key: "c", packages: [c1] },
            { key: "d", packages: [pack(1, [section("ENG 101", "02")])] },
        ],
        sectionUsage: [{ courseCode: "ENG 101", totalStudents: 1 }, { courseCode: "MATH 101", totalStudents: 2 }],
    }
    const copy = JSON.parse(JSON.stringify(result))
    const moved = (p) => ({ ...p, sections: [section("ENG 101", "02")] })
    const next = applyScenario(result, {
        sectionUsage: [{ courseCode: "ENG 101", totalStudents: 9 }],
        changes: [change("a", a1, moved(a1), true), change("b", b1, moved(b1)), change("c", c1, moved(c1))],
    })
    expect(next.groups.map(g => g.packages[0].sections[0].sectionCode))
        .toEqual(["ENG 101_02", "ENG 101_02", "ENG 101_02", "ENG 101_02"])
    expect(next.groups[0].packages.map(p => p.sameAs)).toEqual([null, 1])
    expect(next.groups[1].packages[0].shared).toEqual(shared)
    expect(next.groups[3]).toBe(result.groups[3])
    expect(next.sectionUsage).toEqual([{ courseCode: "ENG 101", totalStudents: 9 }, result.sectionUsage[1]])
    expect(next.semesterName).toBe("Güz")
    expect(result).toEqual(copy)
})

test("öneri başlığı: değişim, ortak paketler ve yalnız bu paket", () => {
    const shared = (no) => ({ shared: { no } })
    const make = (type, ...changes) => ({ no: 1, type, courseCodes: ["ENG 101", "LIBE 110"], changes })
    const entry = (key, no, extra, target) => change(key, pack(no, [], extra), pack(no, [], extra), target)
    const head = "Öneri 1 · ENG 101, LIBE 110 · "
    expect(scenarioTitle(make("SWAP", entry("a", 2, {}, true), entry("b", 3, {}))))
        .toBe(`${head}Program b Paket 3 ile değişim`)
    expect(scenarioTitle(make("SWAP", entry("a", 2, shared(1), true), entry("c", 1, shared(1)), entry("b", 3, shared(4)))))
        .toBe(`${head}Ortak paket 4 ile değişim`)
    const swap = make("SWAP", entry("a", 2, {}, true), entry("b", 3, {}))
    expect(scenarioTitle({ ...swap, extraCourses: ["TUR 101"], extraIn: "OTHER" }))
        .toBe(`${head}Program b Paket 3 ile değişim; karşı paketin TUR 101 şubesi de değişir`)
    expect(scenarioTitle(make("SOLO", entry("a", 2, {}, true)))).toBe(`${head}yalnız bu paket değişir`)
    expect(scenarioTitle(make("SOLO", entry("a", 2, shared(1), true)))).toBe(`${head}yalnız bu ortak paket değişir`)
})

test("değişen ders satırı ve ölçüler", () => {
    const before = pack(1, [section("ENG 101", "03")])
    const after = pack(1, [section("ENG 101", "14", 11, { outsideWindow: true })], { dayCount: 2, idleHours: 6 })
    const entry = change("a", before, after, true)
    expect(changeLines(entry)).toEqual(["ENG 101: 03 (Sal 09–11) → 14 (Sal 11–13; ders saatleri dışında)"])
    expect(metricChanges(before, after).map(m => [m.from, m.to, m.trend]))
        .toEqual([[3, 2, "better"], [4, 6, "worse"], [2, 2, "same"]])
    expect(scenarioPacks({ changes: [entry] })).toEqual([before, after])
})

const usageRow = (cap, ...sections) => ({ courseCode: "ENG 101", courseName: "English", cap, sections })
const usage = (no, students, capacity, extra = {}) =>
    ({ sectionCode: `ENG 101_${no}`, students, packages: 1, capacity, ...extra })

test("kapasite: istek bayrağı ve özet yalnız kullanılırken değişir", () => {
    const input = { semesterKey: "2026-001", limit: "3", groupSize: "25", rows: [], caps: {} }
    const off = buildRequest(input)
    expect("useCapacities" in buildRequest({ ...input, useCapacities: false })).toBe(false)
    expect(inputSignature(off, "25", "2026-12-29T10:00:00")).toBe(JSON.stringify([off, 25]))
    const on = buildRequest({ ...input, useCapacities: true })
    expect(on.useCapacities).toBe(true)
    expect(inputSignature(on, "25", "2026-12-29T10:00:00"))
        .not.toBe(inputSignature(on, "25", "2026-12-29T11:00:00"))
})

test("kapasite seçimi kayıtta yoksa açıktır", () => {
    expect(parseStorage("{}").useCapacities).toBe(true)
    expect(parseStorage('{"useCapacities":false}').useCapacities).toBe(false)
})

test("kapasite yazıları", () => {
    expect(capacityPlaceholder([{ capacity: 26 }, {}, { capacity: 25 }])).toBe("kapasite 25–26")
    expect(capacityPlaceholder([{ capacity: 60 }, { capacity: 60 }])).toBe("kapasite 60")
    expect(capacityPlaceholder([{}])).toBe("sınırsız")
    expect(usageLabel(usage("03", 22, 25))).toBe("03 · 22/25 öğrenci")
    expect(usageLabel(usage("03", 0, 25))).toBe("03 · 0/25")
    expect(usageLabel(usage("03", 0, 25, { outsideWindow: true }))).toBe("03 · 0/25 · saat dışı")
    expect(usageLabel(usage("03", 0))).toBe("03 · boş")
    expect(capacityStatusText({ count: 761, fileName: "Açılan Dersler (2).xlsx", updatedAt: "2026-12-29T23:59:00" }))
        .toBe("761 şube · Açılan Dersler (2).xlsx · 29.12.2026")
    expect(capacityStatusText({ count: 0 })).toBe("Bu dönem için kapasite yüklenmedi.")
    expect(capacityStatusText({ count: 3 })).toBe("3 şube")
    expect(["a.xlsx", "a.XLS"].every(isExcelName)).toBe(true)
    expect(["a.csv", "xls", undefined].some(isExcelName)).toBe(false)
})

test("kapasite aşımı: yalnız grubun şubeleri, yazılan sınır yerine geçer", () => {
    const group = { key: "a", packages: [pack(1, [section("ENG 101", "03"), section("ENG 101", "04")])] }
    const rows = usageRow(undefined, usage("03", 31, 25), usage("04", 25, 25), usage("05", 40, 25))
    const result = { sectionUsage: [rows] }
    const text = "Şube kapasitesi aşıldı: ENG 101_03 (31 öğrenci, kapasite 25)."
    expect(overCapacity(result, group)).toBe(text)
    expect(overCapacity({ ...result, mergeSmall: true }, group))
        .toBe(`${text} Bölüm bölünmesin diye paket sayısı artırılmadı.`)
    expect(overCapacity({ sectionUsage: [{ ...rows, cap: 40 }] }, group)).toBe("")
    expect([0, null].map(cap => overCapacity({ sectionUsage: [{ ...rows, cap }] }, group))).toEqual([text, text])
    expect(overCapacity({ sectionUsage: [usageRow(undefined, usage("03", 31))] }, group)).toBe("")
    expect(overCapacity({}, group)).toBe("")
})

test("öneri uygulanınca kullanım satırındaki kapasiteler kalır", () => {
    const result = { groups: [], sectionUsage: [usageRow(undefined, usage("03", 31, 25))] }
    const next = applyScenario(result, { changes: [], sectionUsage: [usageRow(undefined, usage("03", 20))] })
    expect(next.sectionUsage[0].sections[0]).toMatchObject({ students: 20, capacity: 25 })
})

test("içe aktarma listeleri ilk 10 satırı gösterir", () => {
    const lists = capacityLists({
        unknown: Array.from({ length: 12 }, (v, i) => `A ${i}`), missing: [],
        skipped: [{ section: "B_01", value: "0", reason: "sıfır" }],
        duplicates: [{ section: "C_01", values: [20, 25], used: 20 }],
    })
    expect(lists.map(l => [l.title, l.lines.length, l.more])).toEqual([
        ["Dönemde olmayan şubeler (12)", 10, 2], ["Atlanan satırlar (1)", 1, 0],
        ["Farklı kapasiteyle yinelenen şubeler (1)", 1, 0],
    ])
    expect(lists[1].lines).toEqual(["B_01: 0 (sıfır)"])
    expect(lists[2].lines).toEqual(["C_01: 20, 25; 20 kullanıldı"])
    expect(capacityLists({})).toEqual([])
})

test("boşluk sınırları: boşken istek aynı, geçersiz değer gönderilmez, kayıttan okunur", () => {
    const input = { semesterKey: "2026-001", limit: "3", groupSize: "25", rows: [], caps: {} }
    expect(Object.keys(buildRequest({ ...input, maxGap: "", maxIdle: "" }))).toEqual(Object.keys(buildRequest(input)))
    expect(buildRequest({ ...input, maxGap: "0", maxIdle: "9" })).toMatchObject({ maxGapHours: 0, maxIdleHours: 9 })
    expect("maxGapHours" in buildRequest({ ...input, maxGap: "13" })).toBe(false)
    expect([isBadLimit("", 12), isBadLimit("12", 12), isBadLimit("13", 12), isBadLimit("-1", 12)])
        .toEqual([false, false, true, true])
    expect(parseStorage('{"maxGap":"2","maxIdle":"61"}')).toMatchObject({ maxGap: "2", maxIdle: "" })
    expect(parseStorage("{}")).toMatchObject({ maxGap: "", maxIdle: "" })
})

test("boşluk uyarısı ve ölçüsü", () => {
    const group = { packages: [
        { no: 1, longestGap: 4, idleHours: 4 }, { no: 2, longestGap: 2, idleHours: 6 },
        { no: 3, longestGap: 1, idleHours: 9 },
    ] }
    expect(overGaps({ maxGapHours: 2, maxIdleHours: 8 }, group)).toBe("Boşluk sınırı 2 pakette tutturulamadı: "
        + "Paket 1 (en uzun 4 saat), Paket 3 (haftalık toplam 9 saat). Bu derslerle daha iyisi bulunamadı.")
    expect(overGaps({}, group)).toBe("")
    const full = /ya dersler izin vermiyor ya da uygun şubeler dolu\.$/
    expect(overGaps({ maxGapHours: 2, useCapacities: true }, group)).toMatch(full)
    expect(overGaps({ maxGapHours: 2, sectionUsage: [{ cap: 20 }] }, group)).toMatch(full)
    expect(overGaps({ maxGapHours: 2, sectionUsage: [{ cap: null }] }, group)).not.toMatch(full)
    const after = pack(1, [], { longestGap: 2 })
    expect(metricChanges(pack(1, [], { longestGap: 3 }), after)[3])
        .toEqual({ label: "En uzun boşluk", from: 3, to: 2, trend: "better" })
})
