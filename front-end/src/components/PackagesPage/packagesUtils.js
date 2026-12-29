// Ders Paketleri sayfasının saf yardımcı işlevleri. API'de saat bitişi (end) hariçtir: 9–11 = iki saat.
import { kindLabel, normalizeSearch } from "../CurriculaPage/curriculaUtils";

export const STORAGE_KEY = "tedu.dersPaketleri.v1"
export const DEFAULT_LIMIT = "3"
export const DEFAULT_GROUP_SIZE = "25"

export const DAY_ORDER = ["Mo", "Tu", "We", "Th", "Fr", "Sat", "Sun"]
export const DAY_LABELS = { Mo: "Pzt", Tu: "Sal", We: "Çar", Th: "Per", Fr: "Cum", Sat: "Cmt", Sun: "Paz" }

export const DAY_NAMES = {
    Mo: "Pazartesi", Tu: "Salı", We: "Çarşamba", Th: "Perşembe", Fr: "Cuma", Sat: "Cumartesi", Sun: "Pazar",
}

// Seçim kutularının sınırı: başlangıç 7..22, bitiş 8..23.
export const MIN_HOUR = 7
export const MAX_HOUR = 23

// Üniversitenin kuralı: hafta içi 09–18, Cuma 12–14 boş. Bitiş hariç.
export const DEFAULT_WINDOW = {
    days: ["Mo", "Tu", "We", "Th", "Fr"], start: 9, end: 18, blocked: [{ day: "Fr", start: 12, end: 14 }],
}

// Koyu (#1a1a1a) yazıyla okunaklı 12 açık zemin.
export const PALETTE = [
    "#cfe3fa", "#fde2b8", "#d3efd0", "#f8d0dc", "#e2d6f5", "#fdf3b0",
    "#c6ecea", "#f6d5c3", "#dfe8b8", "#d9dff0", "#efd3ee", "#e4ded5",
]

// Boş ya da tam sayı olmayan yazı -> null.
export const toInt = (value) => {
    const text = String(value === null || value === undefined ? "" : value).trim()
    return /^\d+$/.test(text) ? Number(text) : null
}

export const inRange = (value, min, max) => {
    const n = toInt(value)
    return n !== null && n >= min && n <= max
}

// Boşluk sınırları (saat): boş = sınır yok.
export const MAX_GAP = 12
export const MAX_IDLE = 60
export const isBadLimit = (value, max) => value !== "" && !inRange(value, 0, max)

export const semesterKey = (semester) => `${semester.year}-${semester.code}`

// Boş = sınırsız; onun dışında 1 ya da daha büyük tam sayı olmalı.
export const isBadCap = (value) => value !== undefined && value !== "" && !(toInt(value) >= 1)

export const autoPackageCount = (students, groupSize) => {
    const s = toInt(students)
    const x = toInt(groupSize)
    return s && x ? Math.ceil(s / x) : null
}

export const effectivePackageCount = (row, groupSize) =>
    row.packageCount === "" ? autoPackageCount(row.students, groupSize) : toInt(row.packageCount)

export const perPackage = (students, packageCount) => {
    const s = toInt(students)
    return s && packageCount ? Math.ceil(s / packageCount) : null
}

export const planText = (plan) => {
    if (!plan) return ""
    const name = plan.programName || plan.programCode || ""
    const head = plan.programCode && plan.programCode !== name ? `${name} (${plan.programCode})` : name
    const kind = plan.kind && plan.kind !== "UNDERGRADUATE" ? kindLabel(plan.kind) : ""
    return [head, plan.label, kind].filter(Boolean).join(" · ")
}

export const groupLabel = (plan, term) => `${planText(plan)} · ${term}. yarıyıl`

export const rowKey = (row) => `${row.planId}-${row.term}`

export const newRow = (planId, term) =>
    ({ planId, term, students: "", packageCount: "", added: [], removed: [], swapped: [] })

export const offeredMap = (courses) => {
    const map = {}
    ;(courses || []).forEach(c => { map[c.code] = c })
    return map
}

export const termItems = (detail, term) => {
    const sem = ((detail && detail.semesters) || []).find(s => s.semester === term)
    return (sem && sem.items) || []
}

// Satırın dersleri: plan kalemleri + açılan dersler + kullanıcının ekleyip çıkardıkları.
export const rowCourses = (items, offered, row) => {
    const chosen = []
    const notOffered = []
    const electives = []
    const seen = new Set()
    const push = (code, itemCode, swapTo) => {
        if (seen.has(code)) return
        seen.add(code)
        const c = offered[code]
        chosen.push({ code, name: c.name, sectionCount: c.sectionCount, itemCode, swapTo })
    }
    const missing = []
    ;(items || []).forEach(item => {
        if (item.itemType === "ELECTIVE") {
            electives.push(item.name || item.code)
            return
        }
        const code = item.code || item.alternativeCode
        if (!code || row.removed.indexOf(code) !== -1) return
        const alt = item.alternativeCode && item.alternativeCode !== code ? item.alternativeCode : null
        const hasCode = !!offered[code]
        const hasAlt = !!(alt && offered[alt])
        if (hasCode && hasAlt) {
            const swapped = row.swapped.indexOf(code) !== -1
            push(swapped ? alt : code, code, swapped ? code : alt)
        } else if (hasCode || hasAlt) {
            push(hasCode ? code : alt, code, null)
        } else {
            missing.push(alt ? [code, alt] : [code])
        }
    })
    row.added.forEach(code => {
        if (offered[code]) push(code, null, null)
        else missing.push([code])
    })
    missing.forEach(codes => {
        const online = codes.map(c => `${c}-O`).find(c => offered[c])
        if (online && seen.has(online)) return
        notOffered.push(online ? `${codes[0]} (${online} açık, gerekirse ekleyin)` : codes[0])
    })
    return { chosen, notOffered: Array.from(new Set(notOffered)), electives }
}

const without = (list, value) => list.filter(v => v !== value)

export const removeCourse = (row, course) => {
    const added = without(row.added, course.code)
    if (!course.itemCode) return { ...row, added }
    return { ...row, added, removed: [...without(row.removed, course.itemCode), course.itemCode] }
}

// Çıkarılmış bir plan dersi geri ekleniyorsa yerine döner, yoksa ek ders olur.
export const addCourse = (row, items, code) => {
    const item = (items || []).find(i => i.itemType !== "ELECTIVE"
        && (i.code === code || i.alternativeCode === code)
        && row.removed.indexOf(i.code || i.alternativeCode) !== -1)
    if (!item) return { ...row, added: [...without(row.added, code), code] }
    const itemCode = item.code || item.alternativeCode
    const swapped = without(row.swapped, itemCode)
    if (code !== itemCode) swapped.push(itemCode)
    return { ...row, removed: without(row.removed, itemCode), swapped }
}

export const swapCourse = (row, itemCode) => ({
    ...row,
    swapped: row.swapped.indexOf(itemCode) !== -1 ? without(row.swapped, itemCode) : [...row.swapped, itemCode],
})

export const courseMatches = (course, query) => {
    const needle = normalizeSearch(query)
    if (!needle) return true
    return normalizeSearch(`${course.code || course.courseCode} ${course.name || course.courseName || ""}`)
        .indexOf(needle) !== -1
}

// rows: [{key, label, students, packageCount (yazılan, "" = otomatik), codes}]
export const buildRequest = ({
    semesterKey: semester, limit, groupSize, rows, caps, timeWindow, mergeSmall, useCapacities, maxGap, maxIdle,
}) => {
    const used = new Set()
    const groups = rows.map(r => {
        r.codes.forEach(c => used.add(c))
        return {
            key: r.key,
            label: r.label,
            studentCount: toInt(r.students),
            // Birleştirme açıkken boş paket sayısını sunucu hesaplar.
            packageCount: mergeSmall && r.packageCount === "" ? null : effectivePackageCount(r, groupSize),
            courseCodes: r.codes,
        }
    })
    const sectionCaps = {}
    Object.keys(caps || {}).sort().forEach(code => {
        const n = toInt(caps[code])
        if (n && used.has(code)) sectionCaps[code] = n
    })
    const merge = mergeSmall ? { mergeSmall: true, packageSize: toInt(groupSize) } : {}
    const stored = useCapacities ? { useCapacities: true } : {}
    const gaps = {}
    if (inRange(maxGap, 0, MAX_GAP)) gaps.maxGapHours = toInt(maxGap)
    if (inRange(maxIdle, 0, MAX_IDLE)) gaps.maxIdleHours = toInt(maxIdle)
    return { semester, maxConsecutiveHours: toInt(limit), groups, sectionCaps, timeWindow, ...merge, ...stored, ...gaps }
}

// "ENG 101 en çok 30, LIBE 110 en çok 60" ya da boş.
export const capsText = (sectionCaps) =>
    Object.keys(sectionCaps || {}).map(code => `${code} en çok ${sectionCaps[code]}`).join(", ")

// "Ayarlar değişti" uyarısı için girdilerin özeti.
// Kapasite kullanılıyorsa yeni yükleme (updatedAt) de sonucu eskitir.
export const inputSignature = (request, groupSize, capacityStamp) => JSON.stringify(
    request.useCapacities ? [request, toInt(groupSize), capacityStamp] : [request, toInt(groupSize)])

export const rowProblems = (row, codes, groupSize) => {
    const problems = {}
    if (!inRange(row.students, 1, 5000)) problems.students = "1–5000 arası öğrenci sayısı yazın"
    if (row.packageCount !== "" && !inRange(row.packageCount, 1, 100)) {
        problems.packageCount = "1–100 arası yazın"
    } else if (effectivePackageCount(row, groupSize) > toInt(row.students) && inRange(row.students, 1, 5000)) {
        problems.packageCount = "Öğrenci sayısından fazla olamaz"
    } else if (row.packageCount === "" && autoPackageCount(row.students, groupSize) > 100) {
        problems.packageCount = "100'den çok paket çıkıyor"
    }
    if (codes.length === 0) problems.courses = "En az bir ders ekleyin"
    return problems
}

const two = (n) => (n < 10 ? "0" + n : String(n))

export const clockText = (hour) => `${two(hour)}:00`

export const blockText = (b) => `${DAY_NAMES[b.day] || b.day} ${clockText(b.start)}–${clockText(b.end)}`

export const toggleDay = (window, day) => {
    const on = window.days.indexOf(day) === -1
    return { ...window, days: DAY_ORDER.filter(d => (d === day ? on : window.days.indexOf(d) !== -1)) }
}

// Aynı gündeki çakışan ya da uç uca değen aralıklar tek aralık olur.
export const addBlocked = (window, { day, start, end }) => {
    if (end <= start) return window
    const merged = { day, start, end }
    const rest = []
    ;(window.blocked || []).forEach(b => {
        if (b.day === day && b.start <= end && b.end >= start) {
            merged.start = Math.min(merged.start, b.start)
            merged.end = Math.max(merged.end, b.end)
        } else {
            rest.push(b)
        }
    })
    const blocked = [...rest, merged].sort((a, b) =>
        DAY_ORDER.indexOf(a.day) - DAY_ORDER.indexOf(b.day) || a.start - b.start)
    return { ...window, blocked }
}

export const removeBlocked = (window, index) =>
    ({ ...window, blocked: window.blocked.filter((b, i) => i !== index) })

export const windowProblem = (window) => {
    if (window.days.length === 0) return "En az bir gün seçin."
    if (window.end <= window.start) return "Bitiş başlangıçtan sonra olmalı."
    return ""
}

export const isAllowed = (window, day, hour) => {
    if (!window) return true
    return window.days.indexOf(day) !== -1 && hour >= window.start && hour < window.end
        && !(window.blocked || []).some(b => b.day === day && hour >= b.start && hour < b.end)
}

// Saklanan değer bozuk ya da yoksa varsayılan kural döner.
export const normalizeWindow = (raw) => {
    const hour = (v, min, max) => Number.isInteger(v) && v >= min && v <= max
    const known = (day) => DAY_ORDER.indexOf(day) !== -1
    const blocked = raw && (raw.blocked || [])
    const valid = !!raw && Array.isArray(raw.days) && raw.days.length > 0 && raw.days.every(known)
        && hour(raw.start, MIN_HOUR, MAX_HOUR - 1) && hour(raw.end, MIN_HOUR + 1, MAX_HOUR) && raw.end > raw.start
        && Array.isArray(blocked)
        && blocked.every(b => !!b && known(b.day) && hour(b.start, 0, 23) && hour(b.end, 1, 24) && b.end > b.start)
    if (!valid) return DEFAULT_WINDOW
    const days = DAY_ORDER.filter(d => raw.days.indexOf(d) !== -1)
    return blocked.reduce(addBlocked, { days, start: raw.start, end: raw.end, blocked: [] })
}

export const rangeText = (h) => `${DAY_LABELS[h.day] || h.day} ${two(h.start)}–${two(h.end)}`

export const hoursText = (hours) =>
    hours && hours.length ? hours.map(rangeText).join(", ") : "Saati belli değil"

export const sectionNumber = (sectionCode) => {
    const text = String(sectionCode || "")
    return text.slice(text.lastIndexOf("_") + 1)
}

// Bir grubun bütün kartlarında aynı gün ve saat aralığı kullanılır.
export const gridRange = (packages) => {
    let start = null, end = null
    const used = new Set()
    ;(packages || []).forEach(p => p.sections.forEach(s => (s.hours || []).forEach(h => {
        used.add(h.day)
        if (start === null || h.start < start) start = h.start
        if (end === null || h.end > end) end = h.end
    })))
    if (start === null) return null
    const days = DAY_ORDER.filter((d, i) => i < 5 || used.has(d))
    return { days, start, end }
}

// Aynı şubenin aynı gündeki art arda saatleri tek blok olur.
export const mergedBlocks = (sections) => {
    const blocks = []
    ;(sections || []).forEach(s => {
        const hours = [...(s.hours || [])].sort((a, b) =>
            DAY_ORDER.indexOf(a.day) - DAY_ORDER.indexOf(b.day) || a.start - b.start)
        let last = null
        hours.forEach(h => {
            if (last && last.day === h.day && h.start <= last.end) {
                last.end = Math.max(last.end, h.end)
                return
            }
            last = {
                day: h.day, start: h.start, end: h.end, courseCode: s.courseCode,
                courseName: s.courseName, sectionCode: s.sectionCode, rooms: s.rooms || [],
            }
            blocks.push(last)
        })
    })
    return blocks
}

export const inLongRun = (block, longRuns) =>
    (longRuns || []).some(r => !r.singleBlock && r.day === block.day && block.start >= r.start
        && block.end <= r.end && r.courseCodes.indexOf(block.courseCode) !== -1)

export const longRunText = (run) => {
    const length = run.end - run.start
    return run.singleBlock
        ? `${rangeText(run)}: ${run.courseCodes.join(" + ")} tek başına ${length} saat, bölünemez`
        : `${rangeText(run)}: ${run.courseCodes.join(" + ")}, ${length} saat üst üste; sınırı aşıyor`
}

// Ders -> renk sırası; grubun her kartında aynı ders aynı renktedir.
export const courseColors = (packages) => {
    const map = {}
    let next = 0
    ;(packages || []).forEach(p => p.sections.forEach(s => {
        if (map[s.courseCode] === undefined) map[s.courseCode] = PALETTE[next++ % PALETTE.length]
    }))
    return map
}

// Paketler şubelere eşit dağılsa bir şubeye düşecek en çok paket.
export const fairShare = (sections) =>
    Math.ceil(sections.reduce((sum, s) => sum + s.packages, 0) / (sections.length || 1))

// Geniş ekranda yan yana en çok kaç kart: satırlar olabildiğince dolu kalsın (6 kart 4+2 değil 3+3).
export const cardColumns = (count) => {
    if (count <= 4) return Math.max(count, 1)
    if (count % 4 === 0 || count % 4 === 3) return 4
    return count % 3 === 1 ? 4 : 3
}

// Kart en az 340 px; sütun sayısı cardColumns'u geçmez (aralar 16 px).
export const cardMinWidth = (count) => {
    const columns = cardColumns(count)
    return `max(340px, calc((100% - ${(columns - 1) * 16 + 1}px) / ${columns}))`
}

export const isFailed = (group) => group.status === "CONFLICT" || group.status === "GAVE_UP"

// Ortak paketler, üyelerin her birinde aynı içerikle gelir; numarasına göre bir kez alınır.
export const sharedPackages = (result) => {
    const byNo = new Map()
    ;((result && result.groups) || []).forEach(g => g.packages.forEach(p => {
        if (p.shared && !byNo.has(p.shared.no)) byNo.set(p.shared.no, p.shared)
    }))
    return Array.from(byNo.values()).sort((a, b) => a.no - b.no)
}

// "Bilgisayar Mühendisliği (CMPE) · 2025 · 1. yarıyıl (14), …"
export const membersText = (members) => members.map(m => `${m.label} (${m.studentCount})`).join(", ")

export const summaryCounts = (result) => {
    const shared = sharedPackages(result).length
    const sum = { packages: shared, students: 0, limitRaised: 0, failed: 0, unplaced: 0, shared }
    ;((result && result.groups) || []).forEach(g => {
        g.packages.forEach(p => {
            if (!p.shared) sum.packages++
            sum.students += p.studentCount
        })
        if (g.status === "LIMIT_RAISED") sum.limitRaised++
        if (isFailed(g)) sum.failed++
        sum.unplaced += g.unplacedPackages || 0
    })
    return sum
}

export const errorText = (status, data) => {
    if (!status) return "Sunucuya ulaşılamadı."
    if ((status === 400 || status === 404) && typeof data === "string" && data.trim()) return data
    return `Beklenmeyen hata (${status}).`
}

// Saklanan girdiler; bozuk değer -> null, bozuk parçalar atılır.
export const parseStorage = (raw) => {
    let data
    try {
        data = JSON.parse(raw)
    } catch (e) {
        return null
    }
    if (!data || typeof data !== "object" || Array.isArray(data)) return null
    const text = (v, fallback) => (typeof v === "string" && /^\d{0,6}$/.test(v) ? v : fallback)
    const strings = (v) => (Array.isArray(v) ? v.filter(x => typeof x === "string") : [])
    const seen = new Set()
    const rows = []
    ;(Array.isArray(data.rows) ? data.rows : []).forEach(r => {
        if (!r || typeof r.planId !== "number" || !(Number.isInteger(r.term) && r.term >= 1 && r.term <= 8)) return
        const key = rowKey(r)
        if (seen.has(key)) return
        seen.add(key)
        rows.push({
            planId: r.planId, term: r.term,
            students: text(r.students, ""), packageCount: text(r.packageCount, ""),
            added: strings(r.added), removed: strings(r.removed), swapped: strings(r.swapped),
        })
    })
    const caps = {}
    if (data.caps && typeof data.caps === "object") {
        Object.keys(data.caps).forEach(code => {
            const cap = text(data.caps[code], "")
            if (cap && !isBadCap(cap)) caps[code] = cap
        })
    }
    return {
        semesterKey: typeof data.semesterKey === "string" && /^\d{4}-\d{3}$/.test(data.semesterKey)
            ? data.semesterKey : null,
        limit: text(data.limit, DEFAULT_LIMIT),
        groupSize: text(data.groupSize, DEFAULT_GROUP_SIZE),
        rows,
        caps,
        timeWindow: normalizeWindow(data.timeWindow),
        mergeSmall: data.mergeSmall === true,
        useCapacities: data.useCapacities !== false,
        maxGap: inRange(data.maxGap, 0, MAX_GAP) ? String(data.maxGap) : "",
        maxIdle: inRange(data.maxIdle, 0, MAX_IDLE) ? String(data.maxIdle) : "",
    }
}

// "0000" yılı deneme (tutorial) dönemidir; en yeni dönem başta.
export const realSemesters = (semesters) =>
    (semesters || []).filter(s => s.year !== "0000")
        .sort((a, b) => `${b.year}${b.code}`.localeCompare(`${a.year}${a.code}`))

export const defaultTerm = (semester) => (semester && semester.code === "002" ? 2 : 1)

export const prefersReducedMotion = () =>
    typeof window !== "undefined" && !!window.matchMedia
    && window.matchMedia("(prefers-reduced-motion: reduce)").matches

export const scrollToElement = (el) => {
    if (el && el.scrollIntoView) {
        el.scrollIntoView({ behavior: prefersReducedMotion() ? "auto" : "smooth", block: "nearest" })
    }
}

// Sunucudaki kural: şube listesi aynı olan ilk paketin numarası; ilkinde null.
export const markSame = (packages) => {
    const first = new Map()
    return packages.map(p => {
        const key = p.sections.map(s => s.sectionCode).join("|")
        const same = first.has(key) ? first.get(key) : null
        if (same === null) first.set(key, p.no)
        return p.sameAs === same ? p : { ...p, sameAs: same }
    })
}

const hasNumber = (value) => typeof value === "number"

// Yeni kullanım satırında eksik kalan kapasiteler eski satırdan alınır.
const keepCapacities = (before, after) => {
    const known = new Map((before.sections || []).filter(s => hasNumber(s.capacity))
        .map(s => [s.sectionCode, s.capacity]))
    const lost = (s) => !hasNumber(s.capacity) && known.has(s.sectionCode)
    if (!(after.sections || []).some(lost)) return after
    return { ...after, sections: after.sections.map(s => (lost(s) ? { ...s, capacity: known.get(s.sectionCode) } : s)) }
}

// Kayıtlı kapasite; yazılan sınır (row.cap) varsa onun yerine geçer.
export const isOverCapacity = (row, section) =>
    !(row.cap > 0) && hasNumber(section.capacity) && section.students > section.capacity

// Grubun kullandığı, kapasitesi aşılan şubeler için uyarı; yoksa boş.
export const overCapacity = (result, group) => {
    const used = new Set()
    ;(group.packages || []).forEach(p => p.sections.forEach(s => used.add(s.sectionCode)))
    const over = []
    ;(result.sectionUsage || []).forEach(row => (row.sections || []).forEach(s => {
        if (used.has(s.sectionCode) && isOverCapacity(row, s)) {
            over.push(`${s.sectionCode} (${s.students} öğrenci, kapasite ${s.capacity})`)
        }
    }))
    if (!over.length) return ""
    const merged = result.mergeSmall ? " Bölüm bölünmesin diye paket sayısı artırılmadı." : ""
    return `Şube kapasitesi aşıldı: ${over.join(", ")}.${merged}`
}

// Paket sınırı aşıyor mu; sınır ya da değer yoksa hayır.
export const overLimit = (value, limit) => hasNumber(value) && hasNumber(limit) && value > limit

// Grubun boşluk sınırını tutturamayan paketleri için uyarı; yoksa boş.
export const overGaps = (result, group) => {
    const over = []
    ;(group.packages || []).forEach(p => {
        const reasons = []
        if (overLimit(p.longestGap, result.maxGapHours)) reasons.push(`en uzun ${p.longestGap} saat`)
        if (overLimit(p.idleHours, result.maxIdleHours)) reasons.push(`haftalık toplam ${p.idleHours} saat`)
        if (reasons.length) over.push(`Paket ${p.no} (${reasons.join(", ")})`)
    })
    if (!over.length) return ""
    // Şube sınırı varken uygun program olsa da şubesi dolu olabilir.
    const limited = result.useCapacities || (result.sectionUsage || []).some(u => hasNumber(u.cap))
    const reason = limited
        ? "Daha iyisi bulunamadı: ya dersler izin vermiyor ya da uygun şubeler dolu."
        : "Bu derslerle daha iyisi bulunamadı."
    return `Boşluk sınırı ${over.length} pakette tutturulamadı: ${over.join(", ")}. ${reason}`
}

export const capacityPlaceholder = (sections) => {
    const list = (sections || []).map(s => s.capacity).filter(hasNumber)
    if (!list.length) return "sınırsız"
    const low = Math.min(...list)
    const high = Math.max(...list)
    return low === high ? `kapasite ${low}` : `kapasite ${low}–${high}`
}

export const usageLabel = (s) => {
    const number = sectionNumber(s.sectionCode)
    if (!hasNumber(s.capacity)) {
        return `${number} · ${s.students > 0 ? `${s.students} öğrenci` : s.outsideWindow ? "saat dışı" : "boş"}`
    }
    if (s.students > 0) return `${number} · ${s.students}/${s.capacity} öğrenci`
    return `${number} · 0/${s.capacity}${s.outsideWindow ? " · saat dışı" : ""}`
}

// "761 şube · dosya.xlsx · 29.12.2026"; tarih, saat diliminden etkilenmesin diye yazıdan alınır.
export const capacityStatusText = (status) => {
    if (!status || !(status.count > 0)) return "Bu dönem için kapasite yüklenmedi."
    const date = /^(\d{4})-(\d{2})-(\d{2})/.exec(status.updatedAt || "")
    return [`${status.count} şube`, status.fileName, date && `${date[3]}.${date[2]}.${date[1]}`]
        .filter(Boolean).join(" · ")
}

export const isExcelName = (name) => /\.xlsx?$/i.test(name || "")

const SHOWN = 10

// İçe aktarma yanıtındaki listeler; boş olanlar atlanır, her biri ilk 10 satırla.
export const capacityLists = (data) => [
    ["Dönemde olmayan şubeler", data.unknown, code => code],
    ["Dosyada kapasitesi olmayan şubeler", data.missing, code => code],
    ["Atlanan satırlar", data.skipped,
        s => `${s.section}: ${[s.value, s.reason && `(${s.reason})`].filter(Boolean).join(" ")}`],
    ["Farklı kapasiteyle yinelenen şubeler", data.duplicates,
        d => `${d.section}: ${(d.values || []).join(", ")}; ${d.used} kullanıldı`],
].filter(([, list]) => list && list.length)
    .map(([title, list, text]) => ({
        title: `${title} (${list.length})`,
        lines: list.slice(0, SHOWN).map(text),
        more: Math.max(list.length - SHOWN, 0),
    }))

// Öneriyi sonuca işler; girdiyi değiştirmez, dokunulmayan gruplar aynı nesne kalır.
export const applyScenario = (result, scenario) => {
    const groups = result.groups.map(g => {
        const changes = scenario.changes.filter(c => c.groupKey === g.key)
        if (!changes.length) return g
        const packages = g.packages.map(p => {
            const change = changes.find(c => c.packageNo === p.no)
            return change ? change.after : p
        })
        return { ...g, packages: markSame(packages) }
    })
    const rows = new Map((scenario.sectionUsage || []).map(r => [r.courseCode, r]))
    const sectionUsage = (result.sectionUsage || []).map(r => {
        const next = rows.get(r.courseCode)
        return next ? keepCapacities(r, next) : r
    })
    return { ...result, groups, sectionUsage }
}

export const scenarioTitle = (scenario) => {
    const target = scenario.changes.find(c => c.target)
    const shared = target && target.before.shared
    const head = `Öneri ${scenario.no} · ${scenario.courseCodes.join(", ")}`
    if (scenario.type !== "SWAP") return `${head} · yalnız bu ${shared ? "ortak " : ""}paket değişir`
    // Hedef ortak paketse diğer üyeleri karşı taraf sayılmaz.
    const other = scenario.changes.find(c => !c.target
        && !(shared && c.before.shared && c.before.shared.no === shared.no))
    if (!other) return head
    const who = other.before.shared ? `Ortak paket ${other.before.shared.no}` : `${other.label} Paket ${other.packageNo}`
    const extra = (scenario.extraCourses || []).join(", ")
    const mover = scenario.extraIn === "OTHER" ? "karşı paketin" : "bu paketin"
    return `${head} · ${who} ile değişim${extra ? `; ${mover} ${extra} şubesi de değişir` : ""}`
}

// "ENG 101: 03 (Sal 09–11) → 14 (Sal 11–13)"
export const changeLines = (change) => {
    const side = (pack, code) => {
        const s = pack.sections.find(x => x.courseCode === code)
        if (!s) return "yok"
        const outside = s.outsideWindow ? "; ders saatleri dışında" : ""
        return `${sectionNumber(s.sectionCode)} (${hoursText(s.hours)}${outside})`
    }
    return change.changedCourses.map(code => `${code}: ${side(change.before, code)} → ${side(change.after, code)}`)
}

// Hepsinde küçük olan daha iyidir. En uzun boşluk yalnız yanıtta varsa gösterilir.
export const metricChanges = (before, after) =>
    [["Gün", "dayCount"], ["Boş saat", "idleHours"], ["En uzun üst üste", "longestRun"],
        ...(hasNumber(before.longestGap) && hasNumber(after.longestGap) ? [["En uzun boşluk", "longestGap"]] : []),
    ].map(([label, field]) => {
        const from = before[field]
        const to = after[field]
        return { label, from, to, trend: to < from ? "better" : to > from ? "worse" : "same" }
    })

// Bir önerinin bütün takvimleri (önce ve sonra); ortak aralık ve renk için.
export const scenarioPacks = (scenario) =>
    scenario.changes.reduce((list, c) => list.concat(c.before, c.after), [])
