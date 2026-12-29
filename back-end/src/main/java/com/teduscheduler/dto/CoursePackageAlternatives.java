package com.teduscheduler.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.ArrayList;
import java.util.List;

/** Alternatif önerileri. */
@JsonIgnoreProperties(ignoreUnknown = true)
public class CoursePackageAlternatives {

    /** Programı değişen bir paket. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Change {
        private String groupKey;
        private String label;
        private int packageNo;
        private boolean target;
        private List<String> changedCourses = new ArrayList<>();
        private CoursePackageResponse.Pack before;
        private CoursePackageResponse.Pack after;

        public String getGroupKey() { return groupKey; }
        public void setGroupKey(String groupKey) { this.groupKey = groupKey; }
        public String getLabel() { return label; }
        public void setLabel(String label) { this.label = label; }
        public int getPackageNo() { return packageNo; }
        public void setPackageNo(int packageNo) { this.packageNo = packageNo; }
        public boolean isTarget() { return target; }
        public void setTarget(boolean target) { this.target = target; }
        public List<String> getChangedCourses() { return changedCourses; }
        public void setChangedCourses(List<String> changedCourses) { this.changedCourses = changedCourses; }
        public CoursePackageResponse.Pack getBefore() { return before; }
        public void setBefore(CoursePackageResponse.Pack before) { this.before = before; }
        public CoursePackageResponse.Pack getAfter() { return after; }
        public void setAfter(CoursePackageResponse.Pack after) { this.after = after; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Scenario {
        private int no;
        private String type; // SWAP | SOLO
        private List<String> courseCodes = new ArrayList<>();
        private List<String> extraCourses = new ArrayList<>(); // takasa eklenen tek ders
        private String extraIn; // null | TARGET | OTHER
        private List<CoursePackageResponse.CourseUsage> sectionUsage = new ArrayList<>();
        private List<Change> changes = new ArrayList<>();

        public int getNo() { return no; }
        public void setNo(int no) { this.no = no; }
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public List<String> getCourseCodes() { return courseCodes; }
        public void setCourseCodes(List<String> courseCodes) { this.courseCodes = courseCodes; }
        public List<String> getExtraCourses() { return extraCourses; }
        public void setExtraCourses(List<String> extraCourses) { this.extraCourses = extraCourses; }
        public String getExtraIn() { return extraIn; }
        public void setExtraIn(String extraIn) { this.extraIn = extraIn; }
        public List<CoursePackageResponse.CourseUsage> getSectionUsage() { return sectionUsage; }
        public void setSectionUsage(List<CoursePackageResponse.CourseUsage> sectionUsage) {
            this.sectionUsage = sectionUsage;
        }
        public List<Change> getChanges() { return changes; }
        public void setChanges(List<Change> changes) { this.changes = changes; }
    }

    private String groupKey;
    private int packageNo;
    private List<Scenario> scenarios = new ArrayList<>();

    public String getGroupKey() { return groupKey; }
    public void setGroupKey(String groupKey) { this.groupKey = groupKey; }
    public int getPackageNo() { return packageNo; }
    public void setPackageNo(int packageNo) { this.packageNo = packageNo; }
    public List<Scenario> getScenarios() { return scenarios; }
    public void setScenarios(List<Scenario> scenarios) { this.scenarios = scenarios; }
}
