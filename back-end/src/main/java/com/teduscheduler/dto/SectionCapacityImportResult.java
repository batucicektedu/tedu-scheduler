package com.teduscheduler.dto;

import java.util.ArrayList;
import java.util.List;

/** Kapasite içe aktarma özeti; listeler eksiksiz ve sıralı. */
public class SectionCapacityImportResult {

    public static class Skipped {
        private final String section;
        private final String value;
        private final String reason;

        public Skipped(String section, String value, String reason) {
            this.section = section;
            this.value = value;
            this.reason = reason;
        }

        public String getSection() { return section; }
        public String getValue() { return value; }
        public String getReason() { return reason; }
    }

    public static class Duplicate {
        private final String section;
        private final List<Integer> values;
        private final int used;

        public Duplicate(String section, List<Integer> values, int used) {
            this.section = section;
            this.values = values;
            this.used = used;
        }

        public String getSection() { return section; }
        public List<Integer> getValues() { return values; }
        public int getUsed() { return used; }
    }

    private boolean dryRun;
    private String fileName;
    private int read; // şubesi yazılı satır
    private int matched;
    private int created;
    private int updated;
    private int unchanged;
    private List<String> unknown = new ArrayList<>();
    private List<String> missing = new ArrayList<>();
    private List<Skipped> skipped = new ArrayList<>();
    private List<Duplicate> duplicates = new ArrayList<>();

    public boolean isDryRun() { return dryRun; }
    public void setDryRun(boolean dryRun) { this.dryRun = dryRun; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public int getRead() { return read; }
    public void setRead(int read) { this.read = read; }
    public int getMatched() { return matched; }
    public void setMatched(int matched) { this.matched = matched; }
    public int getCreated() { return created; }
    public void setCreated(int created) { this.created = created; }
    public int getUpdated() { return updated; }
    public void setUpdated(int updated) { this.updated = updated; }
    public int getUnchanged() { return unchanged; }
    public void setUnchanged(int unchanged) { this.unchanged = unchanged; }
    public List<String> getUnknown() { return unknown; }
    public void setUnknown(List<String> unknown) { this.unknown = unknown; }
    public List<String> getMissing() { return missing; }
    public void setMissing(List<String> missing) { this.missing = missing; }
    public List<Skipped> getSkipped() { return skipped; }
    public void setSkipped(List<Skipped> skipped) { this.skipped = skipped; }
    public List<Duplicate> getDuplicates() { return duplicates; }
    public void setDuplicates(List<Duplicate> duplicates) { this.duplicates = duplicates; }
}
