package com.teduscheduler.repository;

import com.teduscheduler.model.Course;
import com.teduscheduler.model.Semester;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface CourseRepository extends CrudRepository<Course, Integer> {

    Course findCourseByCourseCodeAndSemester(String CourseCode, Semester semester);

    List<Course> findCoursesBySemester(Semester semester);

    Course findCourseById(int Id);

    @Query(value = "select course_code from course where semester_id = ?1 order by course_code asc", nativeQuery = true)
    List<String> findCoursesBySemester(int semesterId);

    // Ders paketleri: entity grafiği yüklenmeden düz satırlar.
    // (ders kodu, ders adı, şube id, şube kodu, gün, başlangıç, bitiş dahil)
    @Query("select c.courseCode, c.courseName, s.id, s.sectionCode, h.day, h.startHour, h.endHour "
            + "from Course c join c.sections s left join s.courseHours h where c.semester.id = :semesterId")
    List<Object[]> findSectionHourRows(@Param("semesterId") int semesterId);

    @Query("select c.courseCode, c.courseName, s.id, s.sectionCode, h.day, h.startHour, h.endHour "
            + "from Course c join c.sections s left join s.courseHours h "
            + "where c.semester.id = :semesterId and c.courseCode in :codes")
    List<Object[]> findSectionHourRowsByCodes(@Param("semesterId") int semesterId, @Param("codes") List<String> codes);

    // (şube id, derslik adı)
    @Query("select s.id, r.roomName from Course c join c.sections s join s.room r "
            + "where c.semester.id = :semesterId and c.courseCode in :codes")
    List<Object[]> findSectionRoomRows(@Param("semesterId") int semesterId, @Param("codes") List<String> codes);

    // (şube id, öğretim elemanı adı)
    @Query("select s.id, i.name from Course c join c.sections s join s.instructors i "
            + "where c.semester.id = :semesterId and c.courseCode in :codes")
    List<Object[]> findSectionInstructorRows(@Param("semesterId") int semesterId, @Param("codes") List<String> codes);
}
