package com.teduscheduler.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Bir paket için alternatif isteği; result ekranda gösterilen üretim sonucu. */
@JsonIgnoreProperties(ignoreUnknown = true)
public class CoursePackageAlternativesRequest {

    private String semester; // "yıl-kod"
    private String groupKey;
    private Integer packageNo;
    private CoursePackageResponse result;

    public String getSemester() { return semester; }
    public void setSemester(String semester) { this.semester = semester; }
    public String getGroupKey() { return groupKey; }
    public void setGroupKey(String groupKey) { this.groupKey = groupKey; }
    public Integer getPackageNo() { return packageNo; }
    public void setPackageNo(Integer packageNo) { this.packageNo = packageNo; }
    public CoursePackageResponse getResult() { return result; }
    public void setResult(CoursePackageResponse result) { this.result = result; }
}
