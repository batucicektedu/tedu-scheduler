// Kayıtlı paketlerin saf yardımcı işlevleri.
import { errorText, markSame, summaryCounts } from "./packagesUtils";

export const PAYLOAD_VERSION = 1

export const packageKey = (groupKey, packageNo) => `${groupKey}|${packageNo}`

// Anahtarı verilen paket; ortaksa aynı ortak paketin bütün üyeleri.
export const linkedKeys = (result, key) => {
    const all = []
    result.groups.forEach(g => g.packages.forEach(p => all.push({ key: packageKey(g.key, p.no), pkg: p })))
    const found = all.find(x => x.key === key)
    if (!found) return []
    const { shared } = found.pkg
    return shared ? all.filter(x => x.pkg.shared && x.pkg.shared.no === shared.no).map(x => x.key) : [key]
}

export const toggleSelection = (result, selected, key, on) => {
    const next = new Set(selected)
    linkedKeys(result, key).forEach(k => (on ? next.add(k) : next.delete(k)))
    return next
}

// Seçilen paketler sayılır; ortak paket bir kez.
export const selectedCount = (result, keys) => summaryCounts(pickPackages(result, keys)).packages

// Yalnız seçilen paketleri taşıyan sonuç; grup sayıları ve şube yükleri yeniden hesaplanır.
export const pickPackages = (result, keys) => {
    const wanted = new Set()
    keys.forEach(key => linkedKeys(result, key).forEach(k => wanted.add(k)))

    const load = new Map()        // şube -> { students, packs }
    const groups = []
    result.groups.forEach(g => {
        const packages = g.packages.filter(p => wanted.has(packageKey(g.key, p.no)))
        if (!packages.length) return
        packages.forEach(p => p.sections.forEach(s => {
            const entry = load.get(s.sectionCode) || { students: 0, packs: new Set() }
            entry.students += p.studentCount
            entry.packs.add(p.shared ? `ortak|${p.shared.no}` : packageKey(g.key, p.no))
            load.set(s.sectionCode, entry)
        }))
        groups.push({
            ...g, packages: markSame(packages), packageCount: packages.length,
            studentCount: packages.reduce((sum, p) => sum + p.studentCount, 0),
            messages: [], notes: [], unplacedPackages: 0,
        })
    })

    const sectionUsage = []
    ;(result.sectionUsage || []).forEach(row => {
        const list = row.sections || []
        if (!list.some(s => load.has(s.sectionCode))) return
        const sections = list.map(s => {
            const entry = load.get(s.sectionCode)
            return { ...s, students: entry ? entry.students : 0, packages: entry ? entry.packs.size : 0 }
        })
        sectionUsage.push({ ...row, sections, totalStudents: sections.reduce((sum, s) => sum + s.students, 0) })
    })
    return { ...result, groups, sectionUsage, partial: true }
}

const two = (n) => (n < 10 ? "0" + n : String(n))

// "CMPE 1. yarıyıl · 29.12.2026"; çok programda "CMPE, SENG +3 · 29.12.2026".
export const defaultName = (result, date) => {
    const codes = []
    const terms = new Set()
    result.groups.forEach(g => {
        const label = String(g.label || "")
        const head = label.split(" · ")[0]
        const match = /\(([^()]+)\)$/.exec(head)
        const code = match ? match[1] : head
        if (code && codes.indexOf(code) === -1) codes.push(code)
        const term = /· (\d+)\. yarıyıl$/.exec(label)
        terms.add(term ? term[1] : "")
    })
    let who = codes.slice(0, 2).join(", ")
    if (codes.length > 2) who += ` +${codes.length - 2}`
    const [term] = Array.from(terms)
    if (codes.length === 1 && terms.size === 1 && term) who += ` ${term}. yarıyıl`
    // Tek paket seçildiyse hangisi olduğu da yazılır.
    if (result.partial && result.groups.length === 1 && result.groups[0].packages.length === 1) {
        who += ` Paket ${result.groups[0].packages[0].no}`
    }
    const day = `${two(date.getDate())}.${two(date.getMonth() + 1)}.${date.getFullYear()}`
    // Sunucu en çok 120 karakter kabul eder.
    return [who.slice(0, 100), day].filter(Boolean).join(" · ")
}

const lower = (text) => text.toLocaleLowerCase("tr")

// Alınmış adın sonuna sıra ekler: "Ad", "Ad (2)", "Ad (3)".
export const freeName = (name, taken) => {
    const used = new Set((taken || []).map(lower))
    let free = name
    for (let n = 2; used.has(lower(free)); n++) free = `${name} (${n})`
    return free
}

export const buildPayload = (inputs, signature, result) =>
    ({ version: PAYLOAD_VERSION, inputs, signature, result })

// Açılamayan kayıt için neden; açılabiliyorsa boş.
export const payloadProblem = (payload) => {
    if (payload && payload.version !== PAYLOAD_VERSION) {
        return "Bu kayıt daha yeni bir sürümle yapılmış, açılamıyor."
    }
    const result = payload && payload.result
    const whole = result && Array.isArray(result.groups) && result.groups.every(g => g && Array.isArray(g.packages))
    return whole && payload.inputs ? "" : "Sunucudan anlaşılamayan bir yanıt geldi."
}

export const savedErrorText = (err) => {
    const res = err && err.response
    const status = res && res.status
    const data = res && res.data
    if ((status === 400 || status === 404 || status === 409) && typeof data === "string" && data.trim()) return data
    return errorText(status, data)
}

// "29.12.2026 14:05"; saat diliminden etkilenmesin diye yazıdan alınır.
export const changedText = (iso) => {
    const m = /^(\d{4})-(\d{2})-(\d{2})(?:T(\d{2}:\d{2}))?/.exec(iso || "")
    return m ? [`${m[3]}.${m[2]}.${m[1]}`, m[4]].filter(Boolean).join(" ") : ""
}

const TENS = ["", "u", "yi", "u", "ı", "yi", "ı", "i", "i", "ı"]
const ONES = ["", "i", "yi", "ü", "ü", "i", "yı", "yi", "i", "u"]

// Sayıya belirtme eki: 1'i, 2'yi, 3'ü, 10'u.
export const accusative = (n) => {
    const suffix = n % 10 ? ONES[n % 10] : n % 100 ? TENS[(n % 100) / 10] : "ü"
    return `${n}'${suffix}`
}

