import React from "react";
import {
    Button, CircularProgress, FormControl, InputAdornment, InputLabel, MenuItem, Paper, Select, TextField,
    Typography,
} from "@material-ui/core";
import { Alert } from "@material-ui/lab";
import { inRange, semesterKey } from "./packagesUtils";

const PackageSettings = ({
    status, onRetry, semesters, selectedKey, onSemester, limit, onLimit, groupSize, onGroupSize,
}) => {
    const badLimit = !inRange(limit, 1, 12)
    const badSize = !inRange(groupSize, 1, 5000)
    return (
        <Paper className="section-card">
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
                <TextField label="Üst üste en fazla" type="number" size="small" variant="outlined" value={limit}
                           className="number-field wide" onChange={e => onLimit(e.target.value)} error={badLimit}
                           inputProps={{ min: 1, max: 12 }}
                           InputProps={{ endAdornment: <InputAdornment position="end">ders saati</InputAdornment> }}
                           helperText={badLimit ? "1–12 arası yazın." : "Bu kadar dersten sonra en az 1 saat ara olur."}/>
                <TextField label="Bir pakette en çok" type="number" size="small" variant="outlined" value={groupSize}
                           className="number-field wide" onChange={e => onGroupSize(e.target.value)} error={badSize}
                           inputProps={{ min: 1, max: 5000 }}
                           InputProps={{ endAdornment: <InputAdornment position="end">öğrenci</InputAdornment> }}
                           helperText={badSize ? "1–5000 arası yazın." : " "}/>
            </div>
        </Paper>
    )
}

export default React.memo(PackageSettings)
