package com.teduscheduler.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.ArrayList;
import java.util.List;

/** Üretim sonucu; dışa aktarma isteği de aynı gövdeyi geri gönderir. */
@JsonIgnoreProperties(ignoreUnknown = true)
public class CoursePackageResponse {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Hour {
        private String day;
        private int start;
        private int end; // hariç

        public Hour() { }

        public Hour(String day, int start, int end) {
            this.day = day;
            this.start = start;
            this.end = end;
        }

        public String getDay() { return day; }
        public void setDay(String day) { this.day = day; }
        public int getStart() { return start; }
        public void setStart(int start) { this.start = start; }
        public int getEnd() { return end; }
        public void setEnd(int end) { this.end = end; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class LongRun {
        private String day;
        private int start;
        private int end;
        private List<String> courseCodes = new ArrayList<>();
        private boolean singleBlock;

        public String getDay() { return day; }
        public void setDay(String day) { this.day = day; }
        public int getStart() { return start; }
        public void setStart(int start) { this.start = start; }
        public int getEnd() { return end; }
        public void setEnd(int end) { this.end = end; }
        public List<String> getCourseCodes() { return courseCodes; }
        public void setCourseCodes(List<String> courseCodes) { this.courseCodes = courseCodes; }
        public boolean isSingleBlock() { return singleBlock; }
        public void setSingleBlock(boolean singleBlock) { this.singleBlock = singleBlock; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Section {
        private String courseCode;
        private String courseName;
        private String sectionCode;
        private List<Hour> hours = new ArrayList<>();
        private List<String> rooms = new ArrayList<>();
        private List<String> instructors = new ArrayList<>();

        public String getCourseCode() { return courseCode; }
        public void setCourseCode(String courseCode) { this.courseCode = courseCode; }
        public String getCourseName() { return courseName; }
        public void setCourseName(String courseName) { this.courseName = courseName; }
        public String getSectionCode() { return sectionCode; }
        public void setSectionCode(String sectionCode) { this.sectionCode = sectionCode; }
        public List<Hour> getHours() { return hours; }
        public void setHours(List<Hour> hours) { this.hours = hours; }
        public List<String> getRooms() { return rooms; }
        public void setRooms(List<String> rooms) { this.rooms = rooms; }
        public List<String> getInstructors() { return instructors; }
        public void setInstructors(List<String> instructors) { this.instructors = instructors; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Pack {
        private int no;
        private int studentCount;
        private int dayCount;
        private int idleHours;
        private int longestRun;
        private Integer sameAs;
        private List<LongRun> longRuns = new ArrayList<>();
        private List<Section> sections = new ArrayList<>();

        public int getNo() { return no; }
        public void setNo(int no) { this.no = no; }
        public int getStudentCount() { return studentCount; }
        public void setStudentCount(int studentCount) { this.studentCount = studentCount; }
        public int getDayCount() { return dayCount; }
        public void setDayCount(int dayCount) { this.dayCount = dayCount; }
        public int getIdleHours() { return idleHours; }
        public void setIdleHours(int idleHours) { this.idleHours = idleHours; }
        public int getLongestRun() { return longestRun; }
        public void setLongestRun(int longestRun) { this.longestRun = longestRun; }
        public Integer getSameAs() { return sameAs; }
        public void setSameAs(Integer sameAs) { this.sameAs = sameAs; }
        public List<LongRun> getLongRuns() { return longRuns; }
        public void setLongRuns(List<LongRun> longRuns) { this.longRuns = longRuns; }
        public List<Section> getSections() { return sections; }
        public void setSections(List<Section> sections) { this.sections = sections; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Group {
        private String key;
        private String label;
        private int studentCount;
        private int packageCount;
        private String status;
        private int appliedLimit;
        private List<String> messages = new ArrayList<>();
        private int unplacedPackages;
        private int unplacedStudents;
        private List<Pack> packages = new ArrayList<>();

        public String getKey() { return key; }
        public void setKey(String key) { this.key = key; }
        public String getLabel() { return label; }
        public void setLabel(String label) { this.label = label; }
        public int getStudentCount() { return studentCount; }
        public void setStudentCount(int studentCount) { this.studentCount = studentCount; }
        public int getPackageCount() { return packageCount; }
        public void setPackageCount(int packageCount) { this.packageCount = packageCount; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public int getAppliedLimit() { return appliedLimit; }
        public void setAppliedLimit(int appliedLimit) { this.appliedLimit = appliedLimit; }
        public List<String> getMessages() { return messages; }
        public void setMessages(List<String> messages) { this.messages = messages; }
        public int getUnplacedPackages() { return unplacedPackages; }
        public void setUnplacedPackages(int unplacedPackages) { this.unplacedPackages = unplacedPackages; }
        public int getUnplacedStudents() { return unplacedStudents; }
        public void setUnplacedStudents(int unplacedStudents) { this.unplacedStudents = unplacedStudents; }
        public List<Pack> getPackages() { return packages; }
        public void setPackages(List<Pack> packages) { this.packages = packages; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SectionLoad {
        private String sectionCode;
        private int packages;
        private int students;

        public String getSectionCode() { return sectionCode; }
        public void setSectionCode(String sectionCode) { this.sectionCode = sectionCode; }
        public int getPackages() { return packages; }
        public void setPackages(int packages) { this.packages = packages; }
        public int getStudents() { return students; }
        public void setStudents(int students) { this.students = students; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CourseUsage {
        private String courseCode;
        private String courseName;
        private Integer cap;
        private int totalStudents;
        private List<SectionLoad> sections = new ArrayList<>();

        public String getCourseCode() { return courseCode; }
        public void setCourseCode(String courseCode) { this.courseCode = courseCode; }
        public String getCourseName() { return courseName; }
        public void setCourseName(String courseName) { this.courseName = courseName; }
        public Integer getCap() { return cap; }
        public void setCap(Integer cap) { this.cap = cap; }
        public int getTotalStudents() { return totalStudents; }
        public void setTotalStudents(int totalStudents) { this.totalStudents = totalStudents; }
        public List<SectionLoad> getSections() { return sections; }
        public void setSections(List<SectionLoad> sections) { this.sections = sections; }
    }

    private String semesterName;
    private int maxConsecutiveHours;
    private List<Group> groups = new ArrayList<>();
    private List<CourseUsage> sectionUsage = new ArrayList<>();

    public String getSemesterName() { return semesterName; }
    public void setSemesterName(String semesterName) { this.semesterName = semesterName; }
    public int getMaxConsecutiveHours() { return maxConsecutiveHours; }
    public void setMaxConsecutiveHours(int maxConsecutiveHours) { this.maxConsecutiveHours = maxConsecutiveHours; }
    public List<Group> getGroups() { return groups; }
    public void setGroups(List<Group> groups) { this.groups = groups; }
    public List<CourseUsage> getSectionUsage() { return sectionUsage; }
    public void setSectionUsage(List<CourseUsage> sectionUsage) { this.sectionUsage = sectionUsage; }
}
