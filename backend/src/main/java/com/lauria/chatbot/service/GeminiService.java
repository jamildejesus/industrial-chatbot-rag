package com.lauria.chatbot.service;

import com.lauria.chatbot.config.VertexAIProperties;
import com.lauria.chatbot.model.KnowledgeEntry;
import com.lauria.chatbot.model.SearchResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class GeminiService {

    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);

    private static final String NO_MATCH_RESPONSE =
            "No hay solución registrada en la base de conocimiento para esta consulta.";

    private static final String GEMINI_API_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s";

    private final VertexAIProperties vertexAIProperties;
    private final RestTemplate restTemplate;

    @Value("${gemini.api-key:}")
    private String apiKey;

    public GeminiService(VertexAIProperties vertexAIProperties, RestTemplate restTemplate) {
        this.vertexAIProperties = vertexAIProperties;
        this.restTemplate = restTemplate;
    }

    public String generateAnswer(String question, List<SearchResult> searchResults) {
        if (searchResults == null || searchResults.isEmpty()
                || searchResults.get(0).getSimilarityScore() < 0.5) {
            log.info("Sin resultados relevantes para: {}", question);
            return NO_MATCH_RESPONSE;
        }

        if (apiKey == null || apiKey.isBlank()) {
            log.warn("GEMINI_API_KEY no configurada — usando formatter estructurado");
            return buildStructuredResponse(searchResults);
        }

        String context = buildContext(searchResults);
        String prompt = buildPrompt(question, context);

        log.debug("Llamando a Gemini API: {}", vertexAIProperties.getGeminiModel());

        try {
            String url = String.format(GEMINI_API_URL,
                    vertexAIProperties.getGeminiModel(), apiKey);

            Map<String, Object> body = Map.of(
                "contents", List.of(Map.of(
                    "role", "user",
                    "parts", List.of(Map.of("text", prompt))
                )),
                "generationConfig", Map.of(
                    "temperature", vertexAIProperties.getTemperature(),
                    "maxOutputTokens", vertexAIProperties.getMaxOutputTokens()
                )
            );

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            ResponseEntity<Map> response = restTemplate.exchange(
                    url, HttpMethod.POST, new HttpEntity<>(body, headers), Map.class);

            String answer = extractText(response.getBody());
            log.info("Respuesta generada por Gemini ({} chars)", answer.length());
            return answer;

        } catch (Exception e) {
            log.error("Error llamando a Gemini API: {}", e.getMessage());
            return buildStructuredResponse(searchResults);
        }
    }

    @SuppressWarnings("unchecked")
    private String extractText(Map<?, ?> responseBody) {
        try {
            List<?> candidates = (List<?>) responseBody.get("candidates");
            Map<?, ?> content = (Map<?, ?>) ((Map<?, ?>) candidates.get(0)).get("content");
            List<?> parts = (List<?>) content.get("parts");
            return (String) ((Map<?, ?>) parts.get(0)).get("text");
        } catch (Exception e) {
            log.error("Error extrayendo texto de respuesta Gemini: {}", e.getMessage());
            return "Error procesando respuesta del modelo.";
        }
    }

    private String buildContext(List<SearchResult> results) {
        return results.stream()
                .map(r -> formatEntryAsContext(r.getEntry(), r.getSimilarityScore()))
                .collect(Collectors.joining("\n\n---\n\n"));
    }

    private String formatEntryAsContext(KnowledgeEntry entry, double score) {
        StringBuilder sb = new StringBuilder();
        sb.append("PROBLEMA REGISTRADO (similitud: ").append(String.format("%.2f", score)).append("):\n");
        sb.append("Problema: ").append(entry.getProblema()).append("\n");
        if (entry.getSintomas() != null && !entry.getSintomas().isEmpty()) {
            sb.append("Síntomas: ").append(String.join(", ", entry.getSintomas())).append("\n");
        }
        if (entry.getContexto() != null) {
            sb.append("¿Quién? ").append(entry.getContexto().getWho()).append("\n");
            sb.append("¿Cuándo? ").append(entry.getContexto().getWhen()).append("\n");
            sb.append("¿Dónde? ").append(entry.getContexto().getWhere()).append("\n");
            sb.append("¿Cómo? ").append(entry.getContexto().getHow()).append("\n");
            sb.append("¿Cuánto? ").append(entry.getContexto().getHowMuch()).append("\n");
        }
        if (entry.getAnalisis() != null) {
            sb.append("¿Por qué? ").append(entry.getAnalisis().getWhy()).append("\n");
        }
        sb.append("Causa raíz: ").append(entry.getCausaRaiz()).append("\n");
        sb.append("Contramedida rápida: ").append(entry.getContramedidaRapida()).append("\n");
        sb.append("Solución definitiva: ").append(entry.getContramedida()).append("\n");
        return sb.toString();
    }

    private String buildPrompt(String question, String context) {
        return """
                Eres un experto técnico industrial. Responde ÚNICAMENTE con la información proporcionada en el contexto.
                No inventes datos, no alucines, no agregues información externa.
                Si no hay información suficiente, indica claramente que no hay solución en la base de conocimiento.

                CONTEXTO DE LA BASE DE CONOCIMIENTO:
                %s

                PREGUNTA DEL TÉCNICO:
                %s

                Responde en el siguiente formato EXACTO:

                ## 1. Problema Identificado
                [Describe el problema más cercano encontrado en la base de conocimiento]

                ## 2. Síntomas Relacionados
                [Lista los síntomas registrados]

                ## 3. Causa Raíz
                [Causa raíz documentada en la base de conocimiento]

                ## 4. Explicación Técnica
                [Relación técnica causa-efecto basada en los datos: síntoma → por qué → causa raíz]

                ## 5. Contramedida Rápida
                [Acción inmediata documentada]

                ## 6. Solución Definitiva
                [Solución permanente documentada]

                ## 7. Condiciones y Parámetros Relevantes
                [Contexto operacional: quién, cuándo, dónde, cuánto]

                IMPORTANTE: Responde únicamente con la información proporcionada. No inventes datos.
                """.formatted(context, question);
    }

    private String buildStructuredResponse(List<SearchResult> results) {
        SearchResult top = results.get(0);
        KnowledgeEntry e = top.getEntry();
        StringBuilder sb = new StringBuilder();

        sb.append("## 1. Problema Identificado\n").append(e.getProblema()).append("\n");

        sb.append("\n## 2. Síntomas Relacionados\n");
        if (e.getSintomas() != null && !e.getSintomas().isEmpty()) {
            e.getSintomas().forEach(s -> sb.append("- ").append(s).append("\n"));
        }

        sb.append("\n## 3. Causa Raíz\n")
          .append(e.getCausaRaiz() != null ? e.getCausaRaiz() : "No documentada.").append("\n");

        sb.append("\n## 4. Explicación Técnica\n");
        if (e.getAnalisis() != null && e.getAnalisis().getWhy() != null) {
            sb.append(e.getAnalisis().getWhy()).append("\n");
        }

        sb.append("\n## 5. Contramedida Rápida\n")
          .append(e.getContramedidaRapida() != null ? e.getContramedidaRapida() : "No documentada.").append("\n");

        sb.append("\n## 6. Solución Definitiva\n")
          .append(e.getContramedida() != null ? e.getContramedida() : "No documentada.").append("\n");

        sb.append("\n## 7. Condiciones y Parámetros Relevantes\n");
        if (e.getContexto() != null) {
            if (e.getContexto().getWho() != null) sb.append("- **Responsable:** ").append(e.getContexto().getWho()).append("\n");
            if (e.getContexto().getWhen() != null) sb.append("- **Cuándo:** ").append(e.getContexto().getWhen()).append("\n");
            if (e.getContexto().getWhere() != null) sb.append("- **Dónde:** ").append(e.getContexto().getWhere()).append("\n");
            if (e.getContexto().getHow() != null) sb.append("- **Cómo:** ").append(e.getContexto().getHow()).append("\n");
            if (e.getContexto().getHowMuch() != null) sb.append("- **Magnitud:** ").append(e.getContexto().getHowMuch()).append("\n");
        }

        return sb.toString();
    }
}
