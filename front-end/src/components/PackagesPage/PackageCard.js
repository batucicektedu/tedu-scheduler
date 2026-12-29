import React, { memo } from "react";
import { Button, Chip, Paper, Typography } from "@material-ui/core";
import { Warning } from "@material-ui/icons";
import WeekGrid from "./WeekGrid";
import { hoursText, longRunText, membersText, overLimit } from "./packagesUtils";
import { accusative, packageKey } from "./savedUtils";

const LimitChip = ({ value, limit }) => (overLimit(value, limit)
    ? <> <Chip component="span" size="small" className="chip-warning" label={`sınır ${limit}`}/></>
    : null)

const PackageCard = ({
    pkg, groupKey, programme, range, colors, timeWindow, onSuggest, suggestBlocked, maxGap, maxIdle, onSave,
}) => (
    <Paper variant="outlined" className="package-card">
        <div className="package-head">
            <Typography variant="subtitle1" component="h4" className="package-title">
                {`Paket ${pkg.no} · ${pkg.studentCount} öğrenci`}
            </Typography>
            <div className="package-actions">
                <Button size="small" aria-label={`Paket ${accusative(pkg.no)} kaydet`}
                        onClick={() => onSave(packageKey(groupKey, pkg.no))}>
                    Kaydet
                </Button>
                {/* Devre dışı düğme ipucu göstermez; title sarmalayıcıda. */}
                <span title={suggestBlocked || undefined}>
                    <Button variant="outlined" color="primary" size="small" disabled={!!suggestBlocked}
                            aria-label={`Alternatif öner: ${programme}, paket ${pkg.no}`}
                            onClick={() => onSuggest({ groupKey, packageNo: pkg.no, label: programme })}>
                        Alternatif öner
                    </Button>
                </span>
            </div>
        </div>
        {pkg.shared && (
            <Typography variant="body2" className="shared-line">
                {`Ortak paket ${pkg.shared.no}: `
                    + `${membersText((pkg.shared.members || []).filter(m => m.key !== groupKey))} ile birlikte, `
                    + `toplam ${pkg.shared.totalStudents} öğrenci`}
            </Typography>
        )}
        <Typography variant="body2" className="muted">
            {`${pkg.dayCount} gün · ${pkg.idleHours} boş saat`}
            <LimitChip value={pkg.idleHours} limit={maxIdle}/>
            {` · en uzun ${pkg.longestRun} saat üst üste`}
            {typeof pkg.longestGap === "number" && ` · En uzun boşluk ${pkg.longestGap} saat`}
            <LimitChip value={pkg.longestGap} limit={maxGap}/>
        </Typography>
        {pkg.sameAs != null && (
            <Typography variant="body2" className="muted">{`Paket ${pkg.sameAs} ile aynı program`}</Typography>
        )}
        <div className="package-body">
            {range && (
                <WeekGrid sections={pkg.sections} longRuns={pkg.longRuns} range={range} colors={colors}
                          timeWindow={timeWindow}/>
            )}
            <ul className="section-list">
                {pkg.sections.map(s => (
                    <li key={s.sectionCode}>
                        <span className="color-dot" style={{ backgroundColor: colors[s.courseCode] }} aria-hidden="true"/>
                        <div>
                            <div>
                                <strong>{s.sectionCode}</strong> {s.courseName}
                                {pkg.shared && (pkg.shared.commonCourses || []).indexOf(s.courseCode) !== -1
                                    && <> <span className="common-mark">ortak</span></>}
                            </div>
                            <div className="muted small">
                                {[hoursText(s.hours), (s.rooms || []).join(", ")].filter(Boolean).join(" · ")}
                                {s.outsideWindow && <> · <span className="outside-text">ders saatleri dışında</span></>}
                            </div>
                        </div>
                    </li>
                ))}
            </ul>
        </div>
        {(pkg.longRuns || []).map((run, i) => (
            <div key={i} className={run.singleBlock ? "long-run-line" : "long-run-line over"}>
                <Warning fontSize="small" titleAccess="Uyarı"/>
                <span>{longRunText(run)}</span>
            </div>
        ))}
    </Paper>
)

export default memo(PackageCard)
