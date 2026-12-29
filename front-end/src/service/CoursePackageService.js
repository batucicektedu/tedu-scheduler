import api from "./index";

// Dönemde açılan dersler (şube sayısıyla).
// semester: "yıl-kod", örn. "2026-001".
export const getPackageCourses = (semester) => {
    return api.get("/course-packages/courses", { params: { semester } })
}

export const generatePackages = (body) => {
    return api.post("/course-packages/generate", body)
}

// body: { semester, groupKey, packageNo, result }
export const getAlternatives = (body) => {
    return api.post("/course-packages/alternatives", body)
}

// result: generate yanıtı, ekranda gösterildiği gibi.
export const exportPackages = (result) => {
    return api.post("/course-packages/export", result, { responseType: "blob" })
}
