import React, { memo, useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
    Accordion, AccordionDetails, AccordionSummary, Button, Chip, CircularProgress, FormControl,
    FormControlLabel, InputLabel, MenuItem, Paper, Select, Switch, Tab, Tabs, Typography,
} from "@material-ui/core";
import { Alert } from "@material-ui/lab";
import { ExpandMore, GetApp } from "@material-ui/icons";
import PackageCard from "./PackageCard";
import SectionUsageTable from "./SectionUsageTable";
import { courseColors, gridRange, isFailed, prefersReducedMotion, summaryCounts } from "./packagesUtils";

const GroupBody = ({ group }) => {
    const range = useMemo(() => gridRange(group.packages), [group])
    const colors = useMemo(() => courseColors(group.packages), [group])
    return (
        <div className="group-body">
            {group.messages && group.messages.length > 0 && (
                <Alert severity={isFailed(group) ? "error" : "warning"}>
                    {group.messages.map((m, i) => <div key={i}>{m}</div>)}
                </Alert>
            )}
            <div className="package-grid">
                {group.packages.map(p => <PackageCard key={p.no} pkg={p} range={range} colors={colors}/>)}
            </div>
        </div>
    )
}

const GroupAccordion = memo(({ group, expanded, onToggle }) => (
    <Accordion variant="outlined" expanded={expanded} TransitionProps={{ unmountOnExit: true }}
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
            </div>
        </AccordionSummary>
        <AccordionDetails>
            <GroupBody group={group}/>
        </AccordionDetails>
    </Accordion>
))

const hasMessages = (g) => !!(g.messages && g.messages.length > 0)

// runId her başarılı üretimde artar: başlığa kaydırılır ve süzgeçler sıfırlanır.
const PackageResults = ({
    result, runId, stale, generating, onRegenerate, onExport, exporting, exportError, caps, onCapChange,
}) => {
    const [tab, setTab] = useState(0)
    const [filter, setFilter] = useState("all")
    const [onlyWarnings, setOnlyWarnings] = useState(false)
    const [open, setOpen] = useState({})
    const headingRef = useRef(null)

    useEffect(() => {
        setFilter("all")
        setOnlyWarnings(false)
        setOpen({})
        const el = headingRef.current
        if (!el) return
        if (el.scrollIntoView) el.scrollIntoView({ behavior: prefersReducedMotion() ? "auto" : "smooth", block: "start" })
        el.focus({ preventScroll: true })
    }, [runId])

    const sum = useMemo(() => summaryCounts(result), [result])
    const anyWarnings = result.groups.some(hasMessages)
    // Yeni sonuçta süzgeç sıfırlanmadan önceki çizimde eski anahtar kalabilir.
    const selected = result.groups.some(g => g.key === filter) ? filter : "all"
    const shown = result.groups.filter(g =>
        (selected === "all" || g.key === selected) && (!anyWarnings || !onlyWarnings || hasMessages(g)))

    const toggle = useCallback((key, value) => setOpen(o => ({ ...o, [key]: value })), [])

    return (
        <Paper className="section-card">
            <Typography variant="h6" component="h2" tabIndex={-1} ref={headingRef} className="results-title">
                Paketler
            </Typography>
            <div className="summary-chips">
                <Chip label={`${sum.packages} paket`}/>
                <Chip label={`${sum.students} öğrenci`}/>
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
            <Button variant="outlined" color="primary" onClick={onExport} disabled={exporting || sum.packages === 0}
                    startIcon={exporting ? <CircularProgress size={16}/> : <GetApp/>}>
                Excel'e aktar
            </Button>
            {exportError && <Alert severity="error" role="alert" className="result-alert">{exportError}</Alert>}

            <Tabs value={tab} onChange={(e, v) => setTab(v)} indicatorColor="primary" className="result-tabs">
                <Tab label="Paketler"/>
                <Tab label="Şube kullanımı"/>
            </Tabs>

            {tab === 0 && (
                <>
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
                        <GroupAccordion key={g.key} group={g} onToggle={toggle}
                                        expanded={open[g.key] !== undefined ? open[g.key] : shown.length <= 3 || i === 0}/>
                    ))}
                </>
            )}
            {tab === 1 && (
                <SectionUsageTable usage={result.sectionUsage || []} caps={caps} onCapChange={onCapChange}/>
            )}
        </Paper>
    )
}

export default memo(PackageResults)
