import { useCallback, useEffect, useRef, useState } from "react";
import { SavedPackagesService } from "../../service";
import { payloadProblem, savedErrorText } from "./savedUtils";

// Kayıt listesi ve bir kaydı açma akışı.
// unsaved(): ekrandaki sonuç kaybolacaksa true. onOpen(kayıt): kaydı sayfaya yükler.
const useSavedPackages = ({ unsaved, onOpen }) => {
    const [list, setList] = useState({ records: [], failed: false })
    const [pending, setPending] = useState(null)      // onay bekleyen kayıt
    const [openError, setOpenError] = useState("")
    const listRun = useRef(0)
    const openRun = useRef(0)
    const latest = useRef({ unsaved, onOpen })
    latest.current = { unsaved, onOpen }

    // Yeniden okurken eski liste ekranda kalır.
    const reload = useCallback(() => {
        const mine = ++listRun.current
        SavedPackagesService.getSavedPackages()
            .then(r => {
                if (mine === listRun.current) {
                    setList({ records: Array.isArray(r.data) ? r.data : [], failed: false })
                }
            })
            .catch(() => { if (mine === listRun.current) setList(l => ({ ...l, failed: true })) })
    }, [])

    useEffect(() => {
        reload()
        return () => { listRun.current++; openRun.current++ }
    }, [reload])

    const load = useCallback((record) => {
        const mine = ++openRun.current
        setOpenError("")
        SavedPackagesService.getSavedPackage(record.id)
            .then(r => {
                if (mine !== openRun.current) return
                const problem = payloadProblem(r.data && r.data.payload)
                if (problem) setOpenError(problem)
                else latest.current.onOpen(r.data)
            })
            .catch(err => {
                if (mine !== openRun.current) return
                setOpenError(savedErrorText(err))
                reload()
            })
    }, [reload])

    const open = useCallback((record) => {
        if (latest.current.unsaved()) setPending(record)
        else load(record)
    }, [load])
    const confirmOpen = () => { setPending(null); load(pending) }
    const cancelOpen = useCallback(() => setPending(null), [])

    return { ...list, reload, open, openError, pending, confirmOpen, cancelOpen }
}

export default useSavedPackages
