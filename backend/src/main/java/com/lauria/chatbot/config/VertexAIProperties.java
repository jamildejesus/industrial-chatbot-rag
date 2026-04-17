package com.lauria.chatbot.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "vertex-ai")
public class VertexAIProperties {

    private String embeddingModel;
    private String geminiModel;
    private int maxOutputTokens;
    private double temperature;
    private int topK;
}
