package com.teduscheduler.controller;

import com.teduscheduler.service.CoursePackageService;
import com.teduscheduler.service.SavedPackagesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import javax.servlet.http.HttpServletRequest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Bilerek @CrossOrigin yok: ön yüz aynı kaynaktan (proxy) erişir, başka siteler yazamaz.
 * Yazma istekleri yalnız JSON kabul eder; böylece tarayıcı başka siteden önce izin sorar.
 */
@RestController
public class SavedPackagesController {

    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final long MAX_DRAIN = 30L * 1024 * 1024;

    /** 415 */
    static class NotJsonException extends RuntimeException { }

    // aynı ad iki kez kaydedilmesin, silinen kayıt güncellenmesin
    private final Object writeLock = new Object();

    @Autowired
    private SavedPackagesService service;

    @GetMapping("/api/saved-packages")
    public ResponseEntity<?> list() {
        return ResponseEntity.ok(service.list());
    }

    @GetMapping("/api/saved-packages/{id}")
    public ResponseEntity<?> get(@PathVariable("id") Long id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PostMapping("/api/saved-packages")
    public ResponseEntity<?> create(HttpServletRequest request) throws IOException {
        byte[] body = body(request);
        synchronized (writeLock) {
            return ResponseEntity.status(HttpStatus.CREATED).body(service.create(body));
        }
    }

    @PutMapping("/api/saved-packages/{id}")
    public ResponseEntity<?> update(@PathVariable("id") Long id, HttpServletRequest request) throws IOException {
        byte[] body = body(request);
        synchronized (writeLock) {
            return ResponseEntity.ok(service.update(id, body));
        }
    }

    @DeleteMapping("/api/saved-packages/{id}")
    public ResponseEntity<?> delete(@PathVariable("id") Long id) {
        synchronized (writeLock) {
            service.delete(id);
        }
        return ResponseEntity.noContent().build();
    }

    private static byte[] body(HttpServletRequest request) throws IOException {
        try {
            String type = request.getContentType();
            if (type == null || !MediaType.APPLICATION_JSON.equalsTypeAndSubtype(MediaType.parseMediaType(type))) {
                throw new NotJsonException();
            }
        } catch (InvalidMediaTypeException e) {
            throw new NotJsonException();
        }
        InputStream in = request.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long total = 0;
        int n;
        while ((n = in.read(buffer)) != -1) {
            total += n;
            // sınır aşılınca saklanmaz ama okunur: istemci bağlantı kopması yerine açıklamayı görsün
            if (total <= MAX_BYTES) out.write(buffer, 0, n);
            else if (total > MAX_DRAIN) break;
        }
        if (total > MAX_BYTES) throw new CoursePackageService.InvalidRequestException("Kayıt çok büyük.");
        return out.toByteArray();
    }

    @ExceptionHandler(CoursePackageService.InvalidRequestException.class)
    public ResponseEntity<String> invalid(CoursePackageService.InvalidRequestException e) {
        return error(e.getMessage(), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(CoursePackageService.NotFoundException.class)
    public ResponseEntity<String> notFound(CoursePackageService.NotFoundException e) {
        return error(e.getMessage(), HttpStatus.NOT_FOUND);
    }

    // sayı olmayan kayıt numarası
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<String> badId() {
        return error(SavedPackagesService.NOT_FOUND, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(SavedPackagesService.ConflictException.class)
    public ResponseEntity<String> conflict(SavedPackagesService.ConflictException e) {
        return error(e.getMessage(), HttpStatus.CONFLICT);
    }

    @ExceptionHandler(NotJsonException.class)
    public ResponseEntity<String> notJson() {
        return error("Yalnız JSON gönderilebilir.", HttpStatus.UNSUPPORTED_MEDIA_TYPE);
    }

    private static ResponseEntity<String> error(String message, HttpStatus status) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.CONTENT_TYPE, "text/plain;charset=UTF-8")
                .body(message);
    }
}
