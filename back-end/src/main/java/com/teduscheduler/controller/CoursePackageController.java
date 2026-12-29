package com.teduscheduler.controller;

import com.teduscheduler.dto.CoursePackageAlternativesRequest;
import com.teduscheduler.dto.CoursePackageRequest;
import com.teduscheduler.dto.CoursePackageResponse;
import com.teduscheduler.service.CoursePackageExcel;
import com.teduscheduler.service.CoursePackageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

@CrossOrigin
@RestController
public class CoursePackageController {

    private static final Logger logger = LoggerFactory.getLogger(CoursePackageController.class);

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired
    private CoursePackageService packageService;

    @GetMapping("/api/course-packages/courses")
    public ResponseEntity<?> courses(@RequestParam(value = "semester", required = false) String semester) {
        return ResponseEntity.ok(packageService.listCourses(semester));
    }

    @PostMapping("/api/course-packages/generate")
    public ResponseEntity<?> generate(@RequestBody CoursePackageRequest request) {
        return ResponseEntity.ok(packageService.generate(request));
    }

    @PostMapping("/api/course-packages/alternatives")
    public ResponseEntity<?> alternatives(@RequestBody CoursePackageAlternativesRequest request) {
        return ResponseEntity.ok(packageService.alternatives(request));
    }

    @PostMapping("/api/course-packages/export")
    public ResponseEntity<?> export(@RequestBody CoursePackageResponse shown) {
        if (shown.getGroups() == null || shown.getGroups().isEmpty()) {
            return error("Aktarılacak paket yok.", HttpStatus.BAD_REQUEST);
        }
        try {
            byte[] bytes = CoursePackageExcel.build(shown);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, XLSX)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ders-paketleri.xlsx\"")
                    .body(bytes);
        } catch (IOException | IllegalArgumentException e) {
            logger.error("Course package export failed", e);
            return error("Excel dosyası hazırlanamadı.", HttpStatus.BAD_REQUEST);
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

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<String> unreadable() {
        return error("İstek okunamadı: gönderilen veri eksik ya da hatalı.", HttpStatus.BAD_REQUEST);
    }

    private static ResponseEntity<String> error(String message, HttpStatus status) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.CONTENT_TYPE, "text/plain;charset=UTF-8")
                .body(message);
    }
}
