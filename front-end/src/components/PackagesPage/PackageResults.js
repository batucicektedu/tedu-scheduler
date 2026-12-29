import React, { memo, useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
    Accordion, AccordionDetails, AccordionSummary, Button, Chip, CircularProgress, FormControl,
    FormControlLabel, InputLabel, MenuItem, Paper, Select, Snackbar, Switch, Tab, Tabs, Typography,
} from "@material-ui/core";
import { Alert } from "@material-ui/lab";
import { ExpandMore, GetApp, Save } from "@material-ui/icons";
import { hueClass } from "../PageNav/pageColors";
import PackageCard from "./PackageCard";
import AlternativesDialog from "./AlternativesDialog";
import SaveDialog from "./SaveDialog";
import SectionUsageTable from "./SectionUsageTable";
import {
    cardMinWidth, courseColors, gridRange, isFailed, membersText, overCapacity, overGaps, prefersReducedMotion, sharedPackages,
    summaryCounts,
} from "./packagesUtils";

const GroupBody = ({ group, overflow, gaps, timeWindow, maxGap, maxIdle, onSuggest, suggestBlocked, onSave }) => {
    const range = useMemo(() => gridRange(group.packages), [group])
    const colors = useMemo(() => courseColors(group.packages), [group])
    const messages = [...(group.messages || []), overflow, gaps].filter(Boolean)
    return (
        <div className="group-body">
            {messages.length > 0 && (
                <Alert severity={isFailed(group) ? "error" : "warning"}>
                    {messages.map((m, i) => <div key={i}>{m}</div>)}
                </Alert>
            )}
            {group.notes && group.notes.length > 0 && (
                <Alert severity="info">
                    {group.notes.map((n, i) => <div key={i}>{n}</div>)}
                </Alert>
            )}
            <div className="package-grid" style={{ "--card-min": cardMinWidth(group.packages.length) }}>
                {group.packages.map(p => (
                    <PackageCard key={p.no} pkg={p} groupKey={group.key} programme={group.label} range={range}
                                 colors={colors} timeWindow={timeWindow} onSuggest={onSuggest}
                                 suggestBlocked={suggestBlocked} maxGap={maxGap} maxIdle={maxIdle}
                                 onSave={onSave}/>
                ))}
            </div>
        </div>
    )
}

const GroupAccordion = memo(({
    group, index, overflow, gaps, expanded, onToggle, timeWindow, maxGap, maxIdle, onSuggest, suggestBlocked, onSave,
}) => (
    <Accordion variant="outlined" className={`result-group ${hueClass(index)}`} expanded={expanded}
               TransitionProps={{ unmountOnExit: true }}
               onChange={(e, open) => onToggle(group.key, open)}>
        <AccordionSummary expandIcon={<ExpandMore/>}>
            <div className="group-head">
                <Typography component="h3" className="group-title">{group.label}</Typography>
                <Typography component="span" variant="body2" className="muted">
                    {`${group.studentCount} öğrenci · ${group.packages.length} paket`}
                </Typography>
                {group.status === "LIMIT_RAISED" && <Chip size="small" className="chip-warning" label="Sınır aşıldı"/>}
                {isFailed(group) && <Chip size="small" className="chip-error" label="Paket çıkmadı"/>}
                {group.unplacedPackages > 0 && <Chip size="small" className="chip-warning" label="Yerleşmeyen var"/>}
                {sharedPackages({ groups: [group] }).map(s => (
                    <Chip key={s.no} size="small" variant="outlined" label={`Ortak paket ${s.no}`}/>
                ))}
            </div>
        </AccordionSummary>
        <AccordionDetails>
            <GroupBody group={group} overflow={overflow} gaps={gaps} timeWindow={timeWindow} maxGap={maxGap}
                       maxIdle={maxIdle} onSuggest={onSuggest} suggestBlocked={suggestBlocked}
                       onSave={onSave}/>
        </AccordionDetails>
    </Accordion>
))

const SharedList = ({ list }) => (
    <div className="shared-block">
        <Typography variant="subtitle1" component="h3" className="shared-title">Ortak paketler</Typography>
        <div className="shared-grid">
            {list.map(s => (
                <Paper key={s.no} variant="outlined" className="shared-card">
                    <Typography variant="subtitle2" component="h4">
                        {`Ortak paket ${s.no} · ${s.totalStudents} öğrenci`}
                    </Typography>
                    <ul>
                        {(s.members || []).map(m => <li key={m.key}>{membersText([m])}</li>)}
                    </ul>
                    <Typography variant="body2" className="muted">
                        {`Ortak dersler: ${(s.commonCourses || []).join(", ")}`}
                    </Typography>
                </Paper>
            ))}
        </div>
    </div>
)

// runId her başarılı üretimde artar: başlığa kaydırılır ve süzgeçler sıfırlanır.
const PackageResults = ({
    result, runId, semester, stale, generating, onRegenerate, onExport, exporting, exportError, caps, onCapChange,
    appliedCount, onApply, onUndo, inputs, signature, record, savedNames, onSaved,
}) => {
    const [tab, setTab] = useState(0)
    const [filter, setFilter] = useState("all")
    const [onlyWarnings, setOnlyWarnings] = useState(false)
    const [open, setOpen] = useState({})
    const [suggestFor, setSuggestFor] = useState(null)
    const [saveFor, setSaveFor] = useState(null)     // { only } ; only: karttaki paketin anahtarı
    const [notice, setNotice] = useState("")
    const headingRef = useRef(null)

    useEffect(() => {
        setFilter("all")
        setOnlyWarnings(false)
        setOpen({})
        setSuggestFor(null)
        setSaveFor(null)
        setNotice("")
        const el = headingRef.current
        if (!el) return
        if (el.scrollIntoView) el.scrollIntoView({ behavior: prefersReducedMotion() ? "auto" : "smooth", block: "start" })
        el.focus({ preventScroll: true })
    }, [runId])

    const sum = useMemo(() => summaryCounts(result), [result])
    const shared = useMemo(() => sharedPackages(result), [result])
    // Kullanım satırlarından hesaplanır: öneri uygulanınca ya da geri alınınca güncel kalır.
    const overflows = useMemo(
        () => new Map(result.groups.map(g => [g.key, overCapacity(result, g)])), [result])
    const gapAlerts = useMemo(
        () => new Map(result.groups.map(g => [g.key, overGaps(result, g)])), [result])
    const hasMessages = (g) =>
        !!((g.messages && g.messages.length > 0) || overflows.get(g.key) || gapAlerts.get(g.key))
    const anyWarnings = result.groups.some(hasMessages)
    // Yeni sonuçta süzgeç sıfırlanmadan önceki çizimde eski anahtar kalabilir.
    const selected = result.groups.some(g => g.key === filter) ? filter : "all"
    const shown = result.groups.filter(g =>
        (selected === "all" || g.key === selected) && (!anyWarnings || !onlyWarnings || hasMessages(g)))

    const toggle = useCallback((key, value) => setOpen(o => ({ ...o, [key]: value })), [])
    const closeSuggest = useCallback(() => setSuggestFor(null), [])
    const apply = useCallback((scenario) => {
        setSuggestFor(null)
        onApply(scenario)
    }, [onApply])
    const saveCard = useCallback((only) => setSaveFor({ only }), [])
    const saved = (summary, info) => {
        setSaveFor(null)
        setNotice(`“${summary.name}” kaydedildi.`)
        onSaved(summary, info)
    }
    const undo = () => {
        // Son adım geri alınınca uyarı kalkar; odak kaybolmasın.
        if (appliedCount === 1 && headingRef.current) headingRef.current.focus({ preventScroll: true })
        onUndo()
    }
    const suggestBlocked = stale ? "Ayarlar değişti: önce paketleri yeniden üretin."
        : generating ? "Paketler üretiliyor." : ""

    return (
        <Paper className={`section-card ${hueClass(2)}`}>
            <Typography variant="h6" component="h2" tabIndex={-1} ref={headingRef} className="results-title">
                Paketler
            </Typography>
            <div className="summary-chips">
                {record && <Chip variant="outlined" className="record-chip" label={`Kayıttan: ${record.name}`}/>}
                <Chip label={`${sum.packages} paket`}/>
                <Chip label={`${sum.students} öğrenci`}/>
                {sum.shared > 0 && <Chip label={`${sum.shared} ortak paket`}/>}
                {sum.limitRaised > 0 && <Chip className="chip-warning" label={`${sum.limitRaised} programda sınır aşıldı`}/>}
                {sum.failed > 0 && <Chip className="chip-error" label={`${sum.failed} program için paket çıkmadı`}/>}
                {sum.unplaced > 0 && <Chip className="chip-warning" label={`${sum.unplaced} paket yerleşmedi`}/>}
            </div>
            {stale && (
                <Alert severity="info" className="result-alert"
                       action={<Button color="inherit" size="small" disabled={generating} onClick={onRegenerate}>
                           Yeniden üret
                       </Button>}>
                    Ayarlar değişti. Aşağıdaki paketler önceki ayarlara ait.
                </Alert>
            )}
            {appliedCount > 0 && (
                <Alert severity="info" className="result-alert"
                       action={<Button color="inherit" size="small" onClick={undo}>Geri al</Button>}>
                    {`${appliedCount} öneri uygulandı. Paketleri yeniden üretirseniz bu değişiklikler kaybolur.`}
                </Alert>
            )}
            <Button variant="outlined" color="primary" onClick={onExport} disabled={exporting || sum.packages === 0}
                    startIcon={exporting ? <CircularProgress size={16}/> : <GetApp/>}>
                Excel'e aktar
            </Button>
            <Button variant="outlined" color="primary" className="save-button" startIcon={<Save/>}
                    disabled={sum.packages === 0} onClick={() => setSaveFor({ only: null })}>
                Kaydet
            </Button>
            <Snackbar open={!!notice} autoHideDuration={6000}
                      onClose={(e, reason) => { if (reason !== "clickaway") setNotice("") }}>
                <Alert severity="success" role="status" onClose={() => setNotice("")} closeText="Kapat">
                    {notice}
                </Alert>
            </Snackbar>
            {exportError && <Alert severity="error" role="alert" className="result-alert">{exportError}</Alert>}

            <Tabs value={tab} onChange={(e, v) => setTab(v)} indicatorColor="primary" className="result-tabs">
                <Tab label="Paketler"/>
                <Tab label="Şube kullanımı"/>
            </Tabs>

            {tab === 0 && (
                <>
                    {shared.length > 0 && <SharedList list={shared}/>}
                    <div className="filters">
                        <FormControl variant="outlined" size="small" className="filter-select">
                            <InputLabel id="packages-filter-label">Program</InputLabel>
                            <Select labelId="packages-filter-label" label="Program" value={selected}
                                    onChange={e => setFilter(e.target.value)}>
                                <MenuItem value="all">Tümü</MenuItem>
                                {result.groups.map(g => <MenuItem key={g.key} value={g.key}>{g.label}</MenuItem>)}
                            </Select>
                        </FormControl>
                        {anyWarnings && (
                            <FormControlLabel label="Yalnız uyarısı olanlar"
                                              control={<Switch color="primary" checked={onlyWarnings}
                                                               onChange={e => setOnlyWarnings(e.target.checked)}/>}/>
                        )}
                    </div>
                    {shown.length === 0 && <Typography className="muted">Süzgece uyan program yok.</Typography>}
                    {shown.map((g, i) => (
                        <GroupAccordion key={g.key} group={g} index={result.groups.indexOf(g)} overflow={overflows.get(g.key)} gaps={gapAlerts.get(g.key)} onToggle={toggle}
                                        maxGap={result.maxGapHours} maxIdle={result.maxIdleHours} onSave={saveCard} timeWindow={result.timeWindow}
                                        onSuggest={setSuggestFor} suggestBlocked={suggestBlocked}
                                        expanded={open[g.key] !== undefined ? open[g.key] : shown.length <= 3 || i === 0}/>
                    ))}
                </>
            )}
            {tab === 1 && (
                <SectionUsageTable usage={result.sectionUsage || []} caps={caps} onCapChange={onCapChange}/>
            )}
            {suggestFor && (
                <AlternativesDialog target={suggestFor} semester={semester} result={result}
                                    onClose={closeSuggest} onApply={apply}/>
            )}
            {saveFor && (
                <SaveDialog result={result} inputs={inputs} signature={signature} record={record}
                            only={saveFor.only} names={savedNames} onClose={() => setSaveFor(null)} onSaved={saved}/>
            )}
        </Paper>
    )
}

export default memo(PackageResults)
