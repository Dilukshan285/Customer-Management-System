package com.example.customermanagement.service.bulk;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory store for active bulk-import jobs.
 * Jobs are kept until the client fetches the COMPLETED / FAILED result,
 * or until the application restarts (acceptable for this use-case).
 */
@Component
public class BulkImportJobTracker {

    private final ConcurrentHashMap<String, BulkImportJob> jobs = new ConcurrentHashMap<String, BulkImportJob>();

    public void register(BulkImportJob job) {
        jobs.put(job.getJobId(), job);
    }

    public BulkImportJob get(String jobId) {
        return jobs.get(jobId);
    }

    public void remove(String jobId) {
        jobs.remove(jobId);
    }
}
