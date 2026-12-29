package com.teduscheduler.dto;

import com.fasterxml.jackson.annotation.JsonRawValue;

import java.time.LocalDateTime;

/** Tek kayıt: özet ve saklanan JSON, olduğu gibi. */
public class SavedPackageDetail extends SavedPackageSummary {

    private final String payload;

    public SavedPackageDetail(Long id, String name, String semester, String semesterName, int packageCount,
                              int studentCount, LocalDateTime createdAt, LocalDateTime updatedAt, String payload) {
        super(id, name, semester, semesterName, packageCount, studentCount, createdAt, updatedAt);
        this.payload = payload;
    }

    @JsonRawValue
    public String getPayload() { return payload; }
}
