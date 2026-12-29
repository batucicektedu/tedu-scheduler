import React from "react";
import { DAY_LABELS, inLongRun, isAllowed, mergedBlocks, rangeText, sectionNumber } from "./packagesUtils";

// Yalnız görsel; okunabilir karşılığı kartın altındaki şube listesidir.
// mode ("before" | "after") verilirse changed listesindeki dersler vurgulanır, diğerleri sakin görünür.
const WeekGrid = ({ sections, longRuns, range, colors, timeWindow, mode, changed }) => {
    const hours = []
    for (let h = range.start; h < range.end; h++) hours.push(h)
    const style = {
        gridTemplateColumns: `2em repeat(${range.days.length}, minmax(0, 1fr))`,
        gridTemplateRows: `auto repeat(${hours.length}, 28px)`,
    }
    return (
        <div className="week-grid" style={style} aria-hidden="true">
            {range.days.map((day, i) => (
                <div key={day} className="week-day" style={{ gridColumn: i + 2, gridRow: 1 }}>{DAY_LABELS[day]}</div>
            ))}
            {range.days.map((day, d) => hours.map((h, i) => !isAllowed(timeWindow, day, h) && (
                <div key={`off-${day}-${h}`} className="week-off" style={{ gridColumn: d + 2, gridRow: i + 2 }}/>
            )))}
            {hours.map((h, i) => (
                <React.Fragment key={h}>
                    <div className="week-hour" style={{ gridColumn: 1, gridRow: i + 2 }}>{h < 10 ? `0${h}` : h}</div>
                    <div className="week-line" style={{ gridColumn: "2 / -1", gridRow: i + 2 }}/>
                </React.Fragment>
            ))}
            {mergedBlocks(sections).map(b => {
                const mark = !mode ? ""
                    : (changed || []).indexOf(b.courseCode) === -1 ? "calm" : mode === "before" ? "leaving" : "arriving"
                return (
                    <div key={`${b.sectionCode}-${b.day}-${b.start}`}
                         className={["week-block", inLongRun(b, longRuns) && "long-run", mark].filter(Boolean).join(" ")}
                         style={{
                             gridColumn: range.days.indexOf(b.day) + 2,
                             gridRow: `${b.start - range.start + 2} / ${b.end - range.start + 2}`,
                             ...(mark === "calm"
                                 ? { borderLeftColor: colors[b.courseCode] }
                                 : { backgroundColor: colors[b.courseCode] }),
                         }}
                         title={[b.courseName, rangeText(b), b.rooms.join(", ")].filter(Boolean).join(" · ")}>
                        <span>{b.courseCode}</span>
                        <span>{sectionNumber(b.sectionCode)}</span>
                    </div>
                )
            })}
        </div>
    )
}

export default WeekGrid
