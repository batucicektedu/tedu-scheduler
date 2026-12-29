package com.teduscheduler.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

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
        private boolean outsideWindow;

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
        public boolean isOutsideWindow() { return outsideWindow; }
        public void setOutsideWindow(boolean outsideWindow) { this.outsideWindow = outsideWindow; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Member {
        private String key;
        private String label;
        private int studentCount;
        private int packageNo;

        public String getKey() { return key; }
        public void setKey(String key) { this.key = key; }
        public String getLabel() { return label; }
        public void setLabel(String label) { this.label = label; }
        public int getStudentCount() { return studentCount; }
        public void setStudentCount(int studentCount) { this.studentCount = studentCount; }
        public int getPackageNo() { return packageNo; }
        public void setPackageNo(int packageNo) { this.packageNo = packageNo; }
    }

    /** Birden çok grubun ortak paketi; her üyenin paketinde aynı içerik. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Shared {
        private int no;
        private int totalStudents;
        private List<String> commonCourses = new ArrayList<>();
        private List<Member> members = new ArrayList<>();

        public int getNo() { return no; }
        public void setNo(int no) { this.no = no; }
        public int getTotalStudents() { return totalStudents; }
        public void setTotalStudents(int totalStudents) { this.totalStudents = totalStudents; }
        public List<String> getCommonCourses() { return commonCourses; }
        public void setCommonCourses(List<String> commonCourses) { this.commonCourses = commonCourses; }
        public List<Member> getMembers() { return members; }
        public void setMembers(List<Member> members) { this.members = members; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Pack {
        private int no;
        private int studentCount;
        private int dayCount;
        private int idleHours;
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private Integer longestGap; // yalnız boşluk sınırı verilince

        public Integer getLongestGap() { return longestGap; }
        public void setLongestGap(Integer longestGap) { this.longestGap = longestGap; }
        private int longestRun;
        private Integer sameAs;
        private List<LongRun> longRuns = new ArrayList<>();
        private List<Section> sections = new ArrayList<>();
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private Shared shared;

        public Shared getShared() { return shared; }
        public void setShared(Shared shared) { this.shared = shared; }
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
        private List<String> notes = new ArrayList<>(); // bilgi amaçlı, uyarı değil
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
        public List<String> getNotes() { return notes; }
        public void setNotes(List<String> notes) { this.notes = notes; }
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
        private boolean outsideWindow;
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private Integer capacity; // kayıtlı şube kapasitesi

        public Integer getCapacity() { return capacity; }
        public void setCapacity(Integer capacity) { this.capacity = capacity; }
        public String getSectionCode() { return sectionCode; }
        public void setSectionCode(String sectionCode) { this.sectionCode = sectionCode; }
        public int getPackages() { return packages; }
        public void setPackages(int packages) { this.packages = packages; }
        public int getStudents() { return students; }
        public void setStudents(int students) { this.students = students; }
        public boolean isOutsideWindow() { return outsideWindow; }
        public void setOutsideWindow(boolean outsideWindow) { this.outsideWindow = outsideWindow; }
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
    private CoursePackageTimeWindow timeWindow;
    // birleştirme kapalıyken yanıt eskisiyle birebir aynı kalsın diye yazılmaz
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    private boolean mergeSmall;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer packageSize;
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    private boolean useCapacities;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer maxGapHours;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer maxIdleHours;

    public Integer getMaxGapHours() { return maxGapHours; }
    public void setMaxGapHours(Integer maxGapHours) { this.maxGapHours = maxGapHours; }
    public Integer getMaxIdleHours() { return maxIdleHours; }
    public void setMaxIdleHours(Integer maxIdleHours) { this.maxIdleHours = maxIdleHours; }

    public boolean isUseCapacities() { return useCapacities; }
    public void setUseCapacities(boolean useCapacities) { this.useCapacities = useCapacities; }
    public String getSemesterName() { return semesterName; }
    public void setSemesterName(String semesterName) { this.semesterName = semesterName; }
    public int getMaxConsecutiveHours() { return maxConsecutiveHours; }
    public void setMaxConsecutiveHours(int maxConsecutiveHours) { this.maxConsecutiveHours = maxConsecutiveHours; }
    public List<Group> getGroups() { return groups; }
    public void setGroups(List<Group> groups) { this.groups = groups; }
    public List<CourseUsage> getSectionUsage() { return sectionUsage; }
    public void setSectionUsage(List<CourseUsage> sectionUsage) { this.sectionUsage = sectionUsage; }
    public CoursePackageTimeWindow getTimeWindow() { return timeWindow; }
    public void setTimeWindow(CoursePackageTimeWindow timeWindow) { this.timeWindow = timeWindow; }
    public boolean isMergeSmall() { return mergeSmall; }
    public void setMergeSmall(boolean mergeSmall) { this.mergeSmall = mergeSmall; }
    public Integer getPackageSize() { return packageSize; }
    public void setPackageSize(Integer packageSize) { this.packageSize = packageSize; }
}
