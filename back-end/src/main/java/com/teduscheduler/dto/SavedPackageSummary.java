package com.teduscheduler.dto;

import java.time.LocalDateTime;

/** Kayıtlı paket listesi satırı. */
public class SavedPackageSummary {

    private final Long id;
    private final String name;
    private final String semester;
    private final String semesterName;
    private final int packageCount;
    private final int studentCount;
    private final String createdAt; // ISO
    private final String updatedAt;

    public SavedPackageSummary(Long id, String name, String semester, String semesterName, int packageCount,
                               int studentCount, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.name = name;
        this.semester = semester;
        this.semesterName = semesterName;
        this.packageCount = packageCount;
        this.studentCount = studentCount;
        this.createdAt = createdAt == null ? null : createdAt.toString();
        this.updatedAt = updatedAt == null ? null : updatedAt.toString();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getSemester() { return semester; }
    public String getSemesterName() { return semesterName; }
    public int getPackageCount() { return packageCount; }
    public int getStudentCount() { return studentCount; }
    public String getCreatedAt() { return createdAt; }
    public String getUpdatedAt() { return updatedAt; }
}
