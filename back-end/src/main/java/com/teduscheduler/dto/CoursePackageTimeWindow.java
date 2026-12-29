package com.teduscheduler.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** Derslerin konulabildiği zaman aralığı; istekte gelir, yanıtta aynen döner. Bitiş saatleri hariç. */
@JsonIgnoreProperties(ignoreUnknown = true)
public class CoursePackageTimeWindow {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Blocked {
        private String day;
        private Integer start;
        private Integer end;

        public String getDay() { return day; }
        public void setDay(String day) { this.day = day; }
        public Integer getStart() { return start; }
        public void setStart(Integer start) { this.start = start; }
        public Integer getEnd() { return end; }
        public void setEnd(Integer end) { this.end = end; }
    }

    private List<String> days;
    private Integer start;
    private Integer end;
    private List<Blocked> blocked;

    public List<String> getDays() { return days; }
    public void setDays(List<String> days) { this.days = days; }
    public Integer getStart() { return start; }
    public void setStart(Integer start) { this.start = start; }
    public Integer getEnd() { return end; }
    public void setEnd(Integer end) { this.end = end; }
    public List<Blocked> getBlocked() { return blocked; }
    public void setBlocked(List<Blocked> blocked) { this.blocked = blocked; }
}
