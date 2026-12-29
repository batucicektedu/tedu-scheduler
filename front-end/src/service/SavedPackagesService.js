import api from "./index";

// Kayıtlı paketler. Liste payload taşımaz; tek kayıt taşır.
export const getSavedPackages = () => {
    return api.get("/saved-packages")
}

export const getSavedPackage = (id) => {
    return api.get(`/saved-packages/${id}`)
}

// body: { name, payload }
export const createSavedPackage = (body) => {
    return api.post("/saved-packages", body)
}

// body: { name?, payload? }
export const updateSavedPackage = (id, body) => {
    return api.put(`/saved-packages/${id}`, body)
}

export const deleteSavedPackage = (id) => {
    return api.delete(`/saved-packages/${id}`)
}
