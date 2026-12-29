import React from "react";
import { fireEvent, render, screen } from "@testing-library/react";
import PackageResults from "./PackageResults";
import { CoursePackageService } from "../../service";

jest.mock("../../service", () => ({ CoursePackageService: { getAlternatives: jest.fn() } }))

const pack = (sectionCode, start) => ({
    no: 2, studentCount: 10, dayCount: 1, idleHours: 0, longestRun: 2, sameAs: null, longRuns: [], shared: null,
    sections: [{
        courseCode: "ENG 101", courseName: "English", sectionCode,
        hours: [{ day: "Tu", start, end: start + 2 }], rooms: [], instructors: [],
    }],
})
const before = pack("ENG 101_03", 9)
const after = pack("ENG 101_14", 11)
const result = {
    groups: [{ key: "a", label: "CMPE", status: "OK", studentCount: 10, packages: [before] }],
    sectionUsage: [],
}
const scenario = {
    no: 1, type: "SOLO", courseCodes: ["ENG 101"], sectionUsage: [],
    changes: [{
        groupKey: "a", label: "CMPE", packageNo: 2, target: true, changedCourses: ["ENG 101"], before, after,
    }],
}

test("alternatif diyaloğu öneriyi takvimlerle gösterir ve uygular", async () => {
    window.HTMLElement.prototype.scrollIntoView = () => {}
    CoursePackageService.getAlternatives.mockResolvedValue({ data: { scenarios: [scenario] } })
    const apply = jest.fn()
    render(<PackageResults result={result} runId={1} semester="2026-001" stale={false} caps={{}}
                           appliedCount={0} onApply={apply}/>)

    fireEvent.click(screen.getByRole("button", { name: "Alternatif öner: CMPE, paket 2" }))
    expect(await screen.findByText("Öneri 1 · ENG 101 · yalnız bu paket değişir")).toBeInTheDocument()
    expect(CoursePackageService.getAlternatives)
        .toHaveBeenCalledWith({ semester: "2026-001", groupKey: "a", packageNo: 2, result })
    expect(document.querySelectorAll(".packages-dialog div.week-block.leaving")).toHaveLength(1)
    expect(document.querySelectorAll(".packages-dialog div.week-block.arriving")).toHaveLength(1)

    fireEvent.click(screen.getByRole("button", { name: "Bu öneriyi uygula: öneri 1" }))
    expect(apply).toHaveBeenCalledWith(scenario)
})
