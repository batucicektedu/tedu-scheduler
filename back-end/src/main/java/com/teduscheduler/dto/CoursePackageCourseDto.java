package com.teduscheduler.dto;

/** Pakete eklenebilecek ders; saat bilgileri ilk şubeye göredir. */
public class CoursePackageCourseDto {
    private String code;
    private String name;
    private int sectionCount;
    private int weeklyHours;
    private int longestBlock;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getSectionCount() { return sectionCount; }
    public void setSectionCount(int sectionCount) { this.sectionCount = sectionCount; }
    public int getWeeklyHours() { return weeklyHours; }
    public void setWeeklyHours(int weeklyHours) { this.weeklyHours = weeklyHours; }
    public int getLongestBlock() { return longestBlock; }
    public void setLongestBlock(int longestBlock) { this.longestBlock = longestBlock; }
}
