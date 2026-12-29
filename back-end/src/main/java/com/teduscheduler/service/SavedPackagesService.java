package com.teduscheduler.service;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.teduscheduler.dto.SavedPackageDetail;
import com.teduscheduler.dto.SavedPackageSummary;
import com.teduscheduler.model.SavedPackages;
import com.teduscheduler.repository.SavedPackagesRepository;
import com.teduscheduler.repository.SemesterRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class SavedPackagesService {

    public static final String UNREADABLE = "İstek okunamadı: gönderilen veri eksik ya da hatalı.";
    public static final String NOT_FOUND = "Kayıt bulunamadı. Silinmiş olabilir.";
    private static final String NO_NAME = "Kayıt için bir ad yazın.";
    private static final String NO_PACKAGE = "Kaydedilecek paket yok.";
    private static final String TAKEN = "Bu adla bir kayıt var. Başka bir ad yazın.";
    private static final int MAX_DEPTH = 100;
    private static final Locale TURKISH = new Locale("tr", "TR");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 409 */
    public static class ConflictException extends RuntimeException {
        public ConflictException(String message) {
            super(message);
        }
    }

    /** Gövde: ad ve payload'un gönderildiği haliyle metni. */
    private static final class Body {
        String name;
        String payload;
    }

    /** payload'dan okunan özet alanları. */
    private static final class Facts {
        String semester;
        String semesterName;
        int packages;
        int students;
    }

    @Autowired
    private SavedPackagesRepository repository;

    @Autowired
    private SemesterRepository semesterRepository;

    public List<SavedPackageSummary> list() {
        return repository.findSummaries();
    }

    public SavedPackageDetail get(Long id) {
        SavedPackages s = require(id);
        return new SavedPackageDetail(s.getId(), s.getName(), s.getSemester(), s.getSemesterName(),
                s.getPackageCount(), s.getStudentCount(), s.getCreatedAt(), s.getUpdatedAt(), s.getPayload());
    }

    @Transactional
    public SavedPackageSummary create(byte[] data) {
        Body body = read(data);
        String name = requireName(body.name);
        check(body.payload != null, NO_PACKAGE);
        Facts facts = facts(body.payload);
        requireFree(name, facts.semester, null);
        SavedPackages s = new SavedPackages();
        s.setName(name);
        apply(s, body.payload, facts);
        LocalDateTime now = LocalDateTime.now();
        s.setCreatedAt(now);
        s.setUpdatedAt(now);
        return summary(repository.save(s));
    }

    /** Ad ve payload'dan yalnız gönderilen değişir. */
    @Transactional
    public SavedPackageSummary update(Long id, byte[] data) {
        SavedPackages s = require(id);
        Body body = read(data);
        check(body.name != null || body.payload != null, UNREADABLE);
        String name = body.name == null ? s.getName() : requireName(body.name);
        Facts facts = body.payload == null ? null : facts(body.payload);
        requireFree(name, facts == null ? s.getSemester() : facts.semester, id);
        s.setName(name);
        if (facts != null) apply(s, body.payload, facts);
        s.setUpdatedAt(LocalDateTime.now());
        return summary(repository.save(s));
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(require(id));
    }

    private SavedPackages require(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new CoursePackageService.NotFoundException(NOT_FOUND));
    }

    private static void apply(SavedPackages s, String payload, Facts facts) {
        s.setPayload(payload);
        s.setSemester(facts.semester);
        s.setSemesterName(facts.semesterName);
        s.setPackageCount(facts.packages);
        s.setStudentCount(facts.students);
    }

    private static SavedPackageSummary summary(SavedPackages s) {
        return new SavedPackageSummary(s.getId(), s.getName(), s.getSemester(), s.getSemesterName(),
                s.getPackageCount(), s.getStudentCount(), s.getCreatedAt(), s.getUpdatedAt());
    }

    private void requireFree(String name, String semester, Long own) {
        String wanted = name.toLowerCase(TURKISH);
        for (SavedPackageSummary other : repository.findSummariesBySemester(semester)) {
            if (!other.getId().equals(own) && other.getName().toLowerCase(TURKISH).equals(wanted)) {
                throw new ConflictException(TAKEN);
            }
        }
    }

    private static String requireName(String value) {
        String name = value == null ? "" : clean(value);
        check(!name.isEmpty(), NO_NAME);
        check(name.length() <= 120, "Ad en çok 120 karakter olabilir.");
        return name;
    }

    // veritabanının kabul etmediği karakterler atılır, baştaki ve sondaki boşluklar kırpılır
    private static String clean(String value) {
        return value.replaceAll("[\\p{Cc}\\p{Cs}]", " ").replaceAll("^[\\s\\u00A0]+|[\\s\\u00A0]+$", "");
    }

    /** payload eşlenmeden, gövdedeki metni kesilip alınır. */
    private static Body read(byte[] data) {
        String json = new String(data, StandardCharsets.UTF_8);
        if (json.startsWith("\uFEFF")) json = json.substring(1);
        Body body = new Body();
        try (JsonParser p = MAPPER.getFactory().createParser(json)) {
            check(p.nextToken() == JsonToken.START_OBJECT, UNREADABLE);
            while (p.nextToken() == JsonToken.FIELD_NAME) {
                String field = p.getCurrentName();
                JsonToken value = p.nextToken();
                int start = (int) p.getTokenLocation().getCharOffset();
                if (field.equals("name")) {
                    check(value == JsonToken.VALUE_STRING || value == JsonToken.VALUE_NULL, UNREADABLE);
                    body.name = value == JsonToken.VALUE_NULL ? null : p.getText();
                }
                for (int depth = value.isStructStart() ? 1 : 0; depth > 0; ) {
                    JsonToken token = p.nextToken();
                    check(token != null, UNREADABLE);
                    if (token.isStructStart()) check(++depth <= MAX_DEPTH, UNREADABLE);
                    else if (token.isStructEnd()) depth--;
                }
                if (field.equals("payload")) {
                    check(value == JsonToken.START_OBJECT || value == JsonToken.VALUE_NULL, UNREADABLE);
                    body.payload = value == JsonToken.VALUE_NULL ? null
                            : json.substring(start, (int) p.getCurrentLocation().getCharOffset());
                }
            }
            check(p.getCurrentToken() == JsonToken.END_OBJECT && p.nextToken() == null, UNREADABLE);
        } catch (IOException e) {
            throw new CoursePackageService.InvalidRequestException(UNREADABLE);
        }
        return body;
    }

    private Facts facts(String payload) {
        JsonNode root;
        try {
            root = MAPPER.readTree(payload);
        } catch (IOException e) {
            throw new CoursePackageService.InvalidRequestException(UNREADABLE);
        }
        Facts facts = new Facts();
        JsonNode groups = root.path("result").path("groups");
        check(groups.isArray() && groups.size() > 0, NO_PACKAGE);
        Set<Integer> shared = new HashSet<>();
        int alone = 0;
        long students = 0;
        for (JsonNode group : groups) {
            JsonNode packs = group.path("packages");
            check(group.isObject() && (packs.isArray() || packs.isMissingNode() || packs.isNull()), UNREADABLE);
            for (JsonNode pack : packs) {
                JsonNode count = pack.path("studentCount");
                check(count.isIntegralNumber() && count.canConvertToInt() && count.intValue() >= 0, UNREADABLE);
                students += count.intValue();
                JsonNode no = pack.path("shared").path("no");
                if (no.isIntegralNumber()) shared.add(no.intValue());
                else alone++;
            }
        }
        facts.packages = alone + shared.size();
        check(facts.packages > 0, NO_PACKAGE);
        check(students <= Integer.MAX_VALUE, UNREADABLE);
        facts.students = (int) students;

        facts.semester = root.path("inputs").path("semesterKey").asText("");
        String[] yearAndCode = CoursePackageService.parseSemester(facts.semester);
        check(facts.semester.length() <= 20 && facts.semester.equals(clean(facts.semester))
                        && semesterRepository.findSemesterByYearAndCode(yearAndCode[0], yearAndCode[1]) != null,
                "Dönem bulunamadı.");
        JsonNode name = root.path("result").path("semesterName");
        if (name.isTextual()) {
            String text = clean(name.textValue());
            facts.semesterName = text.length() > 255 ? text.substring(0, 255) : text;
        }
        return facts;
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new CoursePackageService.InvalidRequestException(message);
    }
}
