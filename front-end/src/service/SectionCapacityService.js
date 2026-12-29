import api from "./index";

// Dönemin kayıtlı şube kapasiteleri: { count, fileName, updatedAt }.
export const getSectionCapacities = (semester) => {
    return api.get("/section-capacities", { params: { semester } })
}

// "Açılan Dersler" dosyasını yükler. dryRun=true ise yalnız denetler, hiçbir şey kaydetmez.
export const importSectionCapacities = (key, semester, file, dryRun, cancelToken) => {
    const form = new FormData()
    form.append("key", key)
    form.append("semester", semester)
    form.append("file", file)
    form.append("dryRun", dryRun ? "true" : "false")
    return api.post("/section-capacities/import", form, {
        headers: { "Content-Type": "multipart/form-data" },
        cancelToken,
    })
}
