import React from "react";
import { render, screen } from "@testing-library/react";
import PackageResults from "./PackageResults";

jest.mock("../../service", () => ({ CoursePackageService: {} }))

const result = {
    maxGapHours: 2,
    groups: [{
        key: "a", label: "CMPE", status: "OK", studentCount: 10,
        packages: [{
            no: 1, studentCount: 10, dayCount: 2, idleHours: 4, longestRun: 2, longestGap: 4, sameAs: null,
            longRuns: [], shared: null, sections: [],
        }],
    }],
    sectionUsage: [],
}

test("boşluk sınırını aşan paket kartta ve uyarıda yazılır", () => {
    window.HTMLElement.prototype.scrollIntoView = () => {}
    render(<PackageResults result={result} runId={1} semester="2026-001" stale={false} caps={{}} appliedCount={0}/>)
    expect(screen.getByText("sınır 2")).toBeInTheDocument()
    expect(screen.getByText(/en uzun boşluk 4 saat/)).toBeInTheDocument()
    expect(screen.getByText("Boşluk sınırı 1 pakette tutturulamadı: Paket 1 (en uzun 4 saat). "
        + "Bu derslerle daha iyisi bulunamadı.")).toBeInTheDocument()
})
