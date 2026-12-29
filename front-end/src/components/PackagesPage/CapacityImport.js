import React, { useEffect, useRef, useState } from "react";
import {
    Button, Chip, CircularProgress, Dialog, DialogActions, DialogContent, DialogTitle, TextField, Typography,
    useMediaQuery, useTheme,
} from "@material-ui/core";
import { Alert } from "@material-ui/lab";
import { Cancel } from "@material-ui/icons";
import axios from "axios";
import { SectionCapacityService } from "../../service";
import { importErrorText } from "../CurriculaPage/curriculaUtils";
import { capacityLists, isExcelName } from "./packagesUtils";

// Kontrol ya da kayıt sonucunun özeti.
const Summary = ({ data, saved }) => (
    <div className="import-summary">
        <Alert severity={saved ? "success" : "info"}>
            {saved
                ? `Şube kapasiteleri kaydedildi: ${data.created || 0} yeni, ${data.updated || 0} değişen, ${data.unchanged || 0} aynı.`
                : "Kontrol tamamlandı, henüz kaydedilmedi."}
        </Alert>
        <div className="summary-chips">
            <Chip label={`Eşleşen şube: ${data.matched || 0}`}/>
            <Chip label={`Yeni: ${data.created || 0}`}/>
            <Chip label={`Değişen: ${data.updated || 0}`}/>
            <Chip label={`Aynı: ${data.unchanged || 0}`}/>
        </div>
        {capacityLists(data).map(list => (
            <div key={list.title}>
                <Typography variant="subtitle2">{list.title}</Typography>
                <ul className="capacity-list">
                    {list.lines.map((line, i) => <li key={i}>{line}</li>)}
                </ul>
                {list.more > 0 && <Typography variant="body2" className="muted">{`ve ${list.more} şube daha`}</Typography>}
            </div>
        ))}
    </div>
)

// Açıkken bağlıdır. Akış CurriculaImport ile aynı: Kontrol Et (dryRun), sonra Kaydet.
const CapacityImport = ({ semester, onClose, onSaved }) => {
    const theme = useTheme()
    const phone = useMediaQuery(theme.breakpoints.down("xs"))
    const [key, setKey] = useState("")
    const [file, setFile] = useState(null)
    const [busy, setBusy] = useState("")          // "", "check", "save"
    const [check, setCheck] = useState(null)      // başarılı kontrol yanıtı
    const [result, setResult] = useState(null)    // { data, saved } ekranda gösterilen özet
    const [error, setError] = useState("")
    const keyRef = useRef(null)
    const fileRef = useRef(null)
    const focusKey = useRef(false)
    const cancelRef = useRef(null)
    const runId = useRef(0)
    const mounted = useRef(true)

    useEffect(() => () => {
        mounted.current = false
        if (cancelRef.current) cancelRef.current.cancel()
    }, [])

    // İstek sürerken alan kilitli olduğundan odak, kilit açılınca verilir.
    useEffect(() => {
        if (!busy && focusKey.current) {
            focusKey.current = false
            if (keyRef.current) keyRef.current.focus()
        }
    }, [busy])

    const resetResults = () => { setCheck(null); setResult(null); setError("") }

    const handleFile = (e) => {
        const picked = e.target.files && e.target.files[0]
        e.target.value = ""
        if (!picked) return
        resetResults()
        if (!isExcelName(picked.name)) {
            setFile(null)
            setError(`Yalnız .xlsx ya da .xls dosyası seçilebilir: ${picked.name}`)
            return
        }
        setFile(picked)
    }

    const removeFile = () => { resetResults(); setFile(null) }

    const sendCheck = (e) => {
        e.preventDefault()   // Enter yalnız Kontrol Et'i çalıştırır
        if (!key || !file || busy) return
        const id = ++runId.current
        const source = axios.CancelToken.source()
        cancelRef.current = source
        resetResults()
        setBusy("check")
        SectionCapacityService.importSectionCapacities(key, semester, file, true, source.token)
            .then(r => { if (id === runId.current && mounted.current) { setCheck(r.data); setResult({ data: r.data, saved: false }) } })
            .catch(err => {
                if (axios.isCancel(err) || id !== runId.current || !mounted.current) return
                setError(importErrorText(err, "check"))
                if (err.response && err.response.status === 403) focusKey.current = true
            })
            .finally(() => { if (id === runId.current && mounted.current) { setBusy(""); cancelRef.current = null } })
    }

    const cancelCheck = () => {
        runId.current++
        if (cancelRef.current) cancelRef.current.cancel()
        cancelRef.current = null
        setBusy("")
    }

    const sendSave = () => {
        if (!check || busy) return
        const id = ++runId.current
        setBusy("save")
        setError("")
        SectionCapacityService.importSectionCapacities(key, semester, file, false)
            .then(r => {
                if (id !== runId.current || !mounted.current) return
                setResult({ data: r.data, saved: true })
                setCheck(null)
                setFile(null)
                onSaved()
            })
            .catch(err => {
                if (id !== runId.current || !mounted.current) return
                setError(importErrorText(err, "save"))
                if (err.response && err.response.status === 403) {
                    focusKey.current = true   // kontrol kalır
                } else {
                    setCheck(null)
                    setResult(null)
                    // Yanıt gelmediyse kaydedilmiş olabilir; durum yeniden okunsun.
                    if (!err.response) onSaved()
                }
            })
            .finally(() => { if (id === runId.current && mounted.current) setBusy("") })
    }

    const checking = busy === "check"
    const saving = busy === "save"

    return (
        <Dialog open onClose={saving ? undefined : onClose} fullScreen={phone} fullWidth maxWidth="sm"
                className="packages-dialog capacity-dialog" aria-labelledby="capacity-title">
            <DialogTitle id="capacity-title">Açılan Dersler dosyası yükle</DialogTitle>
            <DialogContent dividers>
                <Typography variant="body2" className="muted">
                    Önce Kontrol Et'e basın; bu adım hiçbir şeyi kaydetmez. Dosyada olmayan şubelerin kayıtlı kapasitesi
                    değişmez.
                </Typography>
                <form className="import-form" onSubmit={sendCheck}>
                    <TextField id="capacity-key" label="Yönetici Anahtarı" type="password" value={key} size="small" variant="outlined"
                               inputRef={keyRef} autoComplete="off" disabled={!!busy}
                               onChange={e => setKey(e.target.value)}/>
                    {/* label düğmesi klavyeyle açılmaz; seçici düğmeden tetiklenir. */}
                    <Button variant="outlined" disabled={!!busy} onClick={() => fileRef.current.click()}>
                        Excel Dosyası Seç
                    </Button>
                    <input type="file" accept=".xlsx,.xls" hidden ref={fileRef} onChange={handleFile}/>
                    <Button type="submit" variant="contained" color="primary" disabled={!key || !file || !!busy}
                            startIcon={checking ? <CircularProgress size={16} color="inherit"/> : null}>
                        {checking ? "Kontrol ediliyor…" : "Kontrol Et"}
                    </Button>
                    {checking && <Button variant="text" onClick={cancelCheck}>Vazgeç</Button>}
                    <Button type="button" variant="contained" color="secondary" disabled={!check || !!busy}
                            onClick={sendSave}
                            startIcon={saving ? <CircularProgress size={16} color="inherit"/> : null}>
                        {saving ? "Kaydediliyor…" : "Kaydet"}
                    </Button>
                </form>
                {saving && <Typography variant="body2" role="status">Kaydediliyor… Sayfayı kapatmayın.</Typography>}
                {file && (
                    <Chip label={file.name} className="capacity-file" disabled={!!busy} onDelete={removeFile}
                          deleteIcon={<Cancel titleAccess={`${file.name} dosyasını çıkar`}/>}/>
                )}
                {error && <Alert severity="error" role="alert">{error}</Alert>}
                <div aria-live="polite">
                    {result && <Summary data={result.data} saved={result.saved}/>}
                </div>
            </DialogContent>
            <DialogActions>
                <Button onClick={onClose} disabled={saving}>Kapat</Button>
            </DialogActions>
        </Dialog>
    )
}

export default CapacityImport
