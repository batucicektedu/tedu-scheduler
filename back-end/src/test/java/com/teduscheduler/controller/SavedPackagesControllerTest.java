package com.teduscheduler.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.teduscheduler.dto.SavedPackageSummary;
import com.teduscheduler.model.SavedPackages;
import com.teduscheduler.model.Semester;
import com.teduscheduler.repository.SavedPackagesRepository;
import com.teduscheduler.repository.SemesterRepository;
import com.teduscheduler.service.SavedPackagesService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.*;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

public class SavedPackagesControllerTest {

    private final Map<Long, SavedPackages> stored = new LinkedHashMap<>();
    private long nextId = 1;
    private MockMvc mvc;

    @BeforeEach
    public void setUp() {
        SavedPackagesRepository repository = mock(SavedPackagesRepository.class);
        when(repository.save(any())).thenAnswer(call -> {
            SavedPackages s = call.getArgument(0);
            if (s.getId() == null) s.setId(nextId++);
            stored.put(s.getId(), s);
            return s;
        });
        when(repository.findById(anyLong())).thenAnswer(c -> Optional.ofNullable(stored.get(c.<Long>getArgument(0))));
        doAnswer(c -> stored.remove(c.<SavedPackages>getArgument(0).getId())).when(repository).delete(any());
        when(repository.findSummariesBySemester(anyString())).thenAnswer(call -> {
            List<SavedPackageSummary> result = new ArrayList<>();
            for (SavedPackages s : stored.values()) {
                if (s.getSemester().equals(call.getArgument(0))) {
                    result.add(new SavedPackageSummary(s.getId(), s.getName(), s.getSemester(), null, 0, 0,
                            null, null));
                }
            }
            return result;
        });
        SemesterRepository semesters = mock(SemesterRepository.class);
        when(semesters.findSemesterByYearAndCode(anyString(), anyString())).thenAnswer(c ->
                "2020".equals(c.getArgument(0)) ? null : new Semester(1, "Güz", "2026", "001", 0L));
        SavedPackagesService service = new SavedPackagesService();
        ReflectionTestUtils.setField(service, "repository", repository);
        ReflectionTestUtils.setField(service, "semesterRepository", semesters);
        SavedPackagesController controller = new SavedPackagesController();
        ReflectionTestUtils.setField(controller, "service", service);
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    // anahtar sırası, sayı yazımı ve boşluklar olduğu gibi kalmalı
    private static String payload(String semester) {
        return "{\"version\":1, \"z\":1.50, \"inputs\":{\"semesterKey\":\"" + semester + "\"},\"signature\":\"ş{}\","
                + "\"result\":{\"semesterName\":\"Güz 2026\",\"groups\":["
                + "{\"packages\":[{\"studentCount\":20},{\"studentCount\":14,\"shared\":{\"no\":1}}]},"
                + "{\"packages\":[{\"studentCount\":10,\"shared\":{\"no\":1}}]}]}}";
    }

    private static String body(String name, String payload) {
        List<String> parts = new ArrayList<>();
        if (name != null) parts.add("\"name\":\"" + name + "\"");
        if (payload != null) parts.add("\"payload\":" + payload);
        return "{" + String.join(",", parts) + "}";
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        MockHttpServletResponse response = mvc.perform(request.header("Origin", "http://baska.example"))
                .andReturn().getResponse();
        assertNull(response.getHeader("Access-Control-Allow-Origin"));
        response.setCharacterEncoding("UTF-8");
        return response;
    }

    private MockHttpServletResponse save(MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(body.getBytes("UTF-8")));
    }

    private void expect(int status, String text, String body) throws Exception {
        MockHttpServletResponse r = save(post("/api/saved-packages"), body);
        assertEquals(body, status, r.getStatus());
        assertEquals(text, r.getContentAsString());
        assertEquals("text/plain;charset=UTF-8", r.getContentType());
    }

    @Test
    public void createsAndReturnsThePayloadAsSent() throws Exception {
        String payload = payload("2026-001");
        MockHttpServletResponse created = save(post("/api/saved-packages"), body("  CMPE güz  ", payload));
        assertEquals(201, created.getStatus());
        Map<?, ?> summary = new ObjectMapper().readValue(created.getContentAsString(), Map.class);
        assertEquals("CMPE güz", summary.get("name"));
        assertEquals("2026-001", summary.get("semester"));
        assertEquals("Güz 2026", summary.get("semesterName"));
        assertEquals(2, summary.get("packageCount"));
        assertEquals(44, summary.get("studentCount"));
        assertNotNull(summary.get("updatedAt"));
        assertFalse(summary.containsKey("payload"));

        MockHttpServletResponse one = send(get("/api/saved-packages/1"));
        assertEquals(200, one.getStatus());
        assertTrue(one.getContentAsString().contains("\"payload\":" + payload));
    }

    @Test
    public void sameNameInTheSameSemesterIsAConflict() throws Exception {
        String taken = "Bu adla bir kayıt var. Başka bir ad yazın.";
        assertEquals(201, save(post("/api/saved-packages"), body("Iğdır İki", payload("2026-001"))).getStatus());
        expect(409, taken, body(" ığdır iki ", payload("2026-001")));
        assertEquals(201, save(post("/api/saved-packages"), body("igdir iki", payload("2026-001"))).getStatus());
        assertEquals(201, save(post("/api/saved-packages"), body("Iğdır İki", payload("2025-001"))).getStatus());
        // kendi adıyla yeniden adlandırma serbest
        assertEquals(200, save(put("/api/saved-packages/1"), body("ığdır İKİ", null)).getStatus());
        assertEquals(409, save(put("/api/saved-packages/2"), body("Iğdır İki", null)).getStatus());
        // dönemi değişen kayıt yeni dönemdeki adlarla karşılaştırılır
        assertEquals(409, save(put("/api/saved-packages/3"), body(null, payload("2026-001"))).getStatus());
        assertEquals("2025-001", stored.get(3L).getSemester());
    }

    @Test
    public void updateKeepsWhatIsNotSent() throws Exception {
        save(post("/api/saved-packages"), body("a", payload("2026-001")));
        String original = stored.get(1L).getPayload();
        assertEquals(200, save(put("/api/saved-packages/1"), body("b", null)).getStatus());
        assertEquals(original, stored.get(1L).getPayload());
        String smaller = "{\"inputs\":{\"semesterKey\":\"2026-001\"},\"result\":{\"groups\":"
                + "[{\"packages\":[{\"studentCount\":7}]}]}}";
        assertEquals(200, save(put("/api/saved-packages/1"), body(null, smaller)).getStatus());
        assertEquals("b", stored.get(1L).getName());
        assertEquals(1, stored.get(1L).getPackageCount());
        assertEquals(7, stored.get(1L).getStudentCount());
    }

    @Test
    public void badRequestsGetATurkishText() throws Exception {
        String unreadable = "İstek okunamadı: gönderilen veri eksik ya da hatalı.";
        String ok = payload("2026-001");
        expect(400, "Kayıt için bir ad yazın.", body("   ", ok));
        expect(400, "Kayıt için bir ad yazın.", body(null, ok));
        expect(400, "Ad en çok 120 karakter olabilir.", body(String.join("", Collections.nCopies(121, "a")), ok));
        expect(400, "Kaydedilecek paket yok.", body("a", null));
        expect(400, "Kaydedilecek paket yok.", body("a", "{\"result\":{\"groups\":[]}}"));
        expect(400, "Kaydedilecek paket yok.", body("a", "{\"result\":{\"groups\":[{\"packages\":[]}]}}"));
        expect(400, "Dönem seçilmedi.", body("a", "{\"result\":{\"groups\":[{\"packages\":[{\"studentCount\":1}]}]}}"));
        expect(400, "Dönem bulunamadı.", body("a", payload("2020-001")));
        expect(400, "Dönem bulunamadı.", body("a", payload("2026-\\u0000")));
        for (String bad : new String[]{"", "[]", "{", "{\"name\":\"a\",\"payload\":[1]}", "{\"name\":5}",
                "{\"name\":\"a\",\"payload\":" + ok + "} x",
                body("a", "{\"result\":{\"groups\":[{\"packages\":[{\"studentCount\":\"x\"}]}]}}"),
                body("a", "{\"x\":" + String.join("", Collections.nCopies(5000, "["))) }) {
            expect(400, unreadable, bad);
        }
        expect(400, "Kayıt çok büyük.", body("a", "{\"x\":\""
                + String.join("", Collections.nCopies(6 * 1024, String.join("", Collections.nCopies(1024, "a"))))
                + "\"}"));
        assertTrue(stored.isEmpty());
    }

    @Test
    public void largePayloadIsCutExactly() throws Exception {
        // ayrıştırıcının ara belleğinden (32 bin karakter) çok büyük
        String payload = "{\"inputs\":{\"semesterKey\":\"2026-001\"},\"result\":{\"groups\":[{\"packages\":["
                + String.join(",\n ", Collections.nCopies(20000, "{\"studentCount\":1,\"ad\":\"ğüş😀\"}")) + "]}]}}";
        String sent = "{\"other\":{\"x\":[1,{}]},\"payload\":" + payload + ",\"name\":\"büyük\"}";
        assertEquals(201, save(post("/api/saved-packages"), sent).getStatus());
        assertEquals(payload, stored.get(1L).getPayload());
        assertEquals("büyük", stored.get(1L).getName());
        assertEquals(20000, stored.get(1L).getPackageCount());
        assertEquals(20000, stored.get(1L).getStudentCount());
    }

    @Test
    public void onlyJsonIsAccepted() throws Exception {
        String ok = body("a", payload("2026-001"));
        for (MockHttpServletRequestBuilder request : Arrays.asList(
                post("/api/saved-packages").contentType(MediaType.TEXT_PLAIN).content(ok),
                post("/api/saved-packages").contentType(MediaType.APPLICATION_FORM_URLENCODED).content(ok),
                post("/api/saved-packages").content(ok),
                put("/api/saved-packages/1").contentType(MediaType.TEXT_PLAIN).content(ok))) {
            MockHttpServletResponse r = send(request);
            assertEquals(415, r.getStatus());
            assertEquals("Yalnız JSON gönderilebilir.", r.getContentAsString());
        }
        assertTrue(stored.isEmpty());
    }

    @Test
    public void deletesAndReportsMissingRecords() throws Exception {
        save(post("/api/saved-packages"), body("a", payload("2026-001")));
        assertEquals(204, send(delete("/api/saved-packages/1")).getStatus());
        for (MockHttpServletRequestBuilder request : Arrays.asList(delete("/api/saved-packages/1"),
                get("/api/saved-packages/1"), get("/api/saved-packages/abc"))) {
            MockHttpServletResponse r = send(request);
            assertEquals(404, r.getStatus());
            assertEquals("Kayıt bulunamadı. Silinmiş olabilir.", r.getContentAsString());
        }
        assertEquals(404, save(put("/api/saved-packages/9"), body("b", null)).getStatus());
    }
}
