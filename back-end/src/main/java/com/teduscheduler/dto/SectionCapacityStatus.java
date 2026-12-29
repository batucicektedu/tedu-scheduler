package com.teduscheduler.dto;

public class SectionCapacityStatus {

    private final int count;
    private final String fileName;
    private final String updatedAt; // ISO; kayıt yoksa null

    public SectionCapacityStatus(int count, String fileName, String updatedAt) {
        this.count = count;
        this.fileName = fileName;
        this.updatedAt = updatedAt;
    }

    public int getCount() { return count; }
    public String getFileName() { return fileName; }
    public String getUpdatedAt() { return updatedAt; }
}
