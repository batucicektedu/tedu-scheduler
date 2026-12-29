import React from "react";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import PackagesPage from "./PackagesPage";
import SaveDialog from "./SaveDialog";
import { STORAGE_KEY } from "./packagesUtils";
import {
    CoursePackageService, CoursePlanService, SavedPackagesService, SectionCapacityService, SemesterService,
} from "../../service";

jest.mock("../../service", () => ({
    SemesterService: { getAllSemesters: jest.fn() },
    CoursePlanService: { getCoursePlans: jest.fn(), getCoursePlan: jest.fn() },
    CoursePackageService: { getPackageCourses: jest.fn(), generatePackages: jest.fn() },
    SectionCapacityService: { getSectionCapacities: jest.fn() },
    SavedPackagesService: {
        getSavedPackages: jest.fn(), getSavedPackage: jest.fn(), createSavedPackage: jest.fn(),
        updateSavedPackage: jest.fn(), deleteSavedPackage: jest.fn(),
    },
}))

const result = {
    maxConsecutiveHours: 3,
    groups: [{
        key: "7-1", label: "Bilgisayar (CMPE) · 1. yarıyıl", status: "OK", studentCount: 30, packageCount: 2,
        packages: [1, 2].map(no => ({
            no, studentCount: 15, dayCount: 1, idleHours: 0, longestRun: 1, sameAs: null, longRuns: [],
            shared: null, sections: [],
        })),
    }],
    sectionUsage: [],
}
const inputs = {
    semesterKey: "2026-001", limit: "5", groupSize: "25", caps: {}, mergeSmall: false, useCapacities: true,
    maxGap: "2", maxIdle: "",
    rows: [{ planId: 7, term: 1, students: "30", packageCount: "", added: [], removed: [], swapped: [] }],
}
const record = {
    id: 4, name: "Deneme kaydı", semester: "2026-001", semesterName: "Güz", packageCount: 2, studentCount: 30,
    updatedAt: "2026-12-29T10:00:00",
}
const ok = (data) => Promise.resolve({ data })
jest.setTimeout(30000)

beforeEach(() => {
    window.HTMLElement.prototype.scrollIntoView = () => {}
    window.localStorage.clear()
    SemesterService.getAllSemesters.mockImplementation(() => ok([{ year: "2026", code: "001", semesterName: "Güz" }]))
    CoursePlanService.getCoursePlans.mockImplementation(
        () => ok([{ id: 7, programName: "Bilgisayar", programCode: "CMPE", kind: "UNDERGRADUATE" }]))
    CoursePlanService.getCoursePlan.mockImplementation(
        () => ok({ semesters: [{ semester: 1, items: [{ itemType: "COURSE", code: "CMPE 113" }] }] }))
    CoursePackageService.getPackageCourses.mockImplementation(
        () => ok([{ code: "CMPE 113", name: "Programming", sectionCount: 2 }]))
    CoursePackageService.generatePackages.mockImplementation(() => ok(result))
    SectionCapacityService.getSectionCapacities.mockImplementation(() => ok({ count: 0 }))
    SavedPackagesService.getSavedPackages.mockImplementation(() => ok([record]))
    SavedPackagesService.getSavedPackage.mockImplementation(
        () => ok({ ...record, payload: { version: 1, inputs, signature: "eski", result } }))
})

const openPage = async () => {
    render(<MemoryRouter><PackagesPage/></MemoryRouter>)
    fireEvent.click(await screen.findByRole("button", { name: "Kayıtlı paketler" }))
}
const openButton = async () => {
    const button = await screen.findByRole("button", { name: "Aç: Deneme kaydı" })
    await waitFor(() => expect(button).not.toBeDisabled())
    return button
}

test("kayıt açılınca girdiler ve sonuç geri gelir", async () => {
    await openPage()
    fireEvent.click(await openButton())
    expect(await screen.findByText("Kayıttan: Deneme kaydı")).toBeInTheDocument()
    expect(screen.getByDisplayValue("5")).toBeInTheDocument()
    expect(screen.getByLabelText("Üst üste boşluk en fazla")).toHaveValue(2)
    expect(screen.getByDisplayValue("30")).toBeInTheDocument()
    expect(screen.queryByText("Ekrandaki paketler kaydedilmedi. Açarsanız kaybolur.")).toBeNull()
})

test("kaydedilmemiş sonuç varken açmadan önce sorulur", async () => {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(inputs))
    await openPage()
    const generate = screen.getByRole("button", { name: "Paketleri üret" })
    await waitFor(() => expect(generate).not.toBeDisabled())
    fireEvent.click(generate)
    await screen.findByText("2 paket")

    fireEvent.click(await openButton())
    expect(screen.getByText("Ekrandaki paketler kaydedilmedi. Açarsanız kaybolur.")).toBeInTheDocument()
    expect(SavedPackagesService.getSavedPackage).not.toHaveBeenCalled()
    fireEvent.click(screen.getByRole("button", { name: "Yine de aç" }))
    expect(await screen.findByText("Kayıttan: Deneme kaydı")).toBeInTheDocument()
})

test("silmeden önce kaydın adıyla onay istenir", async () => {
    SavedPackagesService.deleteSavedPackage.mockResolvedValue({})
    await openPage()
    fireEvent.click(await screen.findByRole("button", { name: "Sil: Deneme kaydı" }))
    expect(screen.getByText("“Deneme kaydı” kaydı silinsin mi? Bu işlem geri alınamaz.")).toBeInTheDocument()
    expect(SavedPackagesService.deleteSavedPackage).not.toHaveBeenCalled()
    SavedPackagesService.getSavedPackages.mockImplementation(() => ok([]))
    fireEvent.click(screen.getByRole("button", { name: "Sil" }))
    await waitFor(() => expect(screen.queryByText("Kayıtlı paketler")).toBeNull())
    expect(SavedPackagesService.deleteSavedPackage).toHaveBeenCalledWith(4)
})

test("ad değiştirme: Escape vazgeçer, Enter kaydeder", async () => {
    SavedPackagesService.updateSavedPackage.mockResolvedValue({ data: { ...record, name: "Yeni" } })
    await openPage()
    const rename = await screen.findByRole("button", { name: "Adını değiştir: Deneme kaydı" })
    fireEvent.click(rename)
    fireEvent.keyDown(screen.getByLabelText("Yeni ad"), { key: "Escape" })
    expect(screen.queryByLabelText("Yeni ad")).toBeNull()
    expect(screen.getByRole("button", { name: "Adını değiştir: Deneme kaydı" })).toHaveFocus()

    fireEvent.click(screen.getByRole("button", { name: "Adını değiştir: Deneme kaydı" }))
    fireEvent.change(screen.getByLabelText("Yeni ad"), { target: { value: "Yeni" } })
    fireEvent.submit(screen.getByLabelText("Yeni ad").closest("form"))
    await waitFor(() => expect(screen.queryByLabelText("Yeni ad")).toBeNull())
    expect(SavedPackagesService.updateSavedPackage).toHaveBeenCalledWith(4, { name: "Yeni" })
})

test("kaydetme: 409 iletisi alanı odakta bırakır, seçilen paket kaydedilir", async () => {
    const message = "Bu adla bir kayıt var. Başka bir ad yazın."
    SavedPackagesService.createSavedPackage.mockReset()
    SavedPackagesService.createSavedPackage
        .mockRejectedValueOnce({ response: { status: 409, data: message } })
        .mockResolvedValue({ data: { id: 9, name: "İkinci" } })
    const saved = jest.fn()
    render(<SaveDialog result={result} inputs={inputs} signature="imza" record={null} only="7-1|2"
                       onClose={() => {}} onSaved={saved}/>)
    expect(screen.getByRole("radio", { name: "Yalnız seçtiklerim" })).toBeChecked()
    expect(screen.getByRole("checkbox", { name: "Paket 2 · 15 öğrenci" })).toBeChecked()
    expect(screen.getByRole("checkbox", { name: "Paket 1 · 15 öğrenci" })).not.toBeChecked()
    const name = screen.getByLabelText("Kayıt adı")
    expect(name.value).toMatch(/^CMPE 1\. yarıyıl Paket 2 · \d{2}\.\d{2}\.\d{4}$/)

    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }))
    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(name).toHaveFocus()

    fireEvent.change(name, { target: { value: "İkinci" } })
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }))
    await waitFor(() => expect(saved).toHaveBeenCalledWith({ id: 9, name: "İkinci" }, { full: false }))
    const { payload } = SavedPackagesService.createSavedPackage.mock.calls[1][0]
    expect(payload).toMatchObject({ version: 1, signature: "imza", inputs })
    expect(payload.result.groups[0].packages.map(p => p.no)).toEqual([2])
})

test("kayıttan gelen sonuç güncellenebilir", async () => {
    SavedPackagesService.updateSavedPackage.mockReset()
    SavedPackagesService.updateSavedPackage.mockResolvedValue({ data: record })
    const saved = jest.fn()
    render(<SaveDialog result={result} inputs={inputs} signature="imza" record={{ id: 4, name: "Deneme kaydı" }}
                       only={null} onClose={() => {}} onSaved={saved}/>)
    expect(screen.getByRole("radio", { name: "“Deneme kaydı” kaydını güncelle" })).toBeChecked()
    expect(screen.getByRole("radio", { name: "Bütün paketler (2)" })).toBeChecked()
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }))
    await waitFor(() => expect(saved).toHaveBeenCalledWith(record, { full: true }))
    expect(SavedPackagesService.updateSavedPackage.mock.calls[0][0]).toBe(4)
})

test("liste alınamazsa kart açık gelir", async () => {
    SavedPackagesService.getSavedPackages.mockImplementation(() => Promise.reject(new Error("x")))
    render(<MemoryRouter><PackagesPage/></MemoryRouter>)
    expect(await screen.findByText("Kayıtlı paketler alınamadı.")).toBeVisible()
})
