package com.teduscheduler.repository;

import com.teduscheduler.dto.SavedPackageSummary;
import com.teduscheduler.model.SavedPackages;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SavedPackagesRepository extends JpaRepository<SavedPackages, Long> {

    // payload sütunu okunmaz
    String SUMMARY = "select new com.teduscheduler.dto.SavedPackageSummary(s.id, s.name, s.semester, "
            + "s.semesterName, s.packageCount, s.studentCount, s.createdAt, s.updatedAt) from SavedPackages s ";

    @Query(SUMMARY + "order by s.updatedAt desc, s.id desc")
    List<SavedPackageSummary> findSummaries();

    @Query(SUMMARY + "where s.semester = :semester")
    List<SavedPackageSummary> findSummariesBySemester(@Param("semester") String semester);
}
