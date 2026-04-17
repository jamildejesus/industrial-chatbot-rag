package com.lauria.chatbot.config;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.FirestoreOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class FirestoreConfig {

    private final GcpProperties gcpProperties;

    public FirestoreConfig(GcpProperties gcpProperties) {
        this.gcpProperties = gcpProperties;
    }

    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }

    @Bean
    public Firestore firestore() {
        return FirestoreOptions.getDefaultInstance()
                .toBuilder()
                .setProjectId(gcpProperties.getProjectId())
                .build()
                .getService();
    }
}
