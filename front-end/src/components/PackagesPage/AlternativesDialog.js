import React, { useEffect, useMemo, useState } from "react";
import {
    Button, Chip, CircularProgress, Dialog, DialogActions, DialogContent, DialogTitle, Paper, Typography, useMediaQuery,
    useTheme,
} from "@material-ui/core";
import { Alert } from "@material-ui/lab";
import { Warning } from "@material-ui/icons";
import { CoursePackageService } from "../../service";
import WeekGrid from "./WeekGrid";
import {
    changeLines, courseColors, errorText, gridRange, longRunText, metricChanges, scenarioPacks, scenarioTitle,
    scrollToElement,
} from "./packagesUtils";

const EMPTY_TEXT = "Bu paket için kurallara uyan bir değişim bulunamadı. Üst üste ders ve boşluk "
    + "sınırlarını ya da ders saatlerini genişletmek seçenek açabilir."

const NO_SWAP_TEXT = "Başka bir paketle kurallara uyan karşılıklı değişim çıkmadı; aşağıdakiler yalnız bu paketi değiştirir."

const TREND = { better: "▲ daha iyi", worse: "▼ daha kötü", same: "" }

const Legend = () => (
    <div className="alt-legend">
        <span><span className="week-block leaving" aria-hidden="true"/>kesik çizgi: kalkan ders</span>
        <span><span className="week-block arriving" aria-hidden="true"/>kalın çerçeve: yeni yeri</span>
        <span><span className="week-block calm" aria-hidden="true"/>soluk: değişmeyen ders</span>
    </div>
)

const ChangeBlock = ({ change, range, colors, timeWindow }) => {
    const { before, after } = change
    return (
        <div className="alt-change">
            <div className="alt-change-head">
                <Typography variant="subtitle2" component="h4">
                    {`${change.label} · Paket ${change.packageNo} · ${after.studentCount} öğrenci`}
                </Typography>
                <Chip size="small" color={change.target ? "primary" : "default"}
                      variant={change.target ? "default" : "outlined"}
                      label={change.target ? "Seçtiğiniz paket" : "Bu paket de değişiyor"}/>
            </div>
            {range && (
                <div className="alt-weeks">
                    {[["before", "Şimdi", before], ["after", "Değişince", after]].map(([mode, title, pack]) => (
                        <div key={mode}>
                            <Typography variant="body2" component="h5" className="alt-week-title">{title}</Typography>
                            <WeekGrid sections={pack.sections} longRuns={pack.longRuns} range={range} colors={colors}
                                      timeWindow={timeWindow} mode={mode} changed={change.changedCourses}/>
                        </div>
                    ))}
                </div>
            )}
            <ul className="alt-lines">
                {changeLines(change).map(line => <li key={line}>{line}</li>)}
            </ul>
            <div className="alt-metrics">
                {metricChanges(before, after).map(m => (
                    <span key={m.label} className={`trend-${m.trend}`}>
                        {[`${m.label} ${m.from} → ${m.to}`, TREND[m.trend]].filter(Boolean).join(" ")}
                    </span>
                ))}
            </div>
            {(after.longRuns || []).map((run, i) => (
                <div key={i} className={run.singleBlock ? "long-run-line" : "long-run-line over"}>
                    <Warning fontSize="small" titleAccess="Uyarı"/>
                    <span>{longRunText(run)}</span>
                </div>
            ))}
        </div>
    )
}

const titleId = (no) => `alt-scenario-${no}`

const Scenario = ({ scenario, timeWindow, onApply }) => {
    const packs = useMemo(() => scenarioPacks(scenario), [scenario])
    const range = useMemo(() => gridRange(packs), [packs])
    const colors = useMemo(() => courseColors(packs), [packs])
    return (
        <Paper variant="outlined" className="alt-scenario">
            <Typography variant="subtitle1" component="h3" className="alt-title" tabIndex={-1}
                        id={titleId(scenario.no)}>
                {scenarioTitle(scenario)}
            </Typography>
            <Legend/>
            {scenario.changes.map(c => (
                <ChangeBlock key={`${c.groupKey}-${c.packageNo}`} change={c} range={range} colors={colors}
                             timeWindow={timeWindow}/>
            ))}
            <Button variant="contained" color="primary" className="alt-apply"
                    aria-label={`Bu öneriyi uygula: öneri ${scenario.no}`} onClick={() => onApply(scenario)}>
                Bu öneriyi uygula
            </Button>
        </Paper>
    )
}

const jumpTo = (no) => {
    const el = document.getElementById(titleId(no))
    if (!el) return
    el.focus({ preventScroll: true })
    scrollToElement(el)
}

// Açıkken bağlıdır; kapanınca kaldırılır, geç gelen yanıt yok sayılır.
const AlternativesDialog = ({ target, semester, result, onClose, onApply }) => {
    const theme = useTheme()
    const phone = useMediaQuery(theme.breakpoints.down("xs"))
    const [state, setState] = useState({ status: "loading" })
    const [attempt, setAttempt] = useState(0)
    const { groupKey, packageNo, label } = target

    useEffect(() => {
        let ignored = false
        setState({ status: "loading" })
        CoursePackageService.getAlternatives({ semester, groupKey, packageNo, result })
            .then(r => {
                if (ignored) return
                if (!r.data || !Array.isArray(r.data.scenarios)) {
                    setState({ status: "error", text: "Sunucudan anlaşılamayan bir yanıt geldi." })
                    return
                }
                setState({ status: "ok", scenarios: r.data.scenarios })
            })
            .catch(err => {
                if (ignored) return
                const res = err && err.response
                setState({ status: "error", text: errorText(res && res.status, res && res.data) })
            })
        return () => { ignored = true }
    }, [semester, groupKey, packageNo, result, attempt])

    const scenarios = state.status === "ok" ? state.scenarios : []

    return (
        <Dialog open onClose={onClose} fullScreen={phone} fullWidth maxWidth={false} className="packages-dialog"
                aria-labelledby="alternatives-title">
            <DialogTitle id="alternatives-title">{`Paket ${packageNo} için alternatifler · ${label}`}</DialogTitle>
            <DialogContent dividers>
                {state.status === "loading" && (
                    <div className="center-box"><CircularProgress aria-label="Alternatifler aranıyor"/></div>
                )}
                {state.status === "error" && (
                    <Alert severity="error"
                           action={<Button color="inherit" size="small" onClick={() => setAttempt(a => a + 1)}>
                               Yeniden dene
                           </Button>}>
                        {state.text}
                    </Alert>
                )}
                {state.status === "ok" && scenarios.length === 0 && <Alert severity="info">{EMPTY_TEXT}</Alert>}
                {scenarios.length > 0 && scenarios.every(s => s.type !== "SWAP") && (
                    <Alert severity="info" className="result-alert">{NO_SWAP_TEXT}</Alert>
                )}
                {scenarios.length > 2 && (
                    <div className="alt-jump">
                        {scenarios.map(s => (
                            <Chip key={s.no} variant="outlined" onClick={() => jumpTo(s.no)}
                                  label={`Öneri ${s.no} · ${s.courseCodes.join(", ")}${s.type === "SWAP" ? " ⇄" : ""}`}/>
                        ))}
                    </div>
                )}
                {scenarios.map(s => (
                    <Scenario key={s.no} scenario={s} timeWindow={result.timeWindow} onApply={onApply}/>
                ))}
            </DialogContent>
            <DialogActions>
                <Button onClick={onClose}>Kapat</Button>
            </DialogActions>
        </Dialog>
    )
}

export default AlternativesDialog
