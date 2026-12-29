package com.teduscheduler.controller;

import com.teduscheduler.config.AppConfig;
import com.teduscheduler.dto.SectionCapacityImportResult;
import com.teduscheduler.service.CoursePackageService;
import com.teduscheduler.service.CoursePlanParser;
import com.teduscheduler.service.SectionCapacityService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;

@CrossOrigin
@RestController
public class SectionCapacityController {

    private static final Logger logger = LoggerFactory.getLogger(SectionCapacityController.class);

    // eşzamanlı iki içe aktarma aynı şubeyi iki kez eklemesin
    private final Object importLock = new Object();

    @Autowired
    private AppConfig appConfig;

    @Autowired
    private SectionCapacityService capacityService;

    @GetMapping("/api/section-capacities")
    public ResponseEntity<?> status(@RequestParam(value = "semester", required = false) String semester) {
        return ResponseEntity.ok(capacityService.status(semester));
    }

    @PostMapping("/api/section-capacities/import")
    public ResponseEntity<?> importCapacities(@RequestParam("key") String key,
                                              @RequestParam(value = "semester", required = false) String semester,
                                              @RequestParam("file") MultipartFile file,
                                              @RequestParam(value = "dryRun", defaultValue = "false") boolean dryRun) {
        if (!key.equals(appConfig.getFetchSecretKey())) {
            logger.error("Wrong Secret Key!");
            return error("Wrong Secret Key!", HttpStatus.FORBIDDEN);
        }
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        if (file.isEmpty()) {
            return error(original + ": Dosya boş.", HttpStatus.BAD_REQUEST);
        }
        String lower = original.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".xlsx") && !lower.endsWith(".xls")) {
            return error(original + ": Yalnız Excel dosyası (.xlsx, .xls) yüklenebilir.", HttpStatus.BAD_REQUEST);
        }
        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException e) {
            logger.error("Section capacity import failed", e);
            return error(original + ": Dosya okunamadı.", HttpStatus.BAD_REQUEST);
        }
        String fileName = original.length() > 255 ? original.substring(original.length() - 255) : original;
        try {
            SectionCapacityImportResult result;
            synchronized (importLock) {
                result = capacityService.importFile(semester, fileName, data, dryRun);
            }
            logger.info("Section capacity import finished: dryRun={}, matched={}, created={}, updated={}",
                    dryRun, result.getMatched(), result.getCreated(), result.getUpdated());
            return ResponseEntity.ok(result);
        } catch (CoursePlanParser.InvalidFileException e) {
            return error(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @ExceptionHandler(CoursePackageService.InvalidRequestException.class)
    public ResponseEntity<String> invalid(CoursePackageService.InvalidRequestException e) {
        return error(e.getMessage(), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(CoursePackageService.NotFoundException.class)
    public ResponseEntity<String> notFound(CoursePackageService.NotFoundException e) {
        return error(e.getMessage(), HttpStatus.NOT_FOUND);
    }

    private static ResponseEntity<String> error(String message, HttpStatus status) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.CONTENT_TYPE, "text/plain;charset=UTF-8")
                .body(message);
    }
}
