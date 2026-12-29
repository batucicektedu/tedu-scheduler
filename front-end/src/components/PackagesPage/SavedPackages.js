import React, { useEffect, useRef, useState } from "react";
import {
    Accordion, AccordionDetails, AccordionSummary, Button, Dialog, DialogActions, DialogContent,
    DialogContentText, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography,
} from "@material-ui/core";
import { Alert } from "@material-ui/lab";
import { ExpandMore } from "@material-ui/icons";
import { SavedPackagesService } from "../../service";
import { normalizeSearch } from "../CurriculaPage/curriculaUtils";
import { hueClass } from "../PageNav/pageColors";
import { changedText, savedErrorText } from "./savedUtils";

const SEARCH_FROM = 9

const Confirm = ({ text, action, onCancel, onConfirm, busy }) => (
    <Dialog open onClose={onCancel} className="packages-dialog" aria-describedby="saved-confirm-text">
        <DialogContent>
            <DialogContentText id="saved-confirm-text">{text}</DialogContentText>
        </DialogContent>
        <DialogActions>
            <Button onClick={onCancel} autoFocus>Vazgeç</Button>
            <Button color="secondary" variant="contained" disabled={busy} onClick={onConfirm}>{action}</Button>
        </DialogActions>
    </Dialog>
)

// Satır içi ad değiştirme: Enter kaydeder, Escape vazgeçer.
const RenameForm = ({ record, onDone, onCancel }) => {
    const [name, setName] = useState(record.name)
    const [busy, setBusy] = useState(false)
    const [error, setError] = useState("")

    const submit = (e) => {
        e.preventDefault()
        if (busy) return
        setBusy(true)
        setError("")
        SavedPackagesService.updateSavedPackage(record.id, { name })
            .then(r => onDone((r.data && r.data.name) || name.trim()))
            .catch(err => { setBusy(false); setError(savedErrorText(err)) })
    }

    return (
        <form className="rename-form" onSubmit={submit}
              onKeyDown={e => { if (e.key === "Escape") { e.preventDefault(); onCancel() } }}>
            <TextField id={`saved-name-${record.id}`} label="Yeni ad" size="small" variant="outlined" autoFocus
                       value={name} inputProps={{ maxLength: 120 }} error={!!error}
                       helperText={error || undefined} onChange={e => setName(e.target.value)}/>
            <Button type="submit" size="small" color="primary" disabled={busy}>Kaydet</Button>
            <Button size="small" onClick={onCancel}>Vazgeç</Button>
        </form>
    )
}

// saved: useSavedPackages sonucu.
const SavedPackages = ({ saved, openDisabled, onRenamed, onDeleted }) => {
    const { records, failed, reload, open, openError, pending, confirmOpen, cancelOpen } = saved
    const [expanded, setExpanded] = useState(false)
    const [query, setQuery] = useState("")
    const [editing, setEditing] = useState(null)      // adı değiştirilen kayıt
    const [removing, setRemoving] = useState(null)
    const [busy, setBusy] = useState(false)
    const [removeError, setRemoveError] = useState("")
    const [focus, setFocus] = useState(null)          // "summary" ya da kayıt id'si
    const summaryRef = useRef(null)
    const renameRefs = useRef({})

    // Yükleme hatası kapalı kartın içinde görünmez kalmasın.
    useEffect(() => { if (failed) setExpanded(true) }, [failed])

    // Ad değiştirme ya da silme bitince odak kaybolmasın.
    useEffect(() => {
        if (focus === null) return
        const el = focus === "summary" ? summaryRef.current : renameRefs.current[focus]
        if (el) el.focus()
        setFocus(null)
    }, [focus])

    if (records.length === 0 && !failed) return null

    const needle = normalizeSearch(query)
    const searchable = records.length >= SEARCH_FROM
    const shown = searchable && needle
        ? records.filter(r => normalizeSearch(`${r.name} ${r.semesterName || ""}`).indexOf(needle) !== -1)
        : records

    const stopEditing = () => { setFocus(editing); setEditing(null) }
    const renamed = (id) => (name) => {
        stopEditing()
        onRenamed(id, name)
        reload()
    }
    const closeRemove = () => { setRemoving(null); setRemoveError("") }
    const remove = () => {
        setBusy(true)
        setRemoveError("")
        const { id } = removing
        SavedPackagesService.deleteSavedPackage(id)
            .then(() => {
                setBusy(false)
                setRemoving(null)
                setFocus("summary")
                onDeleted(id)
                reload()
            })
            .catch(err => {
                setBusy(false)
                setRemoving(null)
                setRemoveError(savedErrorText(err))
                reload()
            })
    }

    return (
        <Accordion expanded={expanded} onChange={(e, v) => setExpanded(v)} className={`section-card saved-card ${hueClass(4)}`}>
            <AccordionSummary expandIcon={<ExpandMore/>} ref={summaryRef} id="saved-header"
                              aria-controls="saved-body">
                <Typography variant="h6" component="h2">Kayıtlı paketler</Typography>
            </AccordionSummary>
            <AccordionDetails id="saved-body" className="saved-body">
                {failed && (
                    <Alert severity="warning" role="alert"
                           action={<Button color="inherit" size="small" onClick={reload}>Yeniden dene</Button>}>
                        Kayıtlı paketler alınamadı.
                    </Alert>
                )}
                {openError && <Alert severity="error" role="alert">{openError}</Alert>}
                {removeError && <Alert severity="error" role="alert">{removeError}</Alert>}
                {searchable && (
                    <TextField id="saved-search" label="Kayıt ara" size="small" variant="outlined" value={query}
                               onChange={e => setQuery(e.target.value)}/>
                )}
                {shown.length === 0 && records.length > 0 && (
                    <Typography className="muted">Kayıt bulunamadı.</Typography>
                )}
                {shown.length > 0 && (
                    <TableContainer>
                        <Table size="small" className="saved-table">
                            <TableHead>
                                <TableRow>
                                    <TableCell>Ad</TableCell>
                                    <TableCell>Dönem</TableCell>
                                    <TableCell align="right">Paket</TableCell>
                                    <TableCell align="right">Öğrenci</TableCell>
                                    <TableCell>Son değişiklik</TableCell>
                                    <TableCell>İşlemler</TableCell>
                                </TableRow>
                            </TableHead>
                            <TableBody>
                                {shown.map(r => (
                                    <TableRow key={r.id}>
                                        <TableCell data-label="Ad" className="saved-name">
                                            {editing === r.id
                                                ? <RenameForm record={r} onDone={renamed(r.id)}
                                                              onCancel={stopEditing}/>
                                                : r.name}
                                        </TableCell>
                                        <TableCell data-label="Dönem">{r.semesterName || r.semester}</TableCell>
                                        <TableCell data-label="Paket" align="right">{r.packageCount}</TableCell>
                                        <TableCell data-label="Öğrenci" align="right">{r.studentCount}</TableCell>
                                        <TableCell data-label="Son değişiklik">{changedText(r.updatedAt)}</TableCell>
                                        <TableCell>
                                            <div className="saved-actions">
                                                <Button size="small" variant="outlined" color="primary"
                                                        disabled={openDisabled} aria-label={`Aç: ${r.name}`}
                                                        onClick={() => open(r)}>Aç</Button>
                                                <Button size="small" aria-label={`Adını değiştir: ${r.name}`}
                                                        ref={el => { renameRefs.current[r.id] = el }}
                                                        onClick={() => setEditing(r.id)}>Adını değiştir</Button>
                                                <Button size="small" aria-label={`Sil: ${r.name}`}
                                                        onClick={() => setRemoving(r)}>Sil</Button>
                                            </div>
                                        </TableCell>
                                    </TableRow>
                                ))}
                            </TableBody>
                        </Table>
                    </TableContainer>
                )}
            </AccordionDetails>
            {pending && (
                <Confirm text="Ekrandaki paketler kaydedilmedi. Açarsanız kaybolur." action="Yine de aç"
                         onCancel={cancelOpen} onConfirm={confirmOpen}/>
            )}
            {removing && (
                <Confirm text={`“${removing.name}” kaydı silinsin mi? Bu işlem geri alınamaz.`} action="Sil"
                         busy={busy} onCancel={closeRemove} onConfirm={remove}/>
            )}
        </Accordion>
    )
}

export default SavedPackages
