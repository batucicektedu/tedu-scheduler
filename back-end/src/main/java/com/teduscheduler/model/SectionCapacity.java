package com.teduscheduler.model;

import javax.persistence.*;
import java.time.LocalDateTime;

/** Bir dönemdeki şubenin "Açılan Dersler" dosyasından okunan kapasitesi. */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"semester_id", "section_code"}))
public class SectionCapacity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "semester_id") // benzersizlik kuralı sütunu bu adla arar
    private int semesterId;
    @Column(name = "section_code")
    private String sectionCode; // SectionCapacityParser.normalize biçiminde
    private int capacity;
    private String fileName;
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public int getSemesterId() { return semesterId; }
    public void setSemesterId(int semesterId) { this.semesterId = semesterId; }
    public String getSectionCode() { return sectionCode; }
    public void setSectionCode(String sectionCode) { this.sectionCode = sectionCode; }
    public int getCapacity() { return capacity; }
    public void setCapacity(int capacity) { this.capacity = capacity; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
