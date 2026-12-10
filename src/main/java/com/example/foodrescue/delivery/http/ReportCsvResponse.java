package com.example.foodrescue.delivery.http;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.UUID;

public final class ReportCsvResponse {

    private ReportCsvResponse() {
    }

    public static ResponseEntity<byte[]> of(UUID id, byte[] bytes) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"food-rescue-report-" + id + ".csv\"")
                .body(bytes);
    }
}
