package com.teduscheduler.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.Map;

/** Paket üretme isteği. Eksik alanlar null kalsın diye sayılar sarmalayıcı tipte. */
@JsonIgnoreProperties(ignoreUnknown = true)
public class CoursePackageRequest {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Group {
        private String key;
        private String label;
        private Integer studentCount;
        private Integer packageCount;
        private List<String> courseCodes;

        public String getKey() { return key; }
        public void setKey(String key) { this.key = key; }
        public String getLabel() { return label; }
        public void setLabel(String label) { this.label = label; }
        public Integer getStudentCount() { return studentCount; }
        public void setStudentCount(Integer studentCount) { this.studentCount = studentCount; }
        public Integer getPackageCount() { return packageCount; }
        public void setPackageCount(Integer packageCount) { this.packageCount = packageCount; }
        public List<String> getCourseCodes() { return courseCodes; }
        public void setCourseCodes(List<String> courseCodes) { this.courseCodes = courseCodes; }
    }

    private String semester; // "yıl-kod", örn. 2026-001
    private Integer maxConsecutiveHours;
    private List<Group> groups;
    private Map<String, Integer> sectionCaps;
    private CoursePackageTimeWindow timeWindow;
    private Boolean mergeSmall;
    private Integer packageSize;
    private Boolean useCapacities;
    private Integer maxGapHours; // bir günde iki ders arası en çok bekleme
    private Integer maxIdleHours; // haftalık toplam boşluk

    public Integer getMaxGapHours() { return maxGapHours; }
    public void setMaxGapHours(Integer maxGapHours) { this.maxGapHours = maxGapHours; }
    public Integer getMaxIdleHours() { return maxIdleHours; }
    public void setMaxIdleHours(Integer maxIdleHours) { this.maxIdleHours = maxIdleHours; }

    public Boolean getUseCapacities() { return useCapacities; }
    public void setUseCapacities(Boolean useCapacities) { this.useCapacities = useCapacities; }
    public String getSemester() { return semester; }
    public void setSemester(String semester) { this.semester = semester; }
    public Integer getMaxConsecutiveHours() { return maxConsecutiveHours; }
    public void setMaxConsecutiveHours(Integer maxConsecutiveHours) { this.maxConsecutiveHours = maxConsecutiveHours; }
    public List<Group> getGroups() { return groups; }
    public void setGroups(List<Group> groups) { this.groups = groups; }
    public Map<String, Integer> getSectionCaps() { return sectionCaps; }
    public void setSectionCaps(Map<String, Integer> sectionCaps) { this.sectionCaps = sectionCaps; }
    public CoursePackageTimeWindow getTimeWindow() { return timeWindow; }
    public void setTimeWindow(CoursePackageTimeWindow timeWindow) { this.timeWindow = timeWindow; }
    public Boolean getMergeSmall() { return mergeSmall; }
    public void setMergeSmall(Boolean mergeSmall) { this.mergeSmall = mergeSmall; }
    public Integer getPackageSize() { return packageSize; }
    public void setPackageSize(Integer packageSize) { this.packageSize = packageSize; }
}
