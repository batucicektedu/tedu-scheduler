package com.teduscheduler.controller;

import com.teduscheduler.config.AppConfig;
import com.teduscheduler.service.SectionCapacityService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class SectionCapacityControllerTest {

    @Mock
    private AppConfig appConfig;

    @Mock
    private SectionCapacityService capacityService;

    @InjectMocks
    private SectionCapacityController controller;

    private ResponseEntity<?> send(String key, String name, int bytes) {
        return controller.importCapacities(key, "2026-001",
                new MockMultipartFile("file", name, null, new byte[bytes]), false);
    }

    @Test
    public void rejectsWrongKeyAndBadFiles() {
        when(appConfig.getFetchSecretKey()).thenReturn("k");
        ResponseEntity<?> wrong = send("x", "a.xlsx", 1);
        assertEquals(403, wrong.getStatusCodeValue());
        assertEquals("Wrong Secret Key!", wrong.getBody());
        assertEquals("a.xlsx: Dosya boş.", send("k", "a.xlsx", 0).getBody());
        assertEquals("a.csv: Yalnız Excel dosyası (.xlsx, .xls) yüklenebilir.", send("k", "a.csv", 1).getBody());
        verifyNoInteractions(capacityService);
    }
}
