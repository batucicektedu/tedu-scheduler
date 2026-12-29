import React, { memo, useState } from "react";
import {
    Chip, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography,
} from "@material-ui/core";
import { ArrowUpward, ErrorOutline } from "@material-ui/icons";
import {
    capacityPlaceholder, courseMatches, fairShare, isBadCap, isOverCapacity, usageLabel,
} from "./packagesUtils";

const UsageRow = memo(({ course, cap, onCapChange }) => {
    const fair = fairShare(course.sections)
    const placeholder = capacityPlaceholder(course.sections)
    return (
        <TableRow>
            <TableCell>
                <strong>{course.courseCode}</strong>
                <div className="muted small">{course.courseName}</div>
            </TableCell>
            <TableCell align="right">{course.totalStudents}</TableCell>
            <TableCell>
                <div className="usage-chips">
                    {course.sections.map(s => {
                        const full = isOverCapacity(course, s)
                        const over = s.packages > fair
                        const style = full ? "usage-overcap" : s.students === 0 ? "usage-zero"
                            : over ? "usage-over" : "usage-full"
                        const icon = full ? <ErrorOutline titleAccess="Kapasitenin üstünde"/>
                            : over ? <ArrowUpward titleAccess="Eşit paylaşımın üstünde"/> : undefined
                        return (
                            <Chip key={s.sectionCode} size="small" variant="outlined" className={style} icon={icon}
                                  label={usageLabel(s)}/>
                        )
                    })}
                </div>
            </TableCell>
            <TableCell>
                <TextField size="small" variant="outlined" value={cap} placeholder={placeholder}
                           className={placeholder === "sınırsız" ? "cap-field" : "cap-field has-capacity"}
                           error={isBadCap(cap)}
                           helperText={isBadCap(cap) ? "1 ya da daha büyük bir sayı yazın" : undefined}
                           inputProps={{ inputMode: "numeric", "aria-label": `${course.courseCode} şube başına en çok` }}
                           onChange={e => onCapChange(course.courseCode, e.target.value)}/>
            </TableCell>
        </TableRow>
    )
})

const SectionUsageTable = ({ usage, caps, onCapChange }) => {
    const [q, setQ] = useState("")
    const shown = usage.filter(c => courseMatches(c, q))
    return (
        <div>
            <Typography variant="body2" className="muted">
                Bir şubeye gelecek öğrenci sayısını sınırlamak için sayı yazıp yeniden üretin.
                Mavi şubelere öğrenci geliyor, soluk olanlar boş. Koyu mavi ve ok, eşit paylaşımdan fazla
                paket alan şubeyi gösterir. Turuncu ve ünlem, kapasitesi aşılan şubedir.
            </Typography>
            <div className="filters">
                <TextField label="Ders ara" size="small" variant="outlined" value={q} className="filter-search"
                           onChange={e => setQ(e.target.value)}/>
            </div>
            {shown.length === 0 ? <Typography className="muted">Ders bulunamadı.</Typography> : (
                <TableContainer>
                    <Table size="small" className="usage-table">
                        <TableHead>
                            <TableRow>
                                <TableCell>Ders</TableCell>
                                <TableCell align="right">Toplam öğrenci</TableCell>
                                <TableCell>Şubeler</TableCell>
                                <TableCell>Şube başına en çok</TableCell>
                            </TableRow>
                        </TableHead>
                        <TableBody>
                            {shown.map(c => (
                                <UsageRow key={c.courseCode} course={c} cap={caps[c.courseCode] || ""}
                                          onCapChange={onCapChange}/>
                            ))}
                        </TableBody>
                    </Table>
                </TableContainer>
            )}
        </div>
    )
}

export default SectionUsageTable
