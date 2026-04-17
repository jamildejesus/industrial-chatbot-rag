package com.lauria.chatbot.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KnowledgeEntry {

    private String id;
    private String problema;
    private List<String> sintomas;
    private KnowledgeContext contexto;
    private KnowledgeAnalysis analisis;
    private String causaRaiz;
    private String contramedidaRapida;
    private String contramedida;
    private List<Double> embedding;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class KnowledgeContext {
        private String who;
        private String when;
        private String where;
        private String how;
        private String howMuch;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class KnowledgeAnalysis {
        private String why;
    }
}
