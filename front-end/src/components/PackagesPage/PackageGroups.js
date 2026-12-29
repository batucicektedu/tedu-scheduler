import React, { memo, useEffect, useMemo, useRef, useState } from "react";
import {
    Button, Chip, CircularProgress, FormControl, IconButton, InputLabel, MenuItem, Paper, Select, TextField,
    Tooltip, Typography,
} from "@material-ui/core";
import { Alert, Autocomplete } from "@material-ui/lab";
import { Close, SwapHoriz } from "@material-ui/icons";
import { hueClass } from "../PageNav/pageColors";
import { facultyLabel, hasNoItems, normalizeSearch } from "../CurriculaPage/curriculaUtils";
import {
    addCourse, autoPackageCount, courseMatches, effectivePackageCount, groupLabel, perPackage, planText,
    removeCourse, rowCourses, rowKey, rowProblems, scrollToElement, swapCourse, termItems,
} from "./packagesUtils";

const TERMS = [1, 2, 3, 4, 5, 6, 7, 8]

const filterCourses = (options, { inputValue }) => options.filter(c => courseMatches(c, inputValue))

const filterPlanOptions = (options, { inputValue }) => {
    const needle = normalizeSearch(inputValue)
    if (!needle) return options
    return options.filter(p => [p.programName, p.programCode, p.label, planText(p)]
        .some(v => normalizeSearch(v).indexOf(needle) !== -1))
}

// Fakülteye göre gruplu; lisansı olan fakülteler ve lisans programları önce.
const planOptions = (plans) => {
    const list = plans.filter(p => !hasNoItems(p))
    const hasUndergraduate = new Set(list.filter(p => p.kind === "UNDERGRADUATE").map(p => p.faculty))
    const rank = (p) => (hasUndergraduate.has(p.faculty) ? 0 : 1)
    const level = (p) => (p.kind === "UNDERGRADUATE" ? 0 : 1)
    return list.sort((a, b) =>
        rank(a) - rank(b)
        || facultyLabel(a.faculty).localeCompare(facultyLabel(b.faculty), "tr")
        || level(a) - level(b)
        || planText(a).localeCompare(planText(b), "tr"))
}

const AddBar = memo(({ plans, defaultTermValue, onAdd }) => {
    const [selected, setSelected] = useState([])
    const [term, setTerm] = useState(defaultTermValue)
    useEffect(() => { setTerm(defaultTermValue) }, [defaultTermValue])
    const options = useMemo(() => planOptions(plans), [plans])

    const add = () => {
        onAdd(selected.map(p => p.id), term)
        setSelected([])
    }

    return (
        <div className="filters add-bar">
            <Autocomplete multiple disableCloseOnSelect size="small" className="plan-picker"
                          options={options} value={selected}
                          onChange={(e, value) => setSelected(value)}
                          groupBy={p => facultyLabel(p.faculty)}
                          getOptionLabel={planText}
                          getOptionSelected={(a, b) => a.id === b.id}
                          filterOptions={filterPlanOptions}
                          noOptionsText="Müfredat bulunamadı"
                          openText="Aç" closeText="Kapat" clearText="Temizle"
                          renderInput={params => <TextField {...params} variant="outlined" label="Müfredat"/>}/>
            <FormControl variant="outlined" size="small" className="term-select">
                <InputLabel id="packages-term-label">Yarıyıl</InputLabel>
                <Select labelId="packages-term-label" label="Yarıyıl" value={term}
                        onChange={e => setTerm(e.target.value)}>
                    {TERMS.map(t => <MenuItem key={t} value={t}>{t}</MenuItem>)}
                </Select>
            </FormControl>
            <Button variant="outlined" color="primary" disabled={selected.length === 0} onClick={add}>Ekle</Button>
        </div>
    )
})

const CourseAdder = ({ courses, chosen, onPick }) => {
    const [input, setInput] = useState("")
    const options = useMemo(() => {
        const used = new Set(chosen.map(c => c.code))
        return courses.filter(c => !used.has(c.code))
    }, [courses, chosen])
    return (
        <Autocomplete size="small" className="course-adder" options={options} value={null} inputValue={input}
                      onInputChange={(e, value, reason) => setInput(reason === "reset" ? "" : value)}
                      onChange={(e, course) => { if (course) { onPick(course.code); setInput("") } }}
                      getOptionLabel={c => `${c.code} – ${c.name}`}
                      filterOptions={filterCourses}
                      noOptionsText="Ders bulunamadı"
                      openText="Aç" closeText="Kapat" clearText="Temizle"
                      renderInput={params => <TextField {...params} variant="outlined" label="Ders ekle"/>}/>
    )
}

const GroupRow = memo(({
    row, index, plan, detail, courses, offered, groupSize, mergeSmall, capped, capacities, tried, onChange, onRemove, onRetryDetail,
}) => {
    const key = rowKey(row)
    const data = detail && detail.data
    const items = useMemo(() => termItems(data, row.term), [data, row.term])
    const ready = !!(data && offered)
    const info = useMemo(() => (ready ? rowCourses(items, offered, row) : null), [ready, items, offered, row])
    const problems = info ? rowProblems(row, info.chosen, groupSize) : {}
    const studentsError = tried ? problems.students : undefined
    const coursesError = tried ? problems.courses : undefined
    const count = effectivePackageCount(row, groupSize)
    const each = perPackage(row.students, count)
    const auto = autoPackageCount(row.students, groupSize)
    const title = groupLabel(plan, row.term)
    let countText = each ? `paket başına en çok ${each} öğrenci` : ""
    if (mergeSmall && row.packageCount === "" && count) {
        countText = count === 1
            ? "tek paket, başka bölümlerle birleşebilir"
            : `${count} paket, paket başına en çok ${groupSize} öğrenci`
        if (capped) countText += " (şube sınırı daha çok paket gerektirebilir)"
        else if (capacities) countText += " (şube kapasitesi daha çok paket gerektirebilir)"
    }

    return (
        <div className={`group-row ${hueClass(index)}`}>
            <div className="group-row-head">
                <Typography variant="subtitle1" component="h3" className="group-title">{title}</Typography>
                <IconButton size="small" aria-label={`Kaldır: ${title}`} title="Kaldır" onClick={() => onRemove(key)}>
                    <Close fontSize="small"/>
                </IconButton>
            </div>
            <div className="group-numbers">
                <TextField label="Öğrenci sayısı" type="number" size="small" variant="outlined" required
                           className="number-field" value={row.students} inputProps={{ min: 1, max: 5000 }}
                           error={!!studentsError} helperText={studentsError}
                           onChange={e => {
                               const students = e.target.value
                               onChange(key, r => ({ ...r, students }))
                           }}/>
                <TextField label="Paket sayısı" type="number" size="small" variant="outlined"
                           className="number-field" value={row.packageCount} inputProps={{ min: 1, max: 100 }}
                           placeholder={auto ? String(auto) : "otomatik"} InputLabelProps={{ shrink: true }}
                           error={!!problems.packageCount} helperText={problems.packageCount}
                           onChange={e => {
                               const packageCount = e.target.value
                               onChange(key, r => ({ ...r, packageCount }))
                           }}/>
                {countText && <Typography variant="body2" className="muted">{countText}</Typography>}
            </div>

            {detail && detail.status === "error" && (
                <Alert severity="error" role="alert"
                       action={<Button color="inherit" size="small" onClick={() => onRetryDetail(row.planId)}>
                           Yeniden dene
                       </Button>}>
                    Müfredat ayrıntısı alınamadı.
                </Alert>
            )}
            {!info && !(detail && detail.status === "error") && offered && (
                <div className="center-box"><CircularProgress size={24} aria-label="Dersler yükleniyor"/></div>
            )}
            {info && (
                <>
                    <div className="course-chips">
                        {info.chosen.map(c => (
                            <Tooltip key={c.code} title={c.swapTo ? `${c.swapTo} ile değiştir` : c.name || ""}>
                                <Chip label={`${c.code} · ${c.sectionCount} şube`}
                                      icon={c.swapTo ? <SwapHoriz/> : undefined}
                                      onClick={c.swapTo ? () => onChange(key, r => swapCourse(r, c.itemCode)) : undefined}
                                      onDelete={() => onChange(key, r => removeCourse(r, c))}/>
                            </Tooltip>
                        ))}
                    </div>
                    {coursesError && <Typography variant="body2" color="error">{coursesError}</Typography>}
                    {info.notOffered.length > 0 && (
                        <Typography variant="body2" className="muted">
                            {`Bu dönem açılmamış: ${info.notOffered.join(", ")}`}
                        </Typography>
                    )}
                    {info.electives.length > 0 && (
                        <Typography variant="body2" className="muted">
                            {`Seçmeli, öğrenciye bırakıldı: ${info.electives.join(", ")}`}
                        </Typography>
                    )}
                    <CourseAdder courses={courses} chosen={info.chosen}
                                 onPick={code => onChange(key, r => addCourse(r, items, code))}/>
                </>
            )}
        </div>
    )
})

const PackageGroups = ({
    plansStatus, onRetryPlans, plans, coursesStatus, onRetryCourses, courses, offered, defaultTermValue,
    rows, details, groupSize, mergeSmall, tried, onAdd, onChange, onRemove, onRetryDetail,
    onGenerate, generating, disabled, reason, error, capsNote, onClearCaps, capacities,
}) => {
    const errorRef = useRef(null)
    useEffect(() => { if (error) scrollToElement(errorRef.current) }, [error])
    const byId = useMemo(() => {
        const map = {}
        plans.forEach(p => { map[p.id] = p })
        return map
    }, [plans])

    return (
        <Paper className={`section-card ${hueClass(1)}`}>
            <Typography variant="h6" component="h2">Paketler kimler için?</Typography>

            {plansStatus === "loading" && (
                <div className="center-box"><CircularProgress aria-label="Müfredatlar yükleniyor"/></div>
            )}
            {plansStatus === "error" && (
                <Alert severity="error" role="alert"
                       action={<Button color="inherit" size="small" onClick={onRetryPlans}>Yeniden dene</Button>}>
                    Müfredat listesi alınamadı.
                </Alert>
            )}
            {coursesStatus === "loading" && (
                <div className="center-box"><CircularProgress aria-label="Dersler yükleniyor"/></div>
            )}
            {coursesStatus === "error" && (
                <Alert severity="error" role="alert"
                       action={<Button color="inherit" size="small" onClick={onRetryCourses}>Yeniden dene</Button>}>
                    Dönemin dersleri alınamadı.
                </Alert>
            )}
            {plansStatus === "ok" && (
                <AddBar plans={plans} defaultTermValue={defaultTermValue} onAdd={onAdd}/>
            )}

            {plansStatus === "ok" && rows.length === 0 && (
                <Typography className="empty-text">Yukarıdan bir ya da birkaç müfredat seçip ekleyin.</Typography>
            )}
            <div className="group-rows">
                {rows.map((row, i) => byId[row.planId] && (
                    <GroupRow key={rowKey(row)} row={row} index={i} plan={byId[row.planId]} detail={details[row.planId]}
                              courses={courses} offered={offered} groupSize={groupSize} mergeSmall={mergeSmall}
                              capped={!!capsNote} capacities={capacities} tried={tried}
                              onChange={onChange} onRemove={onRemove} onRetryDetail={onRetryDetail}/>
                ))}
            </div>

            <div className="generate-bar">
                <Button variant="contained" color="primary" onClick={onGenerate} disabled={disabled || generating}
                        startIcon={generating ? <CircularProgress size={16}/> : null}>
                    Paketleri üret
                </Button>
                {reason && <Typography variant="body2" className="muted" role="status">{reason}</Typography>}
            </div>
            {capsNote && (
                <Typography variant="body2" className="muted caps-note" component="div">
                    {`Şube başına öğrenci sınırı: ${capsNote}.`}
                    <Button size="small" onClick={onClearCaps}>Sınırları kaldır</Button>
                </Typography>
            )}
            <div ref={errorRef}>
                {error && <Alert severity="error" role="alert" className="result-alert">{error}</Alert>}
            </div>
        </Paper>
    )
}

export default memo(PackageGroups)
