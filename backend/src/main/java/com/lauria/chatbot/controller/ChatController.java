package com.lauria.chatbot.controller;

import com.lauria.chatbot.dto.IngestResponse;
import com.lauria.chatbot.dto.QueryRequest;
import com.lauria.chatbot.dto.QueryResponse;
import com.lauria.chatbot.model.SearchResult;
import com.lauria.chatbot.service.ExcelIngestionService;
import com.lauria.chatbot.service.GeminiService;
import com.lauria.chatbot.service.SearchService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api")
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    private final SearchService searchService;
    private final GeminiService geminiService;
    private final ExcelIngestionService ingestionService;

    public ChatController(SearchService searchService,
                          GeminiService geminiService,
                          ExcelIngestionService ingestionService) {
        this.searchService = searchService;
        this.geminiService = geminiService;
        this.ingestionService = ingestionService;
    }

    @PostMapping("/query")
    public ResponseEntity<QueryResponse> query(@Valid @RequestBody QueryRequest request) {
        log.info("Consulta recibida: {}", request.getQuestion());

        List<SearchResult> results = searchService.search(request.getQuestion());

        String answer = geminiService.generateAnswer(request.getQuestion(), results);

        List<QueryResponse.RetrievedSource> sources = results.stream()
                .map(r -> QueryResponse.RetrievedSource.builder()
                        .problema(r.getEntry().getProblema())
                        .similarityScore(r.getSimilarityScore())
                        .build())
                .toList();

        log.info("Respuesta final generada para pregunta: {}", request.getQuestion());

        QueryResponse response = QueryResponse.builder()
                .answer(answer)
                .sources(sources)
                .found(!results.isEmpty())
                .timestamp(Instant.now())
                .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/ingest")
    public ResponseEntity<IngestResponse> ingest() {
        log.info("Iniciando proceso de ingestión de Excel");
        IngestResponse response = ingestionService.ingestFromGcs();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("OK");
    }
}
