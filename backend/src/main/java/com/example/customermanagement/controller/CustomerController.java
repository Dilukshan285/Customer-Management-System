package com.example.customermanagement.controller;

import com.example.customermanagement.dto.BulkImportJobStatus;
import com.example.customermanagement.dto.CustomerRequest;
import com.example.customermanagement.dto.CustomerResponse;
import com.example.customermanagement.dto.CustomerSummaryResponse;
import com.example.customermanagement.service.CustomerService;
import com.example.customermanagement.service.NotFoundException;
import com.example.customermanagement.service.bulk.BulkImportJob;
import com.example.customermanagement.service.bulk.BulkImportJobTracker;
import com.example.customermanagement.service.bulk.CustomerBulkImportService;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.validation.Valid;
import java.io.File;
import java.io.IOException;
import java.util.UUID;

@RestController
@RequestMapping("/api/customers")
@Validated
public class CustomerController {

    private final CustomerService customerService;
    private final CustomerBulkImportService customerBulkImportService;
    private final BulkImportJobTracker jobTracker;

    public CustomerController(CustomerService customerService,
                              CustomerBulkImportService customerBulkImportService,
                              BulkImportJobTracker jobTracker) {
        this.customerService = customerService;
        this.customerBulkImportService = customerBulkImportService;
        this.jobTracker = jobTracker;
    }

    @GetMapping
    public Page<CustomerSummaryResponse> listCustomers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size,
            @RequestParam(required = false, defaultValue = "") String search) {
        return customerService.listCustomers(page, size, search);
    }

    @GetMapping("/{id}")
    public CustomerResponse getCustomer(@PathVariable Long id) {
        return customerService.getCustomer(id);
    }

    @PostMapping
    public CustomerResponse createCustomer(@Valid @RequestBody CustomerRequest request) {
        return customerService.createCustomer(request);
    }

    @PutMapping("/{id}")
    public CustomerResponse updateCustomer(@PathVariable Long id, @Valid @RequestBody CustomerRequest request) {
        return customerService.updateCustomer(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCustomer(@PathVariable Long id) {
        customerService.deleteCustomer(id);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAllCustomers() {
        customerService.deleteAllCustomers();
    }

    /**
     * Accepts an .xlsx file, saves it to a temp file, starts an async import job,
     * and returns the job ID immediately so the client can poll for progress.
     */
    @PostMapping(value = "/bulk-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BulkImportJobStatus bulkUpload(@RequestParam("file") MultipartFile file) throws IOException {
        // 1. Save uploaded stream to a temp file (avoids keeping entire ZIP in heap)
        File tempFile = File.createTempFile("bulk-import-", ".xlsx");
        file.transferTo(tempFile);

        // 2. Create and register the job
        String jobId = UUID.randomUUID().toString();
        BulkImportJob job = new BulkImportJob(jobId, tempFile);
        jobTracker.register(job);

        // 3. Kick off async processing (returns immediately)
        customerBulkImportService.processImportAsync(jobId);

        // 4. Return job ID so the client can poll
        return job.toStatusDto();
    }

    /**
     * Poll endpoint – the frontend calls this every few seconds to get progress.
     */
    @GetMapping("/bulk-upload/{jobId}")
    public BulkImportJobStatus bulkUploadStatus(@PathVariable String jobId) {
        BulkImportJob job = jobTracker.get(jobId);
        if (job == null) {
            throw new NotFoundException("Import job not found: " + jobId);
        }
        return job.toStatusDto();
    }
}