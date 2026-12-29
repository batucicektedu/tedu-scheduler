import React, { useEffect, useMemo, useRef, useState } from "react";
import {
    Button, Checkbox, CircularProgress, Dialog, DialogActions, DialogContent, DialogTitle, FormControlLabel, Radio,
    RadioGroup, TextField, Typography, useMediaQuery, useTheme,
} from "@material-ui/core";
import { Alert } from "@material-ui/lab";
import { SavedPackagesService } from "../../service";
import { summaryCounts } from "./packagesUtils";
import {
    buildPayload, defaultName, freeName, linkedKeys, packageKey, pickPackages, savedErrorText, selectedCount, toggleSelection,
} from "./savedUtils";

// Açıkken bağlıdır. only: karttan açıldıysa o paketin anahtarı.
// names: kayıtlı adlar; önerilen ad bunlardan biri olmaz.
// onSaved(kayıt, { full }): full, ekrandaki paketlerin hepsi kaydedildiyse.
const SaveDialog = ({ result, inputs, signature, record, only, names, onClose, onSaved }) => {
    const theme = useTheme()
    const phone = useMediaQuery(theme.breakpoints.down("xs"))
    // Karttan açıldığında kaydın üzerine tek paket yazılmasın diye "Yeni kayıt" seçili gelir.
    const [target, setTarget] = useState(record && !only ? "update" : "new")
    const [scope, setScope] = useState(only ? "some" : "all")
    const [selected, setSelected] = useState(() => new Set(only ? linkedKeys(result, only) : []))
    const fresh = useMemo(() => {
        const some = scope === "some" && selected.size > 0
        return freeName(defaultName(some ? pickPackages(result, Array.from(selected)) : result, new Date()), names)
    }, [result, scope, selected, names])
    const [typed, setTyped] = useState(null)      // null: öneri gösterilir
    const [busy, setBusy] = useState(false)
    const [error, setError] = useState("")
    const inputRef = useRef(null)
    const mounted = useRef(true)

    useEffect(() => {
        mounted.current = true
        return () => { mounted.current = false }
    }, [])

    const update = target === "update" && !!record
    const name = typed !== null ? typed : update ? record.name : fresh
    const total = summaryCounts(result).packages
    const count = scope === "all" ? total : selectedCount(result, Array.from(selected))

    const submit = (e) => {
        e.preventDefault()
        if (busy || count === 0) return
        setBusy(true)
        setError("")
        // Hepsi işaretliyse sonuç olduğu gibi saklanır (uyarılar silinmez).
        const saved = count === total ? result : pickPackages(result, Array.from(selected))
        const body = { name, payload: buildPayload(inputs, signature, saved) }
        const request = update
            ? SavedPackagesService.updateSavedPackage(record.id, body)
            : SavedPackagesService.createSavedPackage(body)
        request
            .then(r => {
                if (mounted.current) onSaved({ ...r.data, name: (r.data && r.data.name) || name.trim() },
                    { full: count === total })
            })
            .catch(err => {
                if (!mounted.current) return
                setBusy(false)
                setError(savedErrorText(err))
                if (inputRef.current) inputRef.current.focus()
            })
    }

    return (
        <Dialog open onClose={busy ? undefined : onClose} fullScreen={phone} fullWidth maxWidth="sm"
                className="packages-dialog" aria-labelledby="save-title">
            <form onSubmit={submit} className="save-form">
                <DialogTitle id="save-title">Paketleri kaydet</DialogTitle>
                <DialogContent dividers>
                    {record && (
                        <RadioGroup aria-label="Kayıt biçimi" value={target}
                                    onChange={e => { setTarget(e.target.value); setTyped(null); setError("") }}>
                            <FormControlLabel value="update" control={<Radio color="primary"/>}
                                              label={`“${record.name}” kaydını güncelle`}/>
                            <FormControlLabel value="new" control={<Radio color="primary"/>} label="Yeni kayıt"/>
                        </RadioGroup>
                    )}
                    <TextField id="save-name" label="Kayıt adı" fullWidth size="small" variant="outlined" autoFocus
                               margin="normal" value={name} inputRef={inputRef} inputProps={{ maxLength: 120 }}
                               onChange={e => setTyped(e.target.value)}/>
                    {error && <Alert severity="error" role="alert">{error}</Alert>}
                    <RadioGroup aria-label="Kaydedilecek paketler" value={scope}
                                onChange={e => setScope(e.target.value)}>
                        <FormControlLabel value="all" control={<Radio color="primary"/>}
                                          label={`Bütün paketler (${total})`}/>
                        <FormControlLabel value="some" control={<Radio color="primary"/>} label="Yalnız seçtiklerim"/>
                    </RadioGroup>
                    {scope === "some" && result.groups.filter(g => g.packages.length).map(g => (
                        <fieldset key={g.key} className="save-group">
                            <legend>{g.label}</legend>
                            {g.packages.map(p => {
                                const key = packageKey(g.key, p.no)
                                return (
                                    <div key={key}>
                                        <FormControlLabel
                                            label={`Paket ${p.no} · ${p.studentCount} öğrenci`}
                                            control={<Checkbox color="primary" checked={selected.has(key)}
                                                               onChange={e => setSelected(toggleSelection(
                                                                   result, selected, key, e.target.checked))}/>}/>
                                        {p.shared && (
                                            <Typography variant="body2" className="muted">
                                                {`Ortak paket ${p.shared.no} birlikte kaydedilir.`}
                                            </Typography>
                                        )}
                                    </div>
                                )
                            })}
                        </fieldset>
                    ))}
                    {count === 0 && <Typography variant="body2" role="status">En az bir paket seçin.</Typography>}
                </DialogContent>
                <DialogActions>
                    <Button onClick={onClose} disabled={busy}>Vazgeç</Button>
                    <Button type="submit" variant="contained" color="primary" disabled={busy || count === 0}
                            startIcon={busy ? <CircularProgress size={16} color="inherit"/> : null}>
                        Kaydet
                    </Button>
                </DialogActions>
            </form>
        </Dialog>
    )
}

export default SaveDialog
