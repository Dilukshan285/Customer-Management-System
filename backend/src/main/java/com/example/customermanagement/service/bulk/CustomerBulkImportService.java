package com.example.customermanagement.service.bulk;

import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.model.SharedStrings;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import java.io.File;
import java.io.InputStream;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Production-grade bulk import service.
 * <ul>
 *   <li>Async – HTTP request returns immediately with a job ID</li>
 *   <li>File-based OPC loading – avoids buffering the entire ZIP in heap</li>
 *   <li>SAX streaming parser – only one row in memory at a time</li>
 *   <li>Chunked transactions – each batch of 500 rows commits independently</li>
 *   <li>JDBC batch writes – bypasses JPA for maximum throughput</li>
 * </ul>
 */
@Service
public class CustomerBulkImportService {

    private static final Logger log = LoggerFactory.getLogger(CustomerBulkImportService.class);
    private static final int BATCH_SIZE = 500;
    private static final DateTimeFormatter[] DATE_FORMATS = new DateTimeFormatter[]{
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy")
    };

    private final JdbcTemplate jdbcTemplate;
    private final PlatformTransactionManager transactionManager;
    private final BulkImportJobTracker jobTracker;

    public CustomerBulkImportService(JdbcTemplate jdbcTemplate,
                                     PlatformTransactionManager transactionManager,
                                     BulkImportJobTracker jobTracker) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionManager = transactionManager;
        this.jobTracker = jobTracker;
    }

    /**
     * Called by the controller on the async thread pool.
     * Opens the temp file, processes all rows, updates job status, then deletes the file.
     */
    @Async("bulkImportExecutor")
    public void processImportAsync(String jobId) {
        BulkImportJob job = jobTracker.get(jobId);
        if (job == null) {
            return;
        }
        try {
            job.setStatus("PROCESSING");
            processImport(job.getTempFile(), job);
            job.setStatus("COMPLETED");
            log.info("Bulk import {} completed: created={}, updated={}, failed={}",
                    jobId, job.toStatusDto().getCreated(), job.toStatusDto().getUpdated(), job.toStatusDto().getFailed());
        } catch (Exception ex) {
            job.setStatus("FAILED");
            job.setErrorMessage(ex.getMessage());
            log.error("Bulk import {} failed: {}", jobId, ex.getMessage(), ex);
        } finally {
            File tempFile = job.getTempFile();
            if (tempFile != null && tempFile.exists()) {
                tempFile.delete();
            }
        }
    }

    /**
     * Core processing logic – package-private so unit tests can call it directly
     * without going through the @Async proxy.
     */
    public void processImport(File file, BulkImportJob job) {
        List<BulkCustomerRow> batch = new ArrayList<BulkCustomerRow>(BATCH_SIZE);
        OPCPackage opcPackage = null;
        try {
            opcPackage = OPCPackage.open(file);
            XSSFReader reader = new XSSFReader(opcPackage);
            SharedStrings sharedStringsTable = reader.getSharedStringsTable();
            DataFormatter dataFormatter = new DataFormatter(Locale.ENGLISH);
            XSSFReader.SheetIterator iterator = (XSSFReader.SheetIterator) reader.getSheetsData();
            if (!iterator.hasNext()) {
                return;
            }
            try (InputStream sheet = iterator.next()) {
                XSSFSheetXMLHandler.SheetContentsHandler handler = new CustomerSheetHandler(batch, job);
                XSSFSheetXMLHandler xmlHandler = new XSSFSheetXMLHandler(
                        reader.getStylesTable(), null, sharedStringsTable, handler, dataFormatter, false);
                javax.xml.parsers.SAXParserFactory saxFactory = javax.xml.parsers.SAXParserFactory.newInstance();
                saxFactory.setNamespaceAware(true);
                org.xml.sax.XMLReader xmlReader = saxFactory.newSAXParser().getXMLReader();
                xmlReader.setContentHandler(xmlHandler);
                xmlReader.parse(new org.xml.sax.InputSource(sheet));
            }
            // flush any remaining rows
            flushBatchInOwnTransaction(batch, job);
        } catch (Exception ex) {
            throw new RuntimeException("Failed to import customers from excel: " + ex.getMessage(), ex);
        } finally {
            if (opcPackage != null) {
                try { opcPackage.close(); } catch (Exception ignored) { }
            }
        }
    }

    /**
     * Each batch gets its own transaction so that:
     * 1. Previously committed batches are NOT rolled back if a later batch fails
     * 2. The DB connection is not held for the entire million-row import
     * 3. Transaction log stays small
     */
    private void flushBatchInOwnTransaction(final List<BulkCustomerRow> batch, final BulkImportJob job) {
        if (batch.isEmpty()) {
            return;
        }

        DefaultTransactionDefinition def = new DefaultTransactionDefinition();
        def.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        TransactionStatus txStatus = transactionManager.getTransaction(def);
        try {
            flushBatch(batch, job);
            transactionManager.commit(txStatus);
        } catch (RuntimeException ex) {
            transactionManager.rollback(txStatus);
            // record the batch as failed but do NOT rethrow – continue processing
            for (BulkCustomerRow row : batch) {
                job.incrementFailed();
                job.addError("Batch failed for NIC " + row.nicNumber + ": " + ex.getMessage());
            }
        }
        batch.clear();
    }

    private void flushBatch(List<BulkCustomerRow> batch, BulkImportJob job) {
        List<String> nicNumbers = new ArrayList<String>();
        for (BulkCustomerRow row : batch) {
            nicNumbers.add(row.nicNumber);
        }

        List<String> existingNicNumbers = jdbcTemplate.query(
                "select nic_number from customers where nic_number in (" + placeholders(nicNumbers.size()) + ")",
                nicNumbers.toArray(),
                (rs, rowNum) -> rs.getString(1));
        Set<String> existingSet = new HashSet<String>(existingNicNumbers);

        jdbcTemplate.batchUpdate(
                "insert into customers (name, date_of_birth, nic_number, created_at, updated_at) values (?, ?, ?, now(), now()) " +
                        "on duplicate key update name = values(name), date_of_birth = values(date_of_birth), updated_at = now()",
                new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement ps, int i) throws SQLException {
                        BulkCustomerRow row = batch.get(i);
                        ps.setString(1, row.name);
                        ps.setObject(2, java.sql.Date.valueOf(row.dateOfBirth));
                        ps.setString(3, row.nicNumber);
                    }

                    @Override
                    public int getBatchSize() {
                        return batch.size();
                    }
                });

        for (BulkCustomerRow row : batch) {
            if (existingSet.contains(row.nicNumber)) {
                job.incrementUpdated();
            } else {
                job.incrementCreated();
            }
        }
    }

    private String placeholders(int count) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                builder.append(",");
            }
            builder.append("?");
        }
        return builder.toString();
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        for (DateTimeFormatter formatter : DATE_FORMATS) {
            try {
                return LocalDate.parse(value.trim(), formatter);
            } catch (DateTimeParseException ignored) {
            }
        }
        return null;
    }

    // ─── SAX sheet handler ───────────────────────────────────────────────────

    private class CustomerSheetHandler implements XSSFSheetXMLHandler.SheetContentsHandler {
        private final List<BulkCustomerRow> batch;
        private final BulkImportJob job;
        private final Map<Integer, String> headerIndexToName = new LinkedHashMap<Integer, String>();
        private final Map<String, String> currentRow = new LinkedHashMap<String, String>();
        private int currentRowNumber = -1;

        private CustomerSheetHandler(List<BulkCustomerRow> batch, BulkImportJob job) {
            this.batch = batch;
            this.job = job;
        }

        @Override
        public void startRow(int rowNum) {
            currentRowNumber = rowNum;
            currentRow.clear();
        }

        @Override
        public void endRow(int rowNum) {
            if (rowNum == 0) {
                return;
            }
            try {
                String name = valueFor("name");
                String dateOfBirthText = valueFor("date of birth");
                String nicNumber = valueFor("nic number");
                if (nicNumber == null) {
                    nicNumber = valueFor("nic_number");
                }
                if (name == null || dateOfBirthText == null || nicNumber == null) {
                    job.incrementFailed();
                    job.addError("Row " + (rowNum + 1) + " is missing mandatory fields");
                    return;
                }
                LocalDate dateOfBirth = parseDate(dateOfBirthText);
                if (dateOfBirth == null) {
                    job.incrementFailed();
                    job.addError("Row " + (rowNum + 1) + " has invalid date format");
                    return;
                }
                batch.add(new BulkCustomerRow(name.trim(), dateOfBirth, nicNumber.trim()));
                if (batch.size() >= BATCH_SIZE) {
                    flushBatchInOwnTransaction(batch, job);
                }
            } catch (RuntimeException ex) {
                job.incrementFailed();
                job.addError("Row " + (rowNum + 1) + " could not be imported: " + ex.getMessage());
            }
        }

        @Override
        public void cell(String cellReference, String formattedValue, XSSFComment comment) {
            int columnIndex = columnIndex(cellReference);
            if (currentRowNumber == 0) {
                headerIndexToName.put(columnIndex, normalizedHeader(formattedValue));
            } else {
                String header = headerIndexToName.get(columnIndex);
                if (header != null) {
                    currentRow.put(header, formattedValue);
                }
            }
        }

        @Override
        public void headerFooter(String text, boolean isHeader, String tagName) {
        }

        private String valueFor(String headerName) {
            return currentRow.get(normalize(headerName));
        }

        private String normalizedHeader(String value) {
            return normalize(value);
        }

        private String normalize(String value) {
            if (value == null) {
                return null;
            }
            return value.trim().toLowerCase(Locale.ENGLISH).replace("_", " ").replaceAll("\\s+", " ");
        }

        private int columnIndex(String cellReference) {
            if (cellReference == null) {
                return -1;
            }
            int i = 0;
            int result = 0;
            while (i < cellReference.length() && Character.isLetter(cellReference.charAt(i))) {
                result = result * 26 + (Character.toUpperCase(cellReference.charAt(i)) - 'A' + 1);
                i++;
            }
            return result - 1;
        }
    }

    static class BulkCustomerRow {
        final String name;
        final LocalDate dateOfBirth;
        final String nicNumber;

        BulkCustomerRow(String name, LocalDate dateOfBirth, String nicNumber) {
            this.name = name;
            this.dateOfBirth = dateOfBirth;
            this.nicNumber = nicNumber;
        }
    }
}