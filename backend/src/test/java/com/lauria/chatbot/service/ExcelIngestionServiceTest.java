package com.lauria.chatbot.service;

import com.lauria.chatbot.model.KnowledgeEntry;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
@DisplayName("ExcelIngestionService - Pruebas de parsing de Excel")
class ExcelIngestionServiceTest {

    @Mock
    private com.google.cloud.storage.Storage storage;

    @Mock
    private com.lauria.chatbot.config.GcpProperties gcpProperties;

    @Mock
    private EmbeddingService embeddingService;

    @Mock
    private com.lauria.chatbot.repository.KnowledgeRepository repository;

    @InjectMocks
    private ExcelIngestionService ingestionService;

    private byte[] validExcelBytes;

    @BeforeEach
    void setUp() throws IOException {
        validExcelBytes = createTestExcel();
    }

    @Test
    @DisplayName("Parse Excel con filas válidas retorna entradas correctas")
    void parseExcel_validRows_returnsCorrectEntries() {
        List<KnowledgeEntry> entries = ingestionService.parseExcel(validExcelBytes);

        assertThat(entries).hasSize(2);

        KnowledgeEntry first = entries.get(0);
        assertThat(first.getProblema()).isEqualTo("Falla en bomba hidráulica");
        assertThat(first.getSintomas()).containsExactly("Presión baja", "Ruido anormal", "Vibración");
        assertThat(first.getAnalisis().getWhy()).isEqualTo("Desgaste por uso continuo");
        assertThat(first.getContexto().getWho()).isEqualTo("Operador turno A");
        assertThat(first.getCausaRaiz()).isEqualTo("Sellos hidráulicos desgastados");
        assertThat(first.getContramedidaRapida()).isEqualTo("Reducir carga operativa");
        assertThat(first.getContramedida()).isEqualTo("Reemplazar sellos cada 6 meses");
    }

    @Test
    @DisplayName("Parse Excel descarta síntomas vacíos del arreglo")
    void parseExcel_emptySymptomsIgnored() {
        List<KnowledgeEntry> entries = ingestionService.parseExcel(validExcelBytes);

        KnowledgeEntry first = entries.get(0);
        // Solo debe tener Symptom_1, Symptom_2, Symptom_3; los demás están vacíos
        assertThat(first.getSintomas()).doesNotContainNull();
        assertThat(first.getSintomas()).noneMatch(String::isBlank);
        assertThat(first.getSintomas()).hasSize(3);
    }

    @Test
    @DisplayName("Parse Excel salta la fila de encabezado")
    void parseExcel_skipsHeaderRow() {
        List<KnowledgeEntry> entries = ingestionService.parseExcel(validExcelBytes);
        // El Excel tiene 1 header + 2 data rows
        assertThat(entries).hasSize(2);
    }

    @Test
    @DisplayName("Parse Excel asigna ID único a cada entrada")
    void parseExcel_assignsUniqueIds() {
        List<KnowledgeEntry> entries = ingestionService.parseExcel(validExcelBytes);

        assertThat(entries.get(0).getId()).isNotNull();
        assertThat(entries.get(1).getId()).isNotNull();
        assertThat(entries.get(0).getId()).isNotEqualTo(entries.get(1).getId());
    }

    @Test
    @DisplayName("Parse Excel retorna lista vacía para Excel solo con encabezado")
    void parseExcel_onlyHeader_returnsEmpty() throws IOException {
        byte[] headerOnly = createExcelWithHeaderOnly();
        List<KnowledgeEntry> entries = ingestionService.parseExcel(headerOnly);
        assertThat(entries).isEmpty();
    }

    private byte[] createTestExcel() throws IOException {
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("Data");

            // Header row
            Row header = sheet.createRow(0);
            String[] headers = {
                    "What is the problem", "Why", "Who", "When", "Where", "How", "How much",
                    "Symptom_1", "Symptom_2", "Symptom_3", "Symptom_4",
                    "Symptom_5", "Symptom_6", "Symptom_7", "Symptom_8",
                    "Cause", "Contramedida_Rapida", "Contramedida"
            };
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }

            // Data row 1
            Row row1 = sheet.createRow(1);
            row1.createCell(0).setCellValue("Falla en bomba hidráulica");
            row1.createCell(1).setCellValue("Desgaste por uso continuo");
            row1.createCell(2).setCellValue("Operador turno A");
            row1.createCell(3).setCellValue("Durante operación normal");
            row1.createCell(4).setCellValue("Línea de producción 3");
            row1.createCell(5).setCellValue("Inspección visual y medición de presión");
            row1.createCell(6).setCellValue("Pérdida 15% de presión nominal");
            row1.createCell(7).setCellValue("Presión baja");
            row1.createCell(8).setCellValue("Ruido anormal");
            row1.createCell(9).setCellValue("Vibración");
            // Symptom_4 to Symptom_8 empty
            row1.createCell(15).setCellValue("Sellos hidráulicos desgastados");
            row1.createCell(16).setCellValue("Reducir carga operativa");
            row1.createCell(17).setCellValue("Reemplazar sellos cada 6 meses");

            // Data row 2
            Row row2 = sheet.createRow(2);
            row2.createCell(0).setCellValue("Motor eléctrico sobrecalentado");
            row2.createCell(1).setCellValue("Ventilación obstruida con polvo");
            row2.createCell(2).setCellValue("Técnico de mantenimiento");
            row2.createCell(3).setCellValue("Turno nocturno");
            row2.createCell(4).setCellValue("Área de compresores");
            row2.createCell(5).setCellValue("Medición de temperatura con termómetro infrarrojo");
            row2.createCell(6).setCellValue("Temperatura 20°C sobre nominal");
            row2.createCell(7).setCellValue("Temperatura elevada");
            row2.createCell(8).setCellValue("Olor a quemado");
            row2.createCell(15).setCellValue("Filtros de ventilación colmatados");
            row2.createCell(16).setCellValue("Parar motor y ventilar área");
            row2.createCell(17).setCellValue("Limpiar filtros semanalmente");

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            return out.toByteArray();
        }
    }

    private byte[] createExcelWithHeaderOnly() throws IOException {
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("Data");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("What is the problem");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            return out.toByteArray();
        }
    }
}
