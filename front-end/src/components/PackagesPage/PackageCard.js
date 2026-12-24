import React, { memo } from "react";
import { Paper, Typography } from "@material-ui/core";
import { Warning } from "@material-ui/icons";
import WeekGrid from "./WeekGrid";
import { hoursText, longRunText } from "./packagesUtils";

const PackageCard = ({ pkg, range, colors }) => (
    <Paper variant="outlined" className="package-card">
        <Typography variant="subtitle1" component="h4" className="package-title">
            {`Paket ${pkg.no} · ${pkg.studentCount} öğrenci`}
        </Typography>
        <Typography variant="body2" className="muted">
            {`${pkg.dayCount} gün · ${pkg.idleHours} boş saat · en uzun ${pkg.longestRun} saat üst üste`}
        </Typography>
        {pkg.sameAs != null && (
            <Typography variant="body2" className="muted">{`Paket ${pkg.sameAs} ile aynı program`}</Typography>
        )}
        {range && <WeekGrid sections={pkg.sections} longRuns={pkg.longRuns} range={range} colors={colors}/>}
        <ul className="section-list">
            {pkg.sections.map(s => (
                <li key={s.sectionCode}>
                    <span className="color-dot" style={{ backgroundColor: colors[s.courseCode] }} aria-hidden="true"/>
                    <div>
                        <div><strong>{s.sectionCode}</strong> {s.courseName}</div>
                        <div className="muted small">
                            {[hoursText(s.hours), (s.rooms || []).join(", ")].filter(Boolean).join(" · ")}
                        </div>
                    </div>
                </li>
            ))}
        </ul>
        {(pkg.longRuns || []).map((run, i) => (
            <div key={i} className={run.singleBlock ? "long-run-line" : "long-run-line over"}>
                <Warning fontSize="small" titleAccess="Uyarı"/>
                <span>{longRunText(run)}</span>
            </div>
        ))}
    </Paper>
)

export default memo(PackageCard)
