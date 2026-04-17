package com.lauria.chatbot.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lauria.chatbot.dto.QueryRequest;
import com.lauria.chatbot.dto.QueryResponse;
import com.lauria.chatbot.model.KnowledgeEntry;
import com.lauria.chatbot.model.SearchResult;
import com.lauria.chatbot.service.ExcelIngestionService;
import com.lauria.chatbot.service.GeminiService;
import com.lauria.chatbot.service.SearchService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ChatController.class)
@DisplayName("ChatController - Pruebas de endpoints REST")
class ChatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private SearchService searchService;

    @MockBean
    private GeminiService geminiService;

    @MockBean
    private ExcelIngestionService ingestionService;

    @Test
    @DisplayName("POST /api/query - pregunta válida retorna respuesta 200 con datos")
    void query_validRequest_returns200() throws Exception {
        KnowledgeEntry entry = KnowledgeEntry.builder()
                .id("1")
                .problema("Falla en bomba hidráulica")
                .sintomas(List.of("Presión baja"))
                .causaRaiz("Sellos desgastados")
                .build();

        SearchResult searchResult = SearchResult.builder()
                .entry(entry)
                .similarityScore(0.85)
                .build();

        when(searchService.search(anyString())).thenReturn(List.of(searchResult));
        when(geminiService.generateAnswer(anyString(), anyList()))
                .thenReturn("## 1. Problema Identificado\nFalla en bomba hidráulica...");

        QueryRequest request = new QueryRequest("¿Por qué falla la bomba hidráulica?");

        mockMvc.perform(post("/api/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").isNotEmpty())
                .andExpect(jsonPath("$.found").value(true))
                .andExpect(jsonPath("$.sources", hasSize(1)))
                .andExpect(jsonPath("$.sources[0].problema").value("Falla en bomba hidráulica"))
                .andExpect(jsonPath("$.sources[0].similarityScore").value(0.85))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    @DisplayName("POST /api/query - pregunta vacía retorna 400 Bad Request")
    void query_emptyQuestion_returns400() throws Exception {
        QueryRequest request = new QueryRequest("");

        mockMvc.perform(post("/api/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST /api/query - sin coincidencias retorna found=false")
    void query_noResults_returnsFoundFalse() throws Exception {
        when(searchService.search(anyString())).thenReturn(List.of());
        when(geminiService.generateAnswer(anyString(), anyList()))
                .thenReturn("No hay solución registrada en la base de conocimiento");

        QueryRequest request = new QueryRequest("Pregunta sin coincidencias en la base");

        mockMvc.perform(post("/api/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.found").value(false))
                .andExpect(jsonPath("$.sources", hasSize(0)));
    }

    @Test
    @DisplayName("POST /api/query - pregunta nula retorna 400")
    void query_nullQuestion_returns400() throws Exception {
        mockMvc.perform(post("/api/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": null}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /api/health - retorna 200 OK")
    void health_returns200() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(content().string("OK"));
    }

    @Test
    @DisplayName("POST /api/query - pregunta demasiado corta retorna 400")
    void query_tooShortQuestion_returns400() throws Exception {
        QueryRequest request = new QueryRequest("abc");

        mockMvc.perform(post("/api/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }
}
