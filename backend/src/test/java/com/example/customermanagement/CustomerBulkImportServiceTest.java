package com.example.customermanagement;

import com.example.customermanagement.service.bulk.BulkImportJob;
import com.example.customermanagement.service.bulk.BulkImportJobTracker;
import com.example.customermanagement.service.bulk.CustomerBulkImportService;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Path;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerBulkImportServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private PlatformTransactionManager transactionManager;

    @TempDir
    Path tempDir;

    @Test
    void importCustomers_countsCreatedRowsFromExcel() throws Exception {
        // Mock transaction manager to just execute
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));

        when(jdbcTemplate.query(anyString(), any(Object[].class), org.mockito.ArgumentMatchers.<RowMapper<String>>any()))
            .thenReturn(Collections.<String>emptyList());
        when(jdbcTemplate.batchUpdate(anyString(), any(org.springframework.jdbc.core.BatchPreparedStatementSetter.class)))
                .thenReturn(new int[0]);

        BulkImportJobTracker tracker = new BulkImportJobTracker();
        CustomerBulkImportService service = new CustomerBulkImportService(jdbcTemplate, transactionManager, tracker);

        File sampleFile = createSampleWorkbook();
        BulkImportJob job = new BulkImportJob("test-job", sampleFile);

        // Call processImport directly (not the async wrapper) for testability
        service.processImport(sampleFile, job);

        assertThat(job.toStatusDto().getCreated()).isEqualTo(2);
        assertThat(job.toStatusDto().getUpdated()).isZero();
        assertThat(job.toStatusDto().getFailed()).isZero();
        assertThat(job.toStatusDto().getErrors()).isEmpty();
    }

    private File createSampleWorkbook() throws Exception {
        File file = tempDir.resolve("test-customers.xlsx").toFile();
        try (Workbook workbook = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(file)) {
            workbook.createSheet("Customers");
            org.apache.poi.ss.usermodel.Sheet sheet = workbook.getSheetAt(0);
            sheet.createRow(0).createCell(0).setCellValue("name");
            sheet.getRow(0).createCell(1).setCellValue("date of birth");
            sheet.getRow(0).createCell(2).setCellValue("nic number");

            sheet.createRow(1).createCell(0).setCellValue("Row One");
            sheet.getRow(1).createCell(1).setCellValue("1990-01-01");
            sheet.getRow(1).createCell(2).setCellValue("900011111V");

            sheet.createRow(2).createCell(0).setCellValue("Row Two");
            sheet.getRow(2).createCell(1).setCellValue("1991-02-02");
            sheet.getRow(2).createCell(2).setCellValue("910022222V");

            workbook.write(out);
        }
        return file;
    }
}