package com.example.customermanagement.service.bulk;

import com.example.customermanagement.dto.BulkImportJobStatus;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Internal thread-safe object that tracks bulk import progress.
 * Updated by the async worker thread; read by the polling HTTP thread.
 */
public class BulkImportJob {

    private static final int MAX_ERRORS_KEPT = 200;

    private final String jobId;
    private final File tempFile;
    private volatile String status;
    private final AtomicInteger processed = new AtomicInteger();
    private final AtomicInteger created = new AtomicInteger();
    private final AtomicInteger updated = new AtomicInteger();
    private final AtomicInteger failed = new AtomicInteger();
    private final List<String> errors = Collections.synchronizedList(new ArrayList<String>());
    private volatile String errorMessage;

    public BulkImportJob(String jobId, File tempFile) {
        this.jobId = jobId;
        this.tempFile = tempFile;
        this.status = "QUEUED";
    }

    public String getJobId() { return jobId; }
    public File getTempFile() { return tempFile; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public void incrementCreated() { created.incrementAndGet(); processed.incrementAndGet(); }
    public void incrementUpdated() { updated.incrementAndGet(); processed.incrementAndGet(); }
    public void incrementFailed() { failed.incrementAndGet(); processed.incrementAndGet(); }

    public void addError(String error) {
        if (errors.size() < MAX_ERRORS_KEPT) {
            errors.add(error);
        }
    }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }

    /** Create a snapshot DTO safe for JSON serialization. */
    public BulkImportJobStatus toStatusDto() {
        BulkImportJobStatus dto = new BulkImportJobStatus();
        dto.setJobId(jobId);
        dto.setStatus(status);
        dto.setProcessed(processed.get());
        dto.setCreated(created.get());
        dto.setUpdated(updated.get());
        dto.setFailed(failed.get());
        dto.setErrors(new ArrayList<String>(errors));
        dto.setErrorMessage(errorMessage);
        return dto;
    }
}
