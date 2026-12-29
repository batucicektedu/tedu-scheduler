package com.teduscheduler.service;

import com.teduscheduler.dto.SectionCapacityImportResult;
import com.teduscheduler.dto.SectionCapacityStatus;
import com.teduscheduler.model.Semester;
import com.teduscheduler.model.SectionCapacity;
import com.teduscheduler.repository.CourseRepository;
import com.teduscheduler.repository.SectionCapacityRepository;
import com.teduscheduler.repository.SemesterRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class SectionCapacityService {

    private static final String NO_MATCH =
            "Dosyadaki şubelerin hiçbiri seçili dönemde yok. Dönemi ya da dosyayı kontrol edin.";

    @Autowired
    private SectionCapacityRepository capacityRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private SemesterRepository semesterRepository;

    public SectionCapacityStatus status(String semester) {
        int semesterId = requireSemester(semester).getId();
        Set<String> sections = sectionCodes(semesterId);
        int count = 0;
        SectionCapacity newest = null;
        for (SectionCapacity c : capacityRepository.findBySemesterId(semesterId)) {
            if (sections.contains(c.getSectionCode())) count++;
            if (c.getUpdatedAt() != null && (newest == null || c.getUpdatedAt().isAfter(newest.getUpdatedAt()))) {
                newest = c;
            }
        }
        return new SectionCapacityStatus(count, newest == null ? null : newest.getFileName(),
                newest == null ? null : newest.getUpdatedAt().toString());
    }

    /** Dosyada olmayan şubelerin kayıtlı kapasitesi kalır; yalnız dönemde bulunan şubeler yazılır. */
    @Transactional
    public SectionCapacityImportResult importFile(String semester, String fileName, byte[] data, boolean dryRun) {
        int semesterId = requireSemester(semester).getId();
        SectionCapacityParser.Parsed parsed = SectionCapacityParser.parse(data);
        Set<String> sections = sectionCodes(semesterId);
        Map<String, SectionCapacity> stored = new HashMap<>();
        for (SectionCapacity c : capacityRepository.findBySemesterId(semesterId)) stored.put(c.getSectionCode(), c);

        SectionCapacityImportResult result = new SectionCapacityImportResult();
        result.setDryRun(dryRun);
        result.setFileName(fileName);
        result.setRead(parsed.read);
        List<SectionCapacity> toSave = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        int created = 0, updated = 0, unchanged = 0, matched = 0;
        for (Map.Entry<String, Integer> e : parsed.capacities.entrySet()) {
            if (!sections.contains(e.getKey())) continue;
            SectionCapacity c = stored.get(e.getKey());
            if (c == null) created++;
            else if (c.getCapacity() != e.getValue()) updated++;
            else unchanged++;
            matched++;
            // okunan kayıtlar işlem sonunda kendiliğinden yazılır: denemede hiç dokunulmaz
            if (dryRun) continue;
            if (c == null) {
                c = new SectionCapacity();
                c.setSemesterId(semesterId);
                c.setSectionCode(e.getKey());
            }
            c.setCapacity(e.getValue());
            c.setFileName(fileName);
            c.setUpdatedAt(now);
            toSave.add(c);
        }
        if (matched == 0) throw new CoursePackageService.InvalidRequestException(NO_MATCH);
        result.setMatched(matched);
        result.setCreated(created);
        result.setUpdated(updated);
        result.setUnchanged(unchanged);
        for (String code : parsed.sections) {
            if (!sections.contains(code)) result.getUnknown().add(code);
        }
        for (String code : sections) {
            if (!parsed.capacities.containsKey(code)) result.getMissing().add(code);
        }
        result.setSkipped(parsed.skipped);
        result.setDuplicates(parsed.duplicates);
        if (!dryRun) capacityRepository.saveAll(toSave);
        return result;
    }

    private Semester requireSemester(String value) {
        String[] yearAndCode = CoursePackageService.parseSemester(value);
        Semester semester = semesterRepository.findSemesterByYearAndCode(yearAndCode[0], yearAndCode[1]);
        if (semester == null) throw new CoursePackageService.NotFoundException("Dönem bulunamadı.");
        return semester;
    }

    private SortedSet<String> sectionCodes(int semesterId) {
        SortedSet<String> result = new TreeSet<>();
        for (Object[] row : courseRepository.findSectionHourRows(semesterId)) {
            if (row[0] != null && row[3] != null) result.add(SectionCapacityParser.normalize((String) row[3]));
        }
        return result;
    }
}
