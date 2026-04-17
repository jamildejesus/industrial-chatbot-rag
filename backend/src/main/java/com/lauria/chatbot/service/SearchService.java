package com.lauria.chatbot.service;

import com.lauria.chatbot.config.VertexAIProperties;
import com.lauria.chatbot.model.KnowledgeEntry;
import com.lauria.chatbot.model.SearchResult;
import com.lauria.chatbot.repository.KnowledgeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

@Service
public class SearchService {

    private static final Logger log = LoggerFactory.getLogger(SearchService.class);

    private final KnowledgeRepository repository;
    private final EmbeddingService embeddingService;
    private final VertexAIProperties vertexAIProperties;

    public SearchService(KnowledgeRepository repository,
                         EmbeddingService embeddingService,
                         VertexAIProperties vertexAIProperties) {
        this.repository = repository;
        this.embeddingService = embeddingService;
        this.vertexAIProperties = vertexAIProperties;
    }

    public List<SearchResult> search(String query) {
        log.info("Búsqueda RAG para pregunta: {}", query);

        List<Double> queryEmbedding = embeddingService.generateEmbedding(query);
        List<KnowledgeEntry> allEntries = repository.findAll();

        if (allEntries.isEmpty()) {
            log.warn("Base de conocimiento vacía. Ejecutar ingestión primero.");
            return List.of();
        }

        List<SearchResult> results = allEntries.stream()
                .filter(entry -> entry.getEmbedding() != null && !entry.getEmbedding().isEmpty())
                .map(entry -> SearchResult.builder()
                        .entry(entry)
                        .similarityScore(cosineSimilarity(queryEmbedding, entry.getEmbedding()))
                        .build())
                .sorted(Comparator.comparingDouble(SearchResult::getSimilarityScore).reversed())
                .limit(vertexAIProperties.getTopK())
                .toList();

        results.forEach(r -> log.debug("Resultado recuperado: '{}' con similitud: {:.4f}",
                r.getEntry().getProblema(), r.getSimilarityScore()));

        return results;
    }

    public double cosineSimilarity(List<Double> vectorA, List<Double> vectorB) {
        if (vectorA.size() != vectorB.size()) {
            throw new IllegalArgumentException(
                    "Dimensiones incompatibles: " + vectorA.size() + " vs " + vectorB.size());
        }
        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < vectorA.size(); i++) {
            dotProduct += vectorA.get(i) * vectorB.get(i);
            normA += vectorA.get(i) * vectorA.get(i);
            normB += vectorB.get(i) * vectorB.get(i);
        }
        double denominator = Math.sqrt(normA) * Math.sqrt(normB);
        return denominator == 0.0 ? 0.0 : dotProduct / denominator;
    }
}
