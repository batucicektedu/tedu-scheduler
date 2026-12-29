import React, { useState } from "react";
import {
    Button, Chip, CircularProgress, FormControl, FormControlLabel, InputAdornment, InputLabel, MenuItem, Paper,
    Select, Switch, TextField, Typography,
} from "@material-ui/core";
import { Alert } from "@material-ui/lab";
import { Cancel } from "@material-ui/icons";
import { hueClass } from "../PageNav/pageColors";
import CapacityImport from "./CapacityImport";
import {
    addBlocked, blockText, capacityStatusText, clockText, DAY_LABELS, DAY_NAMES, DAY_ORDER, inRange, MAX_HOUR, MIN_HOUR, removeBlocked,
    isBadLimit, MAX_GAP, MAX_IDLE, semesterKey, toggleDay, windowProblem,
} from "./packagesUtils";

const hoursFrom = (first, last) => Array.from({ length: last - first + 1 }, (v, i) => first + i)
const START_HOURS = hoursFrom(MIN_HOUR, MAX_HOUR - 1)
const END_HOURS = hoursFrom(MIN_HOUR + 1, MAX_HOUR)

const SmallSelect = ({ id, label, value, onChange, options, className }) => (
    <FormControl variant="outlined" size="small" className={className}>
        <InputLabel id={id}>{label}</InputLabel>
        <Select labelId={id} label={label} value={value} onChange={e => onChange(e.target.value)}>
            {options.map(o => <MenuItem key={o.value} value={o.value} disabled={o.disabled}>{o.text}</MenuItem>)}
        </Select>
    </FormControl>
)

const hourOptions = (hours, after) =>
    hours.map(h => ({ value: h, text: clockText(h), disabled: after !== undefined && h <= after }))
const DAY_OPTIONS = DAY_ORDER.map(d => ({ value: d, text: DAY_NAMES[d] }))

// Boş bırakılabilen saat sınırı.
const GapField = ({ label, value, onChange, max, help }) => {
    const bad = isBadLimit(value, max)
    return (
        <TextField label={label} type="number" size="small" variant="outlined" value={value} placeholder="sınırsız"
                   id={`packages-gap-${max}`} className="number-field wide" error={bad}
                   onChange={e => onChange(e.target.value)} InputLabelProps={{ shrink: true }}
                   inputProps={{ min: 0, max }}
                   InputProps={{ endAdornment: <InputAdornment position="end">saat</InputAdornment> }}
                   helperText={bad ? `0–${max} arası yazın ya da boş bırakın.` : help}/>
    )
}

const TimeWindow = ({ value, onChange }) => {
    const [draft, setDraft] = useState({ day: "Mo", start: 12, end: 13 })
    const change = (field) => (v) => setDraft(d => ({ ...d, [field]: v }))
    const problem = windowProblem(value)
    return (
        <div className={`time-window ${hueClass(2)}`}>
            <Typography variant="subtitle1" component="h3" className="window-title">
                Derslerin konulabildiği saatler
            </Typography>
            <div className="window-row">
                <div className="window-group" role="group" aria-label="Ders günleri">
                    {DAY_ORDER.map(day => {
                        const on = value.days.indexOf(day) !== -1
                        return (
                            <Chip key={day} label={DAY_LABELS[day]} aria-pressed={on}
                                  color={on ? "primary" : "default"} variant={on ? "default" : "outlined"}
                                  onClick={() => onChange(toggleDay(value, day))}/>
                        )
                    })}
                </div>
                <div className="window-group">
                    <SmallSelect id="packages-window-start" label="Başlangıç" className="window-hour"
                                 value={value.start} options={hourOptions(START_HOURS)}
                                 onChange={start => onChange(
                                     { ...value, start, end: value.end <= start ? start + 1 : value.end })}/>
                    <SmallSelect id="packages-window-end" label="Bitiş" className="window-hour"
                                 value={value.end} options={hourOptions(END_HOURS, value.start)}
                                 onChange={end => onChange({ ...value, end })}/>
                </div>
                <div className="window-blocked">
                    <Typography variant="body2" className="muted">Ders konmayan aralıklar</Typography>
                    {value.blocked.length > 0 && (
                        <div className="window-group">
                            {value.blocked.map((b, i) => (
                                <Chip key={`${b.day}-${b.start}`} label={blockText(b)}
                                      onDelete={() => onChange(removeBlocked(value, i))}
                                      deleteIcon={<Cancel titleAccess={`${blockText(b)} aralığını sil`}/>}/>
                            ))}
                        </div>
                    )}
                    <div className="window-group">
                        <SmallSelect id="packages-blocked-day" label="Gün" className="window-day"
                                     value={draft.day} options={DAY_OPTIONS} onChange={change("day")}/>
                        <SmallSelect id="packages-blocked-start" label="Başlangıç" className="window-hour"
                                     value={draft.start} options={hourOptions(START_HOURS)} onChange={change("start")}/>
                        <SmallSelect id="packages-blocked-end" label="Bitiş" className="window-hour"
                                     value={draft.end} options={hourOptions(END_HOURS)} onChange={change("end")}/>
                        <Button variant="outlined" color="primary" disabled={draft.end <= draft.start}
                                onClick={() => onChange(addBlocked(value, draft))}>
                            Aralık ekle
                        </Button>
                    </div>
                </div>
            </div>
            <Typography variant="body2" className="muted">
                Bu saatlerin dışındaki şubeler kullanılmaz. Başka şubesi olmayan dersler pakete konur ve işaretlenir.
            </Typography>
            {problem && <Typography variant="body2" color="error" role="alert">{problem}</Typography>}
        </div>
    )
}

// capacity: { status: "idle" | "loading" | "ok" | "error", data }
const Capacities = ({ semester, capacity, onRetry, use, onUse, onSaved }) => {
    const [open, setOpen] = useState(false)
    return (
        <div className={`capacity-block ${hueClass(0)}`}>
            <Typography variant="subtitle1" component="h3" className="window-title">Şube kapasiteleri</Typography>
            <div className="capacity-row">
                <FormControlLabel label="Şube kapasitelerini kullan"
                                  control={<Switch color="primary" checked={use}
                                                   inputProps={{ "aria-describedby": "packages-capacity-help" }}
                                                   onChange={e => onUse(e.target.checked)}/>}/>
                {capacity.status === "loading" && (
                    <CircularProgress size={20} aria-label="Kapasite bilgisi yükleniyor"/>
                )}
                {capacity.status === "ok" && (
                    <Typography variant="body2" className="capacity-status">
                        {capacityStatusText(capacity.data)}
                    </Typography>
                )}
                <Button variant="outlined" color="primary" disabled={semester === null}
                        onClick={() => setOpen(true)}>
                    Açılan Dersler dosyası yükle
                </Button>
            </div>
            {capacity.status === "error" && (
                <Alert severity="warning" role="alert"
                       action={<Button color="inherit" size="small" onClick={onRetry}>Yeniden dene</Button>}>
                    Kapasite bilgisi alınamadı.
                </Alert>
            )}
            <Typography variant="body2" className="muted" id="packages-capacity-help">
                Bir şubeye kapasitesinden çok öğrenci konmamaya çalışılır; zorunlu aşımlar yazılır. 'Şube kullanımı'na
                yazdığınız sınır kapasitenin yerine geçer.
            </Typography>
            {open && <CapacityImport semester={semester} onClose={() => setOpen(false)} onSaved={onSaved}/>}
        </div>
    )
}

const PackageSettings = ({
    status, onRetry, semesters, selectedKey, onSemester, limit, onLimit, groupSize, onGroupSize,
    timeWindow, onTimeWindow, mergeSmall, onMergeSmall,
    capacity, onRetryCapacity, useCapacities, onUseCapacities, onCapacitySaved,
    maxGap, onMaxGap, maxIdle, onMaxIdle,
}) => {
    const badLimit = !inRange(limit, 1, 12)
    const badSize = !inRange(groupSize, 1, 5000)
    return (
        <Paper className={`section-card ${hueClass(0)}`}>
            <Typography variant="h6" component="h2">Ayarlar</Typography>
            {status === "loading" && (
                <div className="center-box"><CircularProgress aria-label="Dönemler yükleniyor"/></div>
            )}
            {status === "error" && (
                <Alert severity="error" role="alert"
                       action={<Button color="inherit" size="small" onClick={onRetry}>Yeniden dene</Button>}>
                    Dönem listesi alınamadı.
                </Alert>
            )}
            {status === "ok" && semesters.length === 0 && (
                <Alert severity="info">Henüz dönem yok.</Alert>
            )}
            <div className="filters settings-row">
                <FormControl variant="outlined" size="small" className="filter-select" disabled={selectedKey === null}>
                    <InputLabel id="packages-semester-label">Dönem</InputLabel>
                    <Select labelId="packages-semester-label" label="Dönem"
                            value={selectedKey === null ? "" : selectedKey}
                            onChange={e => onSemester(e.target.value)}>
                        {semesters.map(s => (
                            <MenuItem key={semesterKey(s)} value={semesterKey(s)}>{s.semesterName}</MenuItem>
                        ))}
                    </Select>
                </FormControl>
                <TextField id="packages-limit" label="Üst üste en fazla" type="number" size="small" variant="outlined" value={limit}
                           className="number-field wide" onChange={e => onLimit(e.target.value)} error={badLimit}
                           inputProps={{ min: 1, max: 12 }}
                           InputProps={{ endAdornment: <InputAdornment position="end">ders saati</InputAdornment> }}
                           helperText={badLimit ? "1–12 arası yazın." : "Bu kadar dersten sonra en az 1 saat ara olur."}/>
                <GapField label="Üst üste boşluk en fazla" value={maxGap} onChange={onMaxGap} max={MAX_GAP}
                          help="İki ders arasında en çok bu kadar beklenir."/>
                <GapField label="Haftalık toplam boşluk en fazla" value={maxIdle} onChange={onMaxIdle} max={MAX_IDLE}
                          help="Haftadaki bütün boşlukların toplamı."/>
                <TextField label="Bir pakette en çok" type="number" size="small" variant="outlined" value={groupSize}
                           className="number-field wide" onChange={e => onGroupSize(e.target.value)} error={badSize}
                           inputProps={{ min: 1, max: 5000 }}
                           InputProps={{ endAdornment: <InputAdornment position="end">öğrenci</InputAdornment> }}
                           helperText={badSize ? "1–5000 arası yazın." : " "}/>
            </div>
            <div className={`merge-row ${hueClass(1)}`}>
                <FormControlLabel label="Bölümleri bölme, küçükleri aynı pakette topla"
                                  control={<Switch color="primary" checked={mergeSmall}
                                                   inputProps={{ "aria-describedby": "packages-merge-help" }}
                                                   onChange={e => onMergeSmall(e.target.checked)}/>}/>
                <Typography variant="body2" className="muted" id="packages-merge-help">
                    Her bölüm en az sayıda pakete yerleşir (45 öğrenci, 25'lik paketle 2 paket). Tek pakete sığan küçük
                    bölümler, derslerinin en az yarısı ortak olan bölümlerle aynı pakete konur.
                </Typography>
            </div>
            <Capacities semester={selectedKey} capacity={capacity} onRetry={onRetryCapacity}
                        use={useCapacities} onUse={onUseCapacities} onSaved={onCapacitySaved}/>
            <TimeWindow value={timeWindow} onChange={onTimeWindow}/>
        </Paper>
    )
}

export default React.memo(PackageSettings)
