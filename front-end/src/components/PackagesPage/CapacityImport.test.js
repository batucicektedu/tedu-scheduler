import React from "react";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import CapacityImport from "./CapacityImport";
import { SectionCapacityService } from "../../service";

jest.mock("../../service", () => ({ SectionCapacityService: { importSectionCapacities: jest.fn() } }))

const data = {
    matched: 3, created: 1, updated: 1, unchanged: 1,
    unknown: ["XYZ 100_01"], missing: [], skipped: [], duplicates: [],
}

const choose = (name) => {
    const file = new File(["x"], name)
    fireEvent.change(document.querySelector("input[type=file]"), { target: { files: [file] } })
    return file
}
const typeKey = () =>
    fireEvent.change(screen.getByLabelText("Yönetici Anahtarı"), { target: { value: "test-key" } })

test("kontrol, kaydet ve kayıt bildirimi", async () => {
    SectionCapacityService.importSectionCapacities.mockResolvedValue({ data })
    const saved = jest.fn()
    render(<CapacityImport semester="2026-001" onClose={() => {}} onSaved={saved}/>)
    typeKey()
    const file = choose("Acilan.xls")

    fireEvent.click(screen.getByRole("button", { name: "Kontrol Et" }))
    expect(await screen.findByText("Kontrol tamamlandı, henüz kaydedilmedi.")).toBeInTheDocument()
    expect(screen.getByText("Eşleşen şube: 3")).toBeInTheDocument()
    expect(screen.getByText("XYZ 100_01")).toBeInTheDocument()
    expect(saved).not.toHaveBeenCalled()
    expect(SectionCapacityService.importSectionCapacities.mock.calls[0].slice(0, 4))
        .toEqual(["test-key", "2026-001", file, true])

    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }))
    await waitFor(() => expect(saved).toHaveBeenCalledTimes(1))
    expect(SectionCapacityService.importSectionCapacities.mock.calls[1].slice(0, 4))
        .toEqual(["test-key", "2026-001", file, false])
    expect(screen.getByText("Şube kapasiteleri kaydedildi: 1 yeni, 1 değişen, 1 aynı.")).toBeInTheDocument()
})

test("hata yazıları: dosya türü ve sunucunun iletisi", async () => {
    SectionCapacityService.importSectionCapacities.mockReset()
    SectionCapacityService.importSectionCapacities.mockRejectedValue({
        response: { status: 400, data: "Dosyada şube sütunu (SECTION) bulunamadı." },
    })
    render(<CapacityImport semester="2026-001" onClose={() => {}} onSaved={() => {}}/>)
    typeKey()

    choose("liste.csv")
    expect(screen.getByRole("alert")).toHaveTextContent("Yalnız .xlsx ya da .xls dosyası seçilebilir: liste.csv")
    expect(screen.getByRole("button", { name: "Kontrol Et" })).toBeDisabled()

    choose("liste.xlsx")
    fireEvent.click(screen.getByRole("button", { name: "Kontrol Et" }))
    expect(await screen.findByText("Dosyada şube sütunu (SECTION) bulunamadı. Hiçbir şey kaydedilmedi."))
        .toBeInTheDocument()
    expect(screen.getByRole("button", { name: "Kaydet" })).toBeDisabled()
})
