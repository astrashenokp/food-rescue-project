package com.example.foodrescue.analysis;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "analysis_history")
public class AnalysisHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    @Column(nullable = false)
    private String fileName;

    @Column(nullable = false)
    private String contentType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private FoodPhotoAnalysis result;

    private boolean fallback;

    private long processingTimeMs;

    @Column(nullable = false)
    private Instant createdAt;

    protected AnalysisHistory() {
    }

    public AnalysisHistory(String fileName, String contentType, FoodPhotoAnalysis result, boolean fallback,
            long processingTimeMs, Instant createdAt) {
        this.fileName = fileName;
        this.contentType = contentType;
        this.result = result;
        this.fallback = fallback;
        this.processingTimeMs = processingTimeMs;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public String getFileName() {
        return fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public FoodPhotoAnalysis getResult() {
        return result;
    }

    public boolean isFallback() {
        return fallback;
    }

    public long getProcessingTimeMs() {
        return processingTimeMs;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
