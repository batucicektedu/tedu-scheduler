import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Typography } from "@material-ui/core";
import { CoursePackageService, CoursePlanService, SectionCapacityService, SemesterService } from "../../service";
import PageNav from "../PageNav/PageNav";
import PackageSettings from "./PackageSettings";
import PackageGroups from "./PackageGroups";
import PackageResults from "./PackageResults";
import SavedPackages from "./SavedPackages";
import useSavedPackages from "./useSavedPackages";
import {
    applyScenario, buildRequest, capsText, DEFAULT_GROUP_SIZE, DEFAULT_LIMIT, DEFAULT_WINDOW, defaultTerm, errorText, groupLabel, inputSignature, inRange,
    isBadCap, isBadLimit, MAX_GAP, MAX_IDLE, newRow, offeredMap, parseStorage, realSemesters, rowCourses, rowKey, rowProblems, scrollToElement, semesterKey,
    STORAGE_KEY, termItems, windowProblem,
} from "./packagesUtils";
import "../StudentsPage/StudentsPage.scss";
import "./PackagesPage.scss";

const EMPTY = []

const readStorage = () => {
    try {
        return parseStorage(window.localStorage.getItem(STORAGE_KEY))
    } catch (e) {
        return null
    }
}

const writeStorage = (value) => {
    try {
        window.localStorage.setItem(STORAGE_KEY, JSON.stringify(value))
    } catch (e) {
        // Depolama kapalı ya da dolu: girdiler yalnız bu oturumda kalır.
    }
}

// Liste yükleme: durum, yeniden deneme ve geç gelen yanıtlara karşı sayaç. load null ise beklemede.
const useList = (load) => {
    const [state, setState] = useState({ status: "idle", data: EMPTY, load: null })
    const [attempt, setAttempt] = useState(0)
    // Nesnenin kendisi sabit; geç gelen yanıtlar sayaçla elenir.
    const [current] = useState(() => ({ value: 0 }))
    useEffect(() => {
        const mine = ++current.value
        if (!load) return
        setState({ status: "loading", data: EMPTY, load })
        load()
            .then(r => {
                if (mine === current.value) setState({ status: "ok", data: Array.isArray(r.data) ? r.data : EMPTY, load })
            })
            .catch(() => { if (mine === current.value) setState({ status: "error", data: EMPTY, load }) })
        return () => { current.value++ }
    }, [load, attempt, current])
    const retry = useCallback(() => setAttempt(a => a + 1), [])
    // Yükleyici değiştiği çizimde eski listeyi gösterme.
    const stale = state.load !== load
    return [stale ? (load ? "loading" : "idle") : state.status, stale ? EMPTY : state.data, retry]
}

const IDLE = { status: "idle", data: null }
const LOADING = { status: "loading", data: null }

// Dönemin kapasite durumu. Aynı dönem yeniden okunurken eski bilgi ekranda kalır.
const useCapacityStatus = (semester) => {
    const [state, setState] = useState({ semester: null, ...IDLE })
    const [attempt, setAttempt] = useState(0)
    useEffect(() => {
        if (semester === null) return
        let ignored = false
        const set = (status, data) => { if (!ignored) setState({ semester, status, data }) }
        setState(s => (s.semester === semester && s.status === "ok" ? s : { semester, ...LOADING }))
        SectionCapacityService.getSectionCapacities(semester)
            .then(r => (r.data && typeof r.data === "object" ? set("ok", r.data) : set("error", null)))
            .catch(() => set("error", null))
        return () => { ignored = true }
    }, [semester, attempt])
    const reload = useCallback(() => setAttempt(a => a + 1), [])
    // Başka döneme ait bilgi kullanılmaz.
    const current = state.semester === semester ? state : semester === null ? IDLE : LOADING
    return [current, reload]
}

const NO_RUN = {
    result: null, signature: "", semester: null, history: EMPTY, inputs: null, record: null, savedResult: null,
}

const readBlobText = (blob) => new Promise(resolve => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || ""))
    reader.onerror = () => resolve("")
    reader.readAsText(blob)
})

const downloadBlob = (blob, name) => {
    const url = window.URL.createObjectURL(blob)
    const a = document.createElement("a")
    a.href = url
    a.download = name
    document.body.appendChild(a)
    a.click()
    document.body.removeChild(a)
    setTimeout(() => window.URL.revokeObjectURL(url), 0)
}

const PackagesPage = () => {
    const [saved] = useState(readStorage)
    const [semesterStatus, allSemesters, retrySemesters] = useList(SemesterService.getAllSemesters)
    const [plansStatus, plans, retryPlans] = useList(CoursePlanService.getCoursePlans)
    const semesters = useMemo(() => realSemesters(allSemesters), [allSemesters])

    const [selectedKey, setSelectedKey] = useState(null)
    const [limit, setLimit] = useState(saved ? saved.limit : DEFAULT_LIMIT)
    const [groupSize, setGroupSize] = useState(saved ? saved.groupSize : DEFAULT_GROUP_SIZE)
    const [maxGap, setMaxGap] = useState(saved ? saved.maxGap : "")
    const [maxIdle, setMaxIdle] = useState(saved ? saved.maxIdle : "")
    const [rows, setRows] = useState([])
    const [rowsRestored, setRowsRestored] = useState(false)
    const [caps, setCaps] = useState(saved ? saved.caps : {})
    const [timeWindow, setTimeWindow] = useState(saved ? saved.timeWindow : DEFAULT_WINDOW)
    const [mergeSmall, setMergeSmall] = useState(saved ? saved.mergeSmall : false)
    const [useCapacities, setUseCapacities] = useState(saved ? saved.useCapacities : true)
    const [details, setDetails] = useState({})
    const requested = useRef(new Set())

    const loadCourses = useMemo(
        () => (selectedKey === null ? null : () => CoursePackageService.getPackageCourses(selectedKey)),
        [selectedKey])
    const [coursesStatus, courses, retryCourses] = useList(loadCourses)
    const offered = useMemo(() => (coursesStatus === "ok" ? offeredMap(courses) : null), [coursesStatus, courses])
    const [capacity, reloadCapacity] = useCapacityStatus(selectedKey)
    const capacitiesOn = useCapacities && !!capacity.data && capacity.data.count > 0
    const capacityStamp = capacitiesOn ? capacity.data.updatedAt : undefined

    // semester ve inputs: sonucun üretildiği dönem ve girdiler; history: uygulanan önerilerden önceki sonuçlar;
    // record: sonucun geldiği kayıt; savedResult: en son kaydedilen ya da açılan sonuç.
    const [run, setRun] = useState({ ...NO_RUN, id: 0 })
    const [generating, setGenerating] = useState(false)
    const [error, setError] = useState("")
    const [tried, setTried] = useState(false)
    const [exporting, setExporting] = useState(false)
    const [exportError, setExportError] = useState("")
    const generateReq = useRef(0)
    const busy = useRef(false)
    const alive = useRef(true)

    useEffect(() => {
        alive.current = true
        return () => { alive.current = false }
    }, [])

    // Saklanan dönem hâlâ varsa o, yoksa en yenisi.
    useEffect(() => {
        if (semesterStatus !== "ok") return
        const keys = semesters.map(semesterKey)
        const wanted = saved && keys.indexOf(saved.semesterKey) !== -1 ? saved.semesterKey : keys[0]
        setSelectedKey(wanted || null)
    }, [semesterStatus, semesters, saved])

    useEffect(() => {
        if (plansStatus !== "ok" || rowsRestored) return
        const known = new Set(plans.map(p => p.id))
        setRows(saved ? saved.rows.filter(r => known.has(r.planId)) : [])
        setRowsRestored(true)
    }, [plansStatus, plans, saved, rowsRestored])

    // Saklanan ve kayda yazılan girdiler.
    const inputs = useMemo(() => ({
        semesterKey: selectedKey, limit, groupSize, rows, caps, timeWindow, mergeSmall, useCapacities,
        maxGap, maxIdle,
    }), [selectedKey, limit, groupSize, rows, caps, timeWindow, mergeSmall, useCapacities, maxGap, maxIdle])
    useEffect(() => {
        if (selectedKey === null || !rowsRestored) return
        writeStorage(inputs)
    }, [inputs, selectedKey, rowsRestored])

    // Satırlardaki müfredatların ayrıntısı; her biri bir kez istenir.
    useEffect(() => {
        rows.forEach(({ planId }) => {
            if (requested.current.has(planId)) return
            requested.current.add(planId)
            setDetails(d => ({ ...d, [planId]: { status: "loading" } }))
            CoursePlanService.getCoursePlan(planId)
                .then(r => { if (alive.current) setDetails(d => ({ ...d, [planId]: { status: "ok", data: r.data } })) })
                .catch(() => { if (alive.current) setDetails(d => ({ ...d, [planId]: { status: "error" } })) })
        })
    }, [rows, details])

    const retryDetail = useCallback((planId) => {
        requested.current.delete(planId)
        setDetails(d => {
            const next = { ...d }
            delete next[planId]
            return next
        })
    }, [])

    const addRows = useCallback((planIds, term) => {
        setRows(current => {
            const keys = new Set(current.map(rowKey))
            const fresh = planIds.map(id => newRow(id, term)).filter(r => !keys.has(rowKey(r)))
            return fresh.length ? [...current, ...fresh] : current
        })
    }, [])
    const changeRow = useCallback((key, update) => {
        setRows(current => current.map(r => (rowKey(r) === key ? update(r) : r)))
    }, [])
    const removeRow = useCallback((key) => setRows(current => current.filter(r => rowKey(r) !== key)), [])
    const changeCap = useCallback((code, value) => setCaps(c => ({ ...c, [code]: value })), [])

    const clearCaps = useCallback(() => setCaps({}), [])

    const changeSemester = useCallback((key) => {
        generateReq.current++
        busy.current = false
        setGenerating(false)
        setSelectedKey(key)
        // Sonuç kalkınca hatalı sınır alanı da görünmez olur; düzeltilemeyen engel kalmasın.
        setCaps(current => {
            const next = {}
            Object.keys(current).forEach(code => { if (!isBadCap(current[code])) next[code] = current[code] })
            return next
        })
        setRun(r => ({ ...NO_RUN, id: r.id }))
        setError("")
        setExportError("")
    }, [])

    // İstek için satırlar; ayrıntısı ya da dersleri henüz gelmemiş satır varsa loading.
    const prepared = useMemo(() => {
        const byId = {}
        plans.forEach(p => { byId[p.id] = p })
        let loading = false
        let invalid = false
        let failed = false
        const list = rows.filter(r => byId[r.planId]).map(row => {
            const data = details[row.planId] && details[row.planId].data
            if (details[row.planId] && details[row.planId].status === "error") failed = true
            if (!data || !offered) loading = true
            const codes = data && offered
                ? rowCourses(termItems(data, row.term), offered, row).chosen.map(c => c.code) : EMPTY
            if (data && offered && Object.keys(rowProblems(row, codes, groupSize)).length) invalid = true
            return {
                key: rowKey(row), label: groupLabel(byId[row.planId], row.term),
                students: row.students, packageCount: row.packageCount, codes,
            }
        })
        return { list, loading, invalid, failed }
    }, [rows, plans, details, offered, groupSize])

    const request = useMemo(
        () => buildRequest({
            semesterKey: selectedKey, limit, groupSize, rows: prepared.list, caps, timeWindow, mergeSmall,
            useCapacities: capacitiesOn, maxGap, maxIdle,
        }),
        [selectedKey, limit, groupSize, prepared, caps, timeWindow, mergeSmall, capacitiesOn, maxGap, maxIdle])
    const signature = useMemo(
        () => inputSignature(request, groupSize, capacityStamp), [request, groupSize, capacityStamp])
    const invalid = prepared.invalid || !inRange(limit, 1, 12) || !inRange(groupSize, 1, 5000)
        || isBadLimit(maxGap, MAX_GAP) || isBadLimit(maxIdle, MAX_IDLE)

    const badCap = prepared.list.reduce((found, r) => found || r.codes.find(c => isBadCap(caps[c])), undefined)

    const badWindow = !!windowProblem(timeWindow)

    let reason = ""
    if (selectedKey === null) reason = "Önce dönem seçilmeli."
    else if (prepared.list.length === 0) reason = "Önce bir müfredat ekleyin."
    else if (prepared.failed) reason = "Bir müfredatın ayrıntısı alınamadı."
    else if (prepared.loading) reason = "Dersler henüz hazır değil."
    else if (badCap) reason = `Şube kullanımı sekmesinde ${badCap} için yazılan sayıyı düzeltin.`
    else if (badWindow) reason = "Derslerin konulabildiği saatleri düzeltin."
    else if (tried && invalid) reason = "Kırmızı işaretli alanları düzeltin."

    const generate = () => {
        if (busy.current) return
        setTried(true)
        if (invalid || badCap || badWindow || prepared.loading || selectedKey === null || prepared.list.length === 0) {
            // Nedeni düğmenin yanında yazıyor; "Yeniden üret" ile gelindiyse oraya götür.
            setError("")
            scrollToElement(document.querySelector(".packages-page .generate-bar"))
            return
        }
        busy.current = true
        const mine = ++generateReq.current
        const sentSignature = signature
        const sentSemester = request.semester
        const sentInputs = inputs
        setGenerating(true)
        setError("")
        CoursePackageService.generatePackages(request)
            .then(r => {
                if (!alive.current || mine !== generateReq.current) return
                busy.current = false
                setGenerating(false)
                if (!r.data || !Array.isArray(r.data.groups)) {
                    setError("Sunucudan anlaşılamayan bir yanıt geldi.")
                    return
                }
                setExportError("")
                setRun(prev => ({
                    ...NO_RUN, result: r.data, signature: sentSignature, id: prev.id + 1, semester: sentSemester,
                    inputs: sentInputs,
                }))
            })
            .catch(err => {
                if (!alive.current || mine !== generateReq.current) return
                busy.current = false
                setGenerating(false)
                const res = err && err.response
                setError(errorText(res && res.status, res && res.data))
            })
    }

    // Alt bileşenlere sabit işlev verilir; çağrıldığında güncel girdiler kullanılır.
    const generateRef = useRef(generate)
    generateRef.current = generate
    const handleGenerate = useCallback(() => generateRef.current(), [])

    const { result } = run
    // runId ve imza değişmez: kaydırma, süzgeçler ve açık bölümler olduğu gibi kalır.
    const applySuggestion = useCallback((scenario) => {
        setExportError("")
        setRun(r => ({ ...r, result: applyScenario(r.result, scenario), history: [...r.history, r.result] }))
    }, [])
    const undoSuggestion = useCallback(() => {
        setExportError("")
        setRun(r => (r.history.length
            ? { ...r, result: r.history[r.history.length - 1], history: r.history.slice(0, -1) } : r))
    }, [])
    const handleExport = useCallback(() => {
        setExporting(true)
        setExportError("")
        CoursePackageService.exportPackages(result)
            .then(r => { if (alive.current) downloadBlob(r.data, "ders-paketleri.xlsx") })
            .catch(async err => {
                const res = err && err.response
                const data = res && res.data instanceof Blob ? await readBlobText(res.data) : res && res.data
                if (alive.current) setExportError(errorText(res && res.status, data))
            })
            .finally(() => { if (alive.current) setExporting(false) })
    }, [result])

    const openRecord = (record) => {
        const { payload } = record
        const restored = parseStorage(JSON.stringify(payload.inputs))
        if (!restored) return
        const known = new Set(plans.map(p => p.id))
        generateReq.current++
        busy.current = false
        setGenerating(false)
        if (semesters.some(s => semesterKey(s) === restored.semesterKey)) setSelectedKey(restored.semesterKey)
        setLimit(restored.limit)
        setGroupSize(restored.groupSize)
        setRows(plansStatus === "ok" ? restored.rows.filter(r => known.has(r.planId)) : restored.rows)
        setCaps(restored.caps)
        setTimeWindow(restored.timeWindow)
        setMergeSmall(restored.mergeSmall)
        setUseCapacities(restored.useCapacities)
        setMaxGap(restored.maxGap)
        setMaxIdle(restored.maxIdle)
        setTried(false)
        setError("")
        setExportError("")
        setRun(prev => ({
            result: payload.result, signature: payload.signature, id: prev.id + 1, semester: restored.semesterKey,
            history: EMPTY, inputs: payload.inputs, record: { id: record.id, name: record.name },
            savedResult: payload.result,
        }))
    }
    const savedList = useSavedPackages({ unsaved: () => !!run.result && run.result !== run.savedResult, onOpen: openRecord })
    const reloadSaved = savedList.reload
    // Yalnız bir kısmı kaydedildiyse ekrandaki sonuç kaydedilmemiş sayılır.
    const handleSaved = useCallback((summary, { full }) => {
        reloadSaved()
        if (full) {
            setRun(r => ({ ...r, record: { id: summary.id, name: summary.name }, savedResult: r.result }))
        }
    }, [reloadSaved])
    const handleRenamed = (id, name) => setRun(r => (
        r.record && r.record.id === id ? { ...r, record: { id, name } } : r))
    const handleDeleted = (id) => setRun(r => (
        r.record && r.record.id === id ? { ...r, record: null, savedResult: null } : r))

    // Girdiler henüz yüklenirken "Ayarlar değişti" denmez.
    const settling = (prepared.loading && !prepared.failed) || capacity.status === "loading"

    const semester = semesters.find(s => semesterKey(s) === selectedKey)

    return (
        <div className="students-page packages-page">
            <div className="students-container">
                <div className="page-header">
                    <Typography variant="h4" component="h1">Ders Paketleri</Typography>
                    <PageNav/>
                </div>

                <SavedPackages saved={savedList} openDisabled={semesterStatus !== "ok" || !rowsRestored}
                               onRenamed={handleRenamed} onDeleted={handleDeleted}/>

                <PackageSettings status={semesterStatus} onRetry={retrySemesters} semesters={semesters}
                                 selectedKey={selectedKey} onSemester={changeSemester}
                                 limit={limit} onLimit={setLimit} groupSize={groupSize} onGroupSize={setGroupSize}
                                 timeWindow={timeWindow} onTimeWindow={setTimeWindow}
                                 mergeSmall={mergeSmall} onMergeSmall={setMergeSmall}
                                 capacity={capacity} onRetryCapacity={reloadCapacity}
                                 useCapacities={useCapacities} onUseCapacities={setUseCapacities}
                                 onCapacitySaved={reloadCapacity}
                                 maxGap={maxGap} onMaxGap={setMaxGap} maxIdle={maxIdle} onMaxIdle={setMaxIdle}/>

                <PackageGroups plansStatus={plansStatus} onRetryPlans={retryPlans} plans={plans}
                               coursesStatus={coursesStatus} onRetryCourses={retryCourses}
                               courses={courses} offered={offered} defaultTermValue={defaultTerm(semester)}
                               rows={rows} details={details} groupSize={groupSize} mergeSmall={mergeSmall} tried={tried}
                               onAdd={addRows} onChange={changeRow} onRemove={removeRow} onRetryDetail={retryDetail}
                               onGenerate={handleGenerate} generating={generating} reason={reason}
                               disabled={selectedKey === null || prepared.list.length === 0 || prepared.loading
                                   || !!badCap || badWindow || (tried && invalid)}
                               capsNote={capsText(request.sectionCaps)} onClearCaps={clearCaps} error={error}
                               capacities={capacitiesOn}/>

                {result && (
                    <PackageResults result={result} runId={run.id} stale={!settling && signature !== run.signature}
                                    generating={generating} onRegenerate={handleGenerate}
                                    onExport={handleExport} exporting={exporting} exportError={exportError}
                                    caps={caps} onCapChange={changeCap}
                                    semester={run.semester} appliedCount={run.history.length}
                                    onApply={applySuggestion} onUndo={undoSuggestion}
                                    inputs={run.inputs} signature={run.signature} record={run.record}
                                    onSaved={handleSaved}/>
                )}
            </div>
        </div>
    )
}

export default PackagesPage
