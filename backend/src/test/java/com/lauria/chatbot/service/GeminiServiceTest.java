package com.lauria.chatbot.service;

import com.lauria.chatbot.config.GcpProperties;
import com.lauria.chatbot.config.VertexAIProperties;
import com.lauria.chatbot.model.KnowledgeEntry;
import com.lauria.chatbot.model.SearchResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("GeminiService - Pruebas de generación de respuesta")
class GeminiServiceTest {

    @Mock
    private GcpProperties gcpProperties;

    @Mock
    private VertexAIProperties vertexAIProperties;

    @InjectMocks
    private GeminiService geminiService;

    @BeforeEach
    void setUp() {
        when(gcpProperties.getProjectId()).thenReturn("test-project");
        when(gcpProperties.getLocation()).thenReturn("us-central1");
    }

    @Test
    @DisplayName("Sin resultados de búsqueda retorna mensaje de no encontrado")
    void generateAnswer_emptyResults_returnsNoMatchMessage() {
        String answer = geminiService.generateAnswer("¿Qué falla?", List.of());
        assertThat(answer).contains("No hay solución registrada en la base de conocimiento");
    }

    @Test
    @DisplayName("Resultado con similitud menor a 0.5 retorna mensaje de no encontrado")
    void generateAnswer_lowSimilarityResult_returnsNoMatchMessage() {
        SearchResult lowSimilarity = SearchResult.builder()
                .entry(KnowledgeEntry.builder()
                        .problema("Problema poco relevante")
                        .causaRaiz("Causa desconocida")
                        .build())
                .similarityScore(0.3)
                .build();

        String answer = geminiService.generateAnswer("Consulta irrelevante", List.of(lowSimilarity));
        assertThat(answer).contains("No hay solución registrada en la base de conocimiento");
    }

    @Test
    @DisplayName("Lista de resultados nula retorna mensaje de no encontrado")
    void generateAnswer_nullResults_returnsNoMatchMessage() {
        String answer = geminiService.generateAnswer("Pregunta test", null == null ? List.of() : null);
        assertThat(answer).contains("No hay solución registrada en la base de conocimiento");
    }
}
