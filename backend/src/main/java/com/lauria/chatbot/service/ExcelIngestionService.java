package com.lauria.chatbot.service;

import com.google.cloud.storage.Blob;
import com.google.cloud.storage.Storage;
import com.lauria.chatbot.config.GcpProperties;
import com.lauria.chatbot.dto.IngestResponse;
import com.lauria.chatbot.model.KnowledgeEntry;
import com.lauria.chatbot.repository.KnowledgeRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class ExcelIngestionService {

    private static final Logger log = LoggerFactory.getLogger(ExcelIngestionService.class);

    // Column indices (0-based) matching the Excel structure
    private static final int COL_PROBLEM  = 0;
    private static final int COL_WHY      = 1;
    private static final int COL_WHO      = 2;
    private static final int COL_WHEN     = 3;
    private static final int COL_WHERE    = 4;
    private static final int COL_HOW      = 5;
    private static final int COL_HOW_MUCH = 6;
    private static final int COL_SYMPTOM_START = 7;  // Symptom_1..Symptom_8
    private static final int COL_SYMPTOM_END   = 14;
    private static final int COL_CAUSE    = 15;
    private static final int COL_FAST_CM  = 16;
    private static final int COL_CM       = 17;

    private final Storage storage;
    private final GcpProperties gcpProperties;
    private final EmbeddingService embeddingService;
    private final KnowledgeRepository repository;

    public ExcelIngestionService(Storage storage,
                                 GcpProperties gcpProperties,
                                 EmbeddingService embeddingService,
                                 KnowledgeRepository repository) {
        this.storage = storage;
        this.gcpProperties = gcpProperties;
        this.embeddingService = embeddingService;
        this.repository = repository;
    }

    public IngestResponse ingestFromGcs() {
        log.info("Iniciando ingestión desde GCS: gs://{}/{}",
                gcpProperties.getBucketName(), gcpProperties.getExcelFilename());

        byte[] excelBytes = downloadFromGcs();
        List<KnowledgeEntry> entries = parseExcel(excelBytes);

        int total = entries.size();
        int success = 0;
        int failed = 0;

        List<KnowledgeEntry> enrichedEntries = new ArrayList<>();
        for (KnowledgeEntry entry : entries) {
            try {
                String textToEmbed = buildEmbeddingText(entry);
                List<Double> embedding = generateEmbeddingWithRetry(textToEmbed, 3);
                entry.setEmbedding(embedding);
                enrichedEntries.add(entry);
                success++;
                log.debug("Embedding generado para: {}", entry.getProblema());
                // Respeto de cuota: máx ~10 req/min en proyectos nuevos
                Thread.sleep(1200);
            } catch (Exception e) {
                failed++;
                log.error("Error generando embedding para entrada: {}", entry.getProblema(), e);
            }
        }

        if (!enrichedEntries.isEmpty()) {
            repository.deleteAll();
            repository.saveAll(enrichedEntries);
        }

        log.info("Ingestión completada: {} exitosos, {} fallidos de {} total", success, failed, total);

        return IngestResponse.builder()
                .totalRecords(total)
                .successfulRecords(success)
                .failedRecords(failed)
                .status(failed == 0 ? "SUCCESS" : "PARTIAL")
                .timestamp(Instant.now())
                .build();
    }

    protected byte[] downloadFromGcs() {
        Blob blob = storage.get(gcpProperties.getBucketName(), gcpProperties.getExcelFilename());
        if (blob == null) {
            throw new RuntimeException("Archivo no encontrado en GCS: gs://"
                    + gcpProperties.getBucketName() + "/" + gcpProperties.getExcelFilename());
        }
        return blob.getContent();
    }

    public List<KnowledgeEntry> parseExcel(byte[] excelBytes) {
        List<KnowledgeEntry> entries = new ArrayList<>();
        try (InputStream is = new ByteArrayInputStream(excelBytes);
             Workbook workbook = new XSSFWorkbook(is)) {

            Sheet sheet = workbook.getSheetAt(0);
            boolean firstRow = true;

            for (Row row : sheet) {
                if (firstRow) {
                    firstRow = false;
                    continue; // skip header
                }
                if (isRowEmpty(row)) continue;

                KnowledgeEntry entry = buildEntry(row);
                entries.add(entry);
            }
            log.info("Excel parseado: {} entradas encontradas", entries.size());
        } catch (IOException e) {
            throw new RuntimeException("Error parseando Excel", e);
        }
        return entries;
    }

    private KnowledgeEntry buildEntry(Row row) {
        List<String> sintomas = new ArrayList<>();
        for (int col = COL_SYMPTOM_START; col <= COL_SYMPTOM_END; col++) {
            String val = getCellStringValue(row.getCell(col));
            if (val != null && !val.isBlank()) {
                sintomas.add(val.trim());
            }
        }

        return KnowledgeEntry.builder()
                .id(UUID.randomUUID().toString())
                .problema(getCellStringValue(row.getCell(COL_PROBLEM)))
                .sintomas(sintomas)
                .contexto(KnowledgeEntry.KnowledgeContext.builder()
                        .who(getCellStringValue(row.getCell(COL_WHO)))
                        .when(getCellStringValue(row.getCell(COL_WHEN)))
                        .where(getCellStringValue(row.getCell(COL_WHERE)))
                        .how(getCellStringValue(row.getCell(COL_HOW)))
                        .howMuch(getCellStringValue(row.getCell(COL_HOW_MUCH)))
                        .build())
                .analisis(KnowledgeEntry.KnowledgeAnalysis.builder()
                        .why(getCellStringValue(row.getCell(COL_WHY)))
                        .build())
                .causaRaiz(getCellStringValue(row.getCell(COL_CAUSE)))
                .contramedidaRapida(getCellStringValue(row.getCell(COL_FAST_CM)))
                .contramedida(getCellStringValue(row.getCell(COL_CM)))
                .build();
    }

    private List<Double> generateEmbeddingWithRetry(String text, int maxRetries) throws InterruptedException {
        long waitMs = 5000;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                return embeddingService.generateEmbedding(text);
            } catch (Exception e) {
                if (attempt == maxRetries) throw e;
                log.warn("Embedding fallido (intento {}/{}), esperando {}ms: {}", attempt, maxRetries, waitMs, e.getMessage());
                Thread.sleep(waitMs);
                waitMs *= 2; // backoff exponencial: 5s → 10s → 20s
            }
        }
        throw new RuntimeException("No se pudo generar embedding tras " + maxRetries + " intentos");
    }

    private String buildEmbeddingText(KnowledgeEntry entry) {
        StringBuilder sb = new StringBuilder();
        sb.append("Problema: ").append(entry.getProblema()).append(". ");
        if (!entry.getSintomas().isEmpty()) {
            sb.append("Síntomas: ").append(String.join(", ", entry.getSintomas())).append(". ");
        }
        if (entry.getAnalisis() != null && entry.getAnalisis().getWhy() != null) {
            sb.append("Por qué: ").append(entry.getAnalisis().getWhy()).append(". ");
        }
        sb.append("Causa raíz: ").append(entry.getCausaRaiz()).append(". ");
        sb.append("Solución: ").append(entry.getContramedida());
        return sb.toString();
    }

    private String getCellStringValue(Cell cell) {
        if (cell == null) return "";
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue().trim();
            case NUMERIC -> DateUtil.isCellDateFormatted(cell)
                    ? cell.getLocalDateTimeCellValue().toString()
                    : String.valueOf((long) cell.getNumericCellValue());
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> cell.getCachedFormulaResultType() == CellType.STRING
                    ? cell.getStringCellValue().trim()
                    : String.valueOf(cell.getNumericCellValue());
            default -> "";
        };
    }

    private boolean isRowEmpty(Row row) {
        if (row == null) return true;
        for (Cell cell : row) {
            if (cell != null && cell.getCellType() != CellType.BLANK) {
                return false;
            }
        }
        return true;
    }
}
