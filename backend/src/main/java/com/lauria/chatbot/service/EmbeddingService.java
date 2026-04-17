package com.lauria.chatbot.service;

import com.google.cloud.aiplatform.v1.EndpointName;
import com.google.cloud.aiplatform.v1.PredictRequest;
import com.google.cloud.aiplatform.v1.PredictResponse;
import com.google.cloud.aiplatform.v1.PredictionServiceClient;
import com.google.cloud.aiplatform.v1.PredictionServiceSettings;
import com.google.protobuf.Struct;
import com.google.protobuf.Value;
import com.lauria.chatbot.config.GcpProperties;
import com.lauria.chatbot.config.VertexAIProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Service
public class EmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingService.class);

    private final GcpProperties gcpProperties;
    private final VertexAIProperties vertexAIProperties;

    public EmbeddingService(GcpProperties gcpProperties, VertexAIProperties vertexAIProperties) {
        this.gcpProperties = gcpProperties;
        this.vertexAIProperties = vertexAIProperties;
    }

    public List<Double> generateEmbedding(String text) {
        String apiEndpoint = gcpProperties.getLocation() + "-aiplatform.googleapis.com:443";
        try (PredictionServiceClient client = buildClient(apiEndpoint)) {
            EndpointName endpointName = EndpointName.ofProjectLocationPublisherModelName(
                    gcpProperties.getProjectId(),
                    gcpProperties.getLocation(),
                    "google",
                    vertexAIProperties.getEmbeddingModel()
            );

            Value instance = Value.newBuilder()
                    .setStructValue(Struct.newBuilder()
                            .putFields("content", Value.newBuilder().setStringValue(text).build())
                            .build())
                    .build();

            PredictRequest request = PredictRequest.newBuilder()
                    .setEndpoint(endpointName.toString())
                    .addInstances(instance)
                    .build();

            PredictResponse response = client.predict(request);
            return extractEmbedding(response);

        } catch (IOException e) {
            throw new RuntimeException("Error generando embedding para texto: " + text.substring(0, Math.min(50, text.length())), e);
        }
    }

    protected PredictionServiceClient buildClient(String apiEndpoint) throws IOException {
        PredictionServiceSettings settings = PredictionServiceSettings.newBuilder()
                .setEndpoint(apiEndpoint)
                .build();
        return PredictionServiceClient.create(settings);
    }

    private List<Double> extractEmbedding(PredictResponse response) {
        if (response.getPredictionsList().isEmpty()) {
            throw new RuntimeException("Respuesta de embedding vacía de Vertex AI");
        }
        Value prediction = response.getPredictions(0);
        Value embeddingsValue = prediction.getStructValue().getFieldsOrThrow("embeddings");
        Value valuesValue = embeddingsValue.getStructValue().getFieldsOrThrow("values");

        List<Double> embedding = new ArrayList<>();
        for (Value v : valuesValue.getListValue().getValuesList()) {
            embedding.add(v.getNumberValue());
        }
        log.debug("Embedding generado con dimensión: {}", embedding.size());
        return embedding;
    }
}
