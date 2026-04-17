package com.lauria.chatbot.service;

import com.lauria.chatbot.config.VertexAIProperties;
import com.lauria.chatbot.model.KnowledgeEntry;
import com.lauria.chatbot.model.SearchResult;
import com.lauria.chatbot.repository.KnowledgeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("SearchService - Pruebas de similitud coseno y búsqueda RAG")
class SearchServiceTest {

    @Mock
    private KnowledgeRepository repository;

    @Mock
    private EmbeddingService embeddingService;

    @Mock
    private VertexAIProperties vertexAIProperties;

    @InjectMocks
    private SearchService searchService;

    private List<Double> queryEmbedding;
    private KnowledgeEntry entry1;
    private KnowledgeEntry entry2;

    @BeforeEach
    void setUp() {
        queryEmbedding = List.of(1.0, 0.0, 0.0);

        entry1 = KnowledgeEntry.builder()
                .id("1")
                .problema("Falla en bomba hidráulica")
                .sintomas(List.of("Presión baja", "Ruido anormal"))
                .causaRaiz("Desgaste de sellos")
                .contramedidaRapida("Reducir velocidad de operación")
                .contramedida("Reemplazar sellos hidráulicos")
                .embedding(List.of(0.9, 0.1, 0.0)) // alta similitud con query
                .build();

        entry2 = KnowledgeEntry.builder()
                .id("2")
                .problema("Sobrecalentamiento de motor eléctrico")
                .sintomas(List.of("Temperatura alta", "Olor a quemado"))
                .causaRaiz("Ventilación bloqueada")
                .contramedidaRapida("Parar motor inmediatamente")
                .contramedida("Limpiar sistema de ventilación")
                .embedding(List.of(0.0, 1.0, 0.0)) // baja similitud con query
                .build();
    }

    @Test
    @DisplayName("Similitud coseno de vectores idénticos debe ser 1.0")
    void cosineSimilarity_identicalVectors_returnsOne() {
        List<Double> v = List.of(1.0, 2.0, 3.0);
        double result = searchService.cosineSimilarity(v, v);
        assertThat(result).isEqualTo(1.0);
    }

    @Test
    @DisplayName("Similitud coseno de vectores ortogonales debe ser 0.0")
    void cosineSimilarity_orthogonalVectors_returnsZero() {
        List<Double> v1 = List.of(1.0, 0.0, 0.0);
        List<Double> v2 = List.of(0.0, 1.0, 0.0);
        double result = searchService.cosineSimilarity(v1, v2);
        assertThat(result).isEqualTo(0.0);
    }

    @Test
    @DisplayName("Similitud coseno de vectores opuestos debe ser -1.0")
    void cosineSimilarity_oppositeVectors_returnsMinusOne() {
        List<Double> v1 = List.of(1.0, 0.0);
        List<Double> v2 = List.of(-1.0, 0.0);
        double result = searchService.cosineSimilarity(v1, v2);
        assertThat(result).isEqualTo(-1.0);
    }

    @Test
    @DisplayName("Similitud coseno con vector cero debe retornar 0.0 sin excepción")
    void cosineSimilarity_zeroVector_returnsZero() {
        List<Double> v1 = List.of(1.0, 2.0);
        List<Double> v2 = List.of(0.0, 0.0);
        double result = searchService.cosineSimilarity(v1, v2);
        assertThat(result).isEqualTo(0.0);
    }

    @Test
    @DisplayName("Similitud coseno con dimensiones incompatibles lanza excepción")
    void cosineSimilarity_differentDimensions_throwsException() {
        List<Double> v1 = List.of(1.0, 2.0);
        List<Double> v2 = List.of(1.0, 2.0, 3.0);
        assertThatThrownBy(() -> searchService.cosineSimilarity(v1, v2))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Dimensiones incompatibles");
    }

    @Test
    @DisplayName("Búsqueda retorna top-K resultados ordenados por similitud descendente")
    void search_returnsTopKResultsSortedBySimilarity() {
        when(vertexAIProperties.getTopK()).thenReturn(2);
        when(embeddingService.generateEmbedding(anyString())).thenReturn(queryEmbedding);
        when(repository.findAll()).thenReturn(List.of(entry1, entry2));

        List<SearchResult> results = searchService.search("problema con bomba");

        assertThat(results).hasSize(2);
        assertThat(results.get(0).getEntry().getProblema()).isEqualTo("Falla en bomba hidráulica");
        assertThat(results.get(0).getSimilarityScore()).isGreaterThan(results.get(1).getSimilarityScore());
    }

    @Test
    @DisplayName("Búsqueda con base de conocimiento vacía retorna lista vacía")
    void search_emptyKnowledgeBase_returnsEmptyList() {
        when(embeddingService.generateEmbedding(anyString())).thenReturn(queryEmbedding);
        when(repository.findAll()).thenReturn(List.of());

        List<SearchResult> results = searchService.search("cualquier pregunta");

        assertThat(results).isEmpty();
    }

    @Test
    @DisplayName("Búsqueda excluye entradas sin embedding")
    void search_entriesWithoutEmbedding_areExcluded() {
        KnowledgeEntry entryWithoutEmbedding = KnowledgeEntry.builder()
                .id("3")
                .problema("Sin embedding")
                .embedding(null)
                .build();

        when(vertexAIProperties.getTopK()).thenReturn(3);
        when(embeddingService.generateEmbedding(anyString())).thenReturn(queryEmbedding);
        when(repository.findAll()).thenReturn(List.of(entry1, entry2, entryWithoutEmbedding));

        List<SearchResult> results = searchService.search("pregunta test");

        assertThat(results).hasSize(2);
        assertThat(results).noneMatch(r -> r.getEntry().getProblema().equals("Sin embedding"));
    }
}
